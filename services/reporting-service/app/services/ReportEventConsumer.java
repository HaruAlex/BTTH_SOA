package services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DefaultConsumer;
import com.rabbitmq.client.Envelope;
import com.rabbitmq.client.AMQP;
import com.typesafe.config.Config;
import play.Logger;
import play.db.Database;
import play.inject.ApplicationLifecycle;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Singleton
public class ReportEventConsumer {

    private static final Logger.ALogger logger = Logger.of(ReportEventConsumer.class);

    private final Database database;
    private final Config config;
    private final ObjectMapper objectMapper;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final ExecutorService executor;
    private final Object deliveryMonitor = new Object();
    private int inFlightDeliveries;

    @Inject
    public ReportEventConsumer(Database database, Config config, ApplicationLifecycle lifecycle) {
        this.database = database;
        this.config = config;
        this.objectMapper = new ObjectMapper();
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "report-event-consumer");
            thread.setDaemon(true);
            return thread;
        });
        this.executor.submit(this::consumeUntilStopped);
        lifecycle.addStopHook(() -> {
            synchronized (deliveryMonitor) {
                running.set(false);
            }
            executor.shutdown();
            return CompletableFuture.runAsync(() -> {
                try {
                    if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                        executor.shutdownNow();
                        if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                            logger.warn("Reporting event consumer did not stop before the shutdown timeout");
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    executor.shutdownNow();
                }
            });
        });
    }

    private void consumeUntilStopped() {
        while (running.get() && !Thread.currentThread().isInterrupted()) {
            try {
                consumeConnection();
            } catch (Exception e) {
                if (running.get()) {
                    logger.error("Reporting event consumer disconnected; retrying in 3 seconds", e);
                    sleepBeforeRetry();
                }
            }
        }
    }

    private void consumeConnection() throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(config.getString("rabbitmq.host"));
        factory.setPort(config.getInt("rabbitmq.port"));
        factory.setUsername(config.getString("rabbitmq.username"));
        factory.setPassword(config.getString("rabbitmq.password"));
        factory.setVirtualHost(config.getString("rabbitmq.virtual-host"));
        factory.setAutomaticRecoveryEnabled(true);

        try (com.rabbitmq.client.Connection rabbitConnection = factory.newConnection("report-event-consumer");
             Channel channel = rabbitConnection.createChannel()) {
            String exchange = config.getString("rabbitmq.exchange");
            String queue = config.getString("rabbitmq.queue");
            String deadLetterQueue = config.getString("rabbitmq.dead-letter-queue");
            channel.exchangeDeclare(exchange, "topic", true);
            channel.queueDeclare(deadLetterQueue, true, false, false, null);

            Map<String, Object> queueArguments = new HashMap<>();
            queueArguments.put("x-dead-letter-exchange", "");
            queueArguments.put("x-dead-letter-routing-key", deadLetterQueue);
            queueArguments.put("x-single-active-consumer", true);
            channel.queueDeclare(queue, true, false, false, queueArguments);
            channel.queueBind(queue, exchange, "#");
            channel.basicQos(1);
            channel.basicConsume(queue, false, new DefaultConsumer(channel) {
                @Override
                public void handleDelivery(String consumerTag, Envelope envelope,
                                           AMQP.BasicProperties properties, byte[] body) throws IOException {
                    synchronized (deliveryMonitor) {
                        if (!running.get()) {
                            return;
                        }
                        inFlightDeliveries++;
                    }
                    long deliveryTag = envelope.getDeliveryTag();
                    try {
                        process(body);
                        if (channel.isOpen()) {
                            channel.basicAck(deliveryTag, false);
                        }
                    } catch (IllegalArgumentException e) {
                        logger.error("Rejecting unsupported or malformed reporting event", e);
                        if (channel.isOpen()) {
                            channel.basicReject(deliveryTag, false);
                        }
                    } catch (Exception e) {
                        logger.error("Could not process reporting event; message will be retried", e);
                        if (channel.isOpen()) {
                            channel.basicNack(deliveryTag, false, true);
                            sleepBeforeRetry();
                        }
                    } finally {
                        synchronized (deliveryMonitor) {
                            inFlightDeliveries--;
                            deliveryMonitor.notifyAll();
                        }
                    }
                }
            });

            while (running.get() && channel.isOpen()) {
                Thread.sleep(500);
            }
            awaitInFlightDeliveries();
        }
    }

    private void awaitInFlightDeliveries() throws InterruptedException {
        synchronized (deliveryMonitor) {
            while (inFlightDeliveries > 0) {
                deliveryMonitor.wait();
            }
        }
    }

    private void process(byte[] body) throws Exception {
        JsonNode event = objectMapper.readTree(new String(body, StandardCharsets.UTF_8));
        UUID eventId = UUID.fromString(requiredText(event, "eventId"));
        String eventType = requiredText(event, "eventType");
        String aggregateId = requiredText(event, "aggregateId");
        JsonNode payload = event.get("payload");
        if (payload == null || !payload.isObject()) {
            throw new UnsupportedEventException("Event payload must be a JSON object");
        }

        try (Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (isAlreadyProcessed(connection, eventId)) {
                    connection.commit();
                    return;
                }

                switch (eventType) {
                    case "product.upserted.v1":
                        upsertProduct(connection, payload);
                        break;
                    case "product.deleted.v1":
                        deleteProduct(connection, payload);
                        break;
                    case "order.upserted.v1":
                        upsertOrder(connection, payload);
                        break;
                    case "order.deleted.v1":
                        deleteOrder(connection, payload);
                        break;
                    default:
                        throw new UnsupportedEventException("Unsupported event type: " + eventType);
                }

                recordProcessedEvent(connection, eventId, eventType, aggregateId, payload);
                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private boolean isAlreadyProcessed(Connection connection, UUID eventId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM dbo.ReportSyncLogs WHERE EventID = ?")) {
            statement.setString(1, eventId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private void recordProcessedEvent(Connection connection, UUID eventId, String eventType,
                                      String aggregateId, JsonNode payload) throws SQLException {
        String sourceService = eventType.startsWith("product.") ? "ProductService" : "OrderService";
        String payloadSummary = payload.toString();
        if (payloadSummary.length() > 500) {
            payloadSummary = payloadSummary.substring(0, 500);
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO dbo.ReportSyncLogs (EventID, SourceService, EventType, ReferenceID, PayloadSummary) " +
                        "VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, eventId.toString());
            statement.setString(2, sourceService);
            statement.setString(3, eventType);
            statement.setString(4, aggregateId);
            statement.setString(5, payloadSummary);
            statement.executeUpdate();
        }
    }

    private void upsertProduct(Connection connection, JsonNode product) throws SQLException {
        int productId = requiredInt(product, "productId", "id");
        String name = requiredText(product, "productName", "name");
        int stock = product.path("stockQuantity").asInt(product.path("stock").asInt(0));

        int updated;
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE dbo.ProductReportSummary SET ProductName = ?, StockQuantity = ?, " +
                        "LastSyncedAt = SYSDATETIME() WHERE ProductID = ?")) {
            statement.setString(1, name);
            statement.setInt(2, stock);
            statement.setInt(3, productId);
            updated = statement.executeUpdate();
        }
        if (updated == 0) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO dbo.ProductReportSummary " +
                            "(ProductID, ProductName, StockQuantity, SoldQuantity, TotalRevenue, TotalCost) " +
                            "VALUES (?, ?, ?, 0, 0, 0)")) {
                statement.setInt(1, productId);
                statement.setString(2, name);
                statement.setInt(3, stock);
                statement.executeUpdate();
            }
        }
        refreshProductTotals(connection, productId);
    }

    private void deleteProduct(Connection connection, JsonNode product) throws SQLException {
        int productId = requiredInt(product, "productId", "id");
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM dbo.ProductReportSummary WHERE ProductID = ?")) {
            statement.setInt(1, productId);
            statement.executeUpdate();
        }
    }

    private void upsertOrder(Connection connection, JsonNode order) throws SQLException {
        long orderId = requiredLong(order, "orderId", "id");
        String customerName = order.path("customerName").asText("");
        String status = requiredText(order, "status", "orderStatus").toUpperCase();
        JsonNode items = order.has("items") ? order.get("items") : order.get("orderItems");
        if (items == null || !items.isArray()) {
            throw new UnsupportedEventException("Order event must include an items array");
        }

        int totalItems = 0;
        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        boolean costKnown = true;
        for (JsonNode item : items) {
            int quantity = requiredInt(item, "quantity");
            totalItems += quantity;
            revenue = revenue.add(decimal(item, "subtotal",
                    decimal(item, "unitPrice", BigDecimal.ZERO).multiply(BigDecimal.valueOf(quantity))));
            JsonNode unitCost = item.get("unitCost");
            if (unitCost == null || unitCost.isNull()) {
                costKnown = false;
            } else {
                cost = cost.add(unitCost.decimalValue().multiply(BigDecimal.valueOf(quantity)));
            }
        }
        if (items.isEmpty()) {
            revenue = decimal(order, "totalAmount", BigDecimal.ZERO);
        }
        if ("CANCELLED".equals(status)) {
            revenue = BigDecimal.ZERO;
            cost = BigDecimal.ZERO;
        } else if (!costKnown) {
            cost = null;
        }
        Timestamp orderedAt = timestamp(order.path("createdAt").asText(null));

        int updated;
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE dbo.OrderReportSummary SET CustomerName = ?, OrderStatus = ?, TotalItems = ?, " +
                        "Revenue = ?, Cost = ?, OrderedAt = ?, LastSyncedAt = SYSDATETIME() WHERE OrderID = ?")) {
            statement.setString(1, customerName);
            statement.setString(2, status);
            statement.setInt(3, totalItems);
            statement.setBigDecimal(4, revenue);
            if (cost == null) {
                statement.setNull(5, java.sql.Types.DECIMAL);
            } else {
                statement.setBigDecimal(5, cost);
            }
            statement.setTimestamp(6, orderedAt);
            statement.setLong(7, orderId);
            updated = statement.executeUpdate();
        }
        if (updated == 0) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO dbo.OrderReportSummary " +
                            "(OrderID, CustomerName, OrderStatus, TotalItems, Revenue, Cost, OrderedAt) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                statement.setLong(1, orderId);
                statement.setString(2, customerName);
                statement.setString(3, status);
                statement.setInt(4, totalItems);
                statement.setBigDecimal(5, revenue);
                if (cost == null) {
                    statement.setNull(6, java.sql.Types.DECIMAL);
                } else {
                    statement.setBigDecimal(6, cost);
                }
                statement.setTimestamp(7, orderedAt);
                statement.executeUpdate();
            }
        }

        try (PreparedStatement deleteItems = connection.prepareStatement(
                "DELETE FROM dbo.OrderReportItems WHERE OrderID = ?")) {
            deleteItems.setLong(1, orderId);
            deleteItems.executeUpdate();
        }
        String insertSql = "INSERT INTO dbo.OrderReportItems " +
                "(OrderID, ProductID, ProductName, Quantity, UnitPrice, UnitCost) VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement insertItem = connection.prepareStatement(insertSql)) {
            for (JsonNode item : items) {
                insertItem.setLong(1, orderId);
                insertItem.setInt(2, requiredInt(item, "productId"));
                insertItem.setString(3, item.path("productName").asText(""));
                insertItem.setInt(4, requiredInt(item, "quantity"));
                insertItem.setBigDecimal(5, decimal(item, "unitPrice", BigDecimal.ZERO));
                JsonNode unitCost = item.get("unitCost");
                if (unitCost == null || unitCost.isNull()) {
                    insertItem.setNull(6, java.sql.Types.DECIMAL);
                } else {
                    insertItem.setBigDecimal(6, unitCost.decimalValue());
                }
                insertItem.addBatch();
            }
            insertItem.executeBatch();
        }

        for (JsonNode item : items) {
            refreshProductTotals(connection, requiredInt(item, "productId"));
        }
    }

    private void deleteOrder(Connection connection, JsonNode order) throws SQLException {
        long orderId = requiredLong(order, "orderId", "id");
        List<Integer> productIds = new ArrayList<>();
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT DISTINCT ProductID FROM dbo.OrderReportItems WHERE OrderID = ?")) {
            select.setLong(1, orderId);
            try (ResultSet resultSet = select.executeQuery()) {
                while (resultSet.next()) {
                    productIds.add(resultSet.getInt(1));
                }
            }
        }
        try (PreparedStatement deleteItems = connection.prepareStatement(
                "DELETE FROM dbo.OrderReportItems WHERE OrderID = ?");
             PreparedStatement deleteOrder = connection.prepareStatement(
                     "DELETE FROM dbo.OrderReportSummary WHERE OrderID = ?")) {
            deleteItems.setLong(1, orderId);
            deleteItems.executeUpdate();
            deleteOrder.setLong(1, orderId);
            deleteOrder.executeUpdate();
        }
        for (Integer productId : productIds) {
            refreshProductTotals(connection, productId);
        }
    }

    private void refreshProductTotals(Connection connection, int productId) throws SQLException {
        String sql = "UPDATE product SET " +
                "SoldQuantity = COALESCE((SELECT SUM(item.Quantity) " +
                "FROM dbo.OrderReportItems item INNER JOIN dbo.OrderReportSummary orders " +
                "ON orders.OrderID = item.OrderID WHERE item.ProductID = product.ProductID " +
                "AND orders.OrderStatus <> 'CANCELLED'), 0), " +
                "TotalRevenue = COALESCE((SELECT SUM(item.Revenue) " +
                "FROM dbo.OrderReportItems item INNER JOIN dbo.OrderReportSummary orders " +
                "ON orders.OrderID = item.OrderID WHERE item.ProductID = product.ProductID " +
                "AND orders.OrderStatus <> 'CANCELLED'), 0), " +
                "TotalCost = CASE WHEN EXISTS (SELECT 1 FROM dbo.OrderReportItems item " +
                "INNER JOIN dbo.OrderReportSummary orders ON orders.OrderID = item.OrderID " +
                "WHERE item.ProductID = product.ProductID AND orders.OrderStatus <> 'CANCELLED' " +
                "AND item.UnitCost IS NULL) THEN NULL ELSE COALESCE((SELECT SUM(item.Cost) " +
                "FROM dbo.OrderReportItems item INNER JOIN dbo.OrderReportSummary orders " +
                "ON orders.OrderID = item.OrderID WHERE item.ProductID = product.ProductID " +
                "AND orders.OrderStatus <> 'CANCELLED'), 0) END, LastSyncedAt = SYSDATETIME() " +
                "FROM dbo.ProductReportSummary product WHERE product.ProductID = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, productId);
            statement.executeUpdate();
        }
    }

    private String requiredText(JsonNode node, String... fieldNames) {
        for (String fieldName : fieldNames) {
            JsonNode value = node.get(fieldName);
            if (value != null && !value.isNull() && !value.asText().trim().isEmpty()) {
                return value.asText();
            }
        }
        throw new UnsupportedEventException("Missing required text field: " + String.join("/", fieldNames));
    }

    private int requiredInt(JsonNode node, String... fieldNames) {
        long value = requiredLong(node, fieldNames);
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new UnsupportedEventException("Integer field is out of range: " + String.join("/", fieldNames));
        }
        return (int) value;
    }

    private long requiredLong(JsonNode node, String... fieldNames) {
        for (String fieldName : fieldNames) {
            JsonNode value = node.get(fieldName);
            if (value != null && value.canConvertToLong()) {
                return value.asLong();
            }
        }
        throw new UnsupportedEventException("Missing required integer field: " + String.join("/", fieldNames));
    }

    private BigDecimal decimal(JsonNode node, String fieldName, BigDecimal fallback) {
        JsonNode value = node.get(fieldName);
        return value == null || value.isNull() ? fallback : value.decimalValue();
    }

    private Timestamp timestamp(String value) {
        if (value == null || value.trim().isEmpty()) {
            return Timestamp.from(Instant.now());
        }
        return Timestamp.valueOf(LocalDateTime.parse(value));
    }

    private void sleepBeforeRetry() {
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class UnsupportedEventException extends IllegalArgumentException {
        private UnsupportedEventException(String message) {
            super(message);
        }
    }
}
