package services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.ConnectionFactory;
import com.typesafe.config.Config;
import play.Logger;
import play.db.Database;
import play.inject.ApplicationLifecycle;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Singleton
public class OutboxEventPublisher {

    private static final Logger.ALogger logger = Logger.of(OutboxEventPublisher.class);
    private static final String INITIAL_SNAPSHOT = "initial-order-snapshot-v1";

    private final Database database;
    private final Config config;
    private final ObjectMapper objectMapper;
    private final ScheduledExecutorService executor;

    @Inject
    public OutboxEventPublisher(Database database, Config config, ApplicationLifecycle lifecycle) {
        this.database = database;
        this.config = config;
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "order-outbox-publisher");
            thread.setDaemon(true);
            return thread;
        });
        this.executor.scheduleWithFixedDelay(this::dispatchSafely, 0, 1, TimeUnit.SECONDS);
        lifecycle.addStopHook(() -> {
            executor.shutdown();
            return CompletableFuture.runAsync(() -> {
                try {
                    if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                        executor.shutdownNow();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    executor.shutdownNow();
                }
            });
        });
    }

    public void enqueue(java.sql.Connection connection, String eventType, String aggregateId, Object payload)
            throws SQLException {
        final String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new SQLException("Could not serialize order event " + eventType, e);
        }

        String sql = "INSERT INTO dbo.OutboxEvents (EventID, EventType, AggregateID, Payload) VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, UUID.randomUUID().toString());
            statement.setString(2, eventType);
            statement.setString(3, aggregateId);
            statement.setString(4, payloadJson);
            statement.executeUpdate();
        }
    }

    private void dispatchSafely() {
        try {
            dispatchBatch();
        } catch (Exception e) {
            if (!Thread.currentThread().isInterrupted()) {
                logger.error("Failed to dispatch Order Service outbox events; they will be retried", e);
            }
        }
    }

    private void dispatchBatch() throws Exception {
        try (java.sql.Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            enqueueInitialSnapshotIfNeeded(connection);

            List<OutboxEvent> events = loadPendingEvents(connection);
            if (events.isEmpty()) {
                connection.commit();
                return;
            }

            ConnectionFactory factory = new ConnectionFactory();
            factory.setHost(config.getString("rabbitmq.host"));
            factory.setPort(config.getInt("rabbitmq.port"));
            factory.setUsername(config.getString("rabbitmq.username"));
            factory.setPassword(config.getString("rabbitmq.password"));
            factory.setVirtualHost(config.getString("rabbitmq.virtual-host"));

            try (com.rabbitmq.client.Connection rabbitConnection = factory.newConnection("order-outbox");
                 Channel channel = rabbitConnection.createChannel()) {
                channel.exchangeDeclare(config.getString("rabbitmq.exchange"), "topic", true);
                channel.confirmSelect();
                List<String> returnedEventIds = new CopyOnWriteArrayList<>();
                channel.addReturnListener((replyCode, replyText, exchange, routingKey, properties, body) ->
                        returnedEventIds.add(properties.getMessageId()));

                for (OutboxEvent event : events) {
                    AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                            .contentType("application/json")
                            .deliveryMode(2)
                            .messageId(event.eventId)
                            .build();
                    channel.basicPublish(
                            config.getString("rabbitmq.exchange"),
                            event.eventType,
                            true,
                            properties,
                            createEnvelope(event).getBytes(StandardCharsets.UTF_8));
                }
                channel.waitForConfirmsOrDie(5000);
                if (!returnedEventIds.isEmpty()) {
                    throw new IllegalStateException("RabbitMQ has no bound queue for event(s): " + returnedEventIds);
                }

                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE dbo.OutboxEvents SET PublishedAt = SYSDATETIME(), LastError = NULL " +
                                "WHERE EventID = ? AND PublishedAt IS NULL")) {
                    for (OutboxEvent event : events) {
                        statement.setString(1, event.eventId);
                        statement.addBatch();
                    }
                    statement.executeBatch();
                }
                connection.commit();
                logger.info("Published {} Order Service event(s)", events.size());
            } catch (Exception e) {
                connection.rollback();
                if (!Thread.currentThread().isInterrupted()) {
                    recordFailure(events, e);
                }
                throw e;
            }
        }
    }

    private String createEnvelope(OutboxEvent event) throws IOException {
        ObjectNode envelope = objectMapper.createObjectNode();
        envelope.put("eventId", event.eventId);
        envelope.put("eventType", event.eventType);
        envelope.put("aggregateId", event.aggregateId);
        envelope.put("occurredAt", event.occurredAt.toInstant().toString());
        envelope.set("payload", objectMapper.readTree(event.payload));
        return objectMapper.writeValueAsString(envelope);
    }

    private List<OutboxEvent> loadPendingEvents(java.sql.Connection connection) throws SQLException {
        List<OutboxEvent> events = new ArrayList<>();
        String sql = "SELECT TOP (25) EventID, EventType, AggregateID, Payload, OccurredAt " +
                "FROM dbo.OutboxEvents WITH (UPDLOCK, READPAST, ROWLOCK) " +
                "WHERE PublishedAt IS NULL ORDER BY OccurredAt, EventID";
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            while (resultSet.next()) {
                events.add(new OutboxEvent(
                        resultSet.getString("EventID"),
                        resultSet.getString("EventType"),
                        resultSet.getString("AggregateID"),
                        resultSet.getString("Payload"),
                        resultSet.getTimestamp("OccurredAt")));
            }
        }
        return events;
    }

    private void enqueueInitialSnapshotIfNeeded(java.sql.Connection connection) throws SQLException {
        try (PreparedStatement check = connection.prepareStatement(
                "SELECT 1 FROM dbo.OutboxState WITH (UPDLOCK, HOLDLOCK) WHERE StateKey = ?")) {
            check.setString(1, INITIAL_SNAPSHOT);
            try (ResultSet resultSet = check.executeQuery()) {
                if (resultSet.next()) {
                    return;
                }
            }
        }

        Map<Long, ObjectNode> orders = new LinkedHashMap<>();
        String sql = "SELECT o.OrderID, o.CustomerName, o.CustomerPhone, o.CustomerEmail, " +
                "o.CustomerAddress, o.TotalAmount, o.Status, o.CreatedAt, o.UpdatedAt, " +
                "i.OrderItemID, i.ProductID, i.ProductName, i.Quantity, i.UnitPrice, i.UnitCost, i.Subtotal " +
                "FROM dbo.Orders o LEFT JOIN dbo.OrderItems i ON i.OrderID = o.OrderID " +
                "ORDER BY o.OrderID, i.OrderItemID";
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            while (resultSet.next()) {
                long orderId = resultSet.getLong("OrderID");
                ObjectNode order = orders.get(orderId);
                if (order == null) {
                    order = objectMapper.createObjectNode();
                    order.put("orderId", orderId);
                    order.put("customerName", resultSet.getString("CustomerName"));
                    putNullable(order, "customerPhone", resultSet.getString("CustomerPhone"));
                    putNullable(order, "customerEmail", resultSet.getString("CustomerEmail"));
                    putNullable(order, "customerAddress", resultSet.getString("CustomerAddress"));
                    order.put("totalAmount", resultSet.getBigDecimal("TotalAmount"));
                    order.put("status", resultSet.getString("Status"));
                    putTimestamp(order, "createdAt", resultSet.getTimestamp("CreatedAt"));
                    putTimestamp(order, "updatedAt", resultSet.getTimestamp("UpdatedAt"));
                    order.set("items", objectMapper.createArrayNode());
                    orders.put(orderId, order);
                }

                long itemId = resultSet.getLong("OrderItemID");
                if (!resultSet.wasNull()) {
                    ArrayNode items = (ArrayNode) order.get("items");
                    ObjectNode item = items.addObject();
                    item.put("orderItemId", itemId);
                    item.put("orderId", orderId);
                    item.put("productId", resultSet.getInt("ProductID"));
                    item.put("productName", resultSet.getString("ProductName"));
                    item.put("quantity", resultSet.getInt("Quantity"));
                    item.put("unitPrice", resultSet.getBigDecimal("UnitPrice"));
                    item.put("unitCost", resultSet.getBigDecimal("UnitCost"));
                    item.put("subtotal", resultSet.getBigDecimal("Subtotal"));
                }
            }
        }

        for (Map.Entry<Long, ObjectNode> entry : orders.entrySet()) {
            enqueue(connection, "order.upserted.v1", entry.getKey().toString(), entry.getValue());
        }
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO dbo.OutboxState (StateKey) VALUES (?)")) {
            insert.setString(1, INITIAL_SNAPSHOT);
            insert.executeUpdate();
        }
    }

    private void putNullable(ObjectNode node, String field, String value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }

    private void putTimestamp(ObjectNode node, String field, Timestamp value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, value.toLocalDateTime().toString());
        }
    }

    private void recordFailure(List<OutboxEvent> events, Exception error) {
        String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        if (message.length() > 2000) {
            message = message.substring(0, 2000);
        }
        try (java.sql.Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE dbo.OutboxEvents SET Attempts = Attempts + 1, LastError = ? " +
                             "WHERE EventID = ? AND PublishedAt IS NULL")) {
            for (OutboxEvent event : events) {
                statement.setString(1, message);
                statement.setString(2, event.eventId);
                statement.addBatch();
            }
            statement.executeBatch();
        } catch (SQLException e) {
            logger.error("Could not record outbox delivery failure", e);
        }
    }

    private static final class OutboxEvent {
        private final String eventId;
        private final String eventType;
        private final String aggregateId;
        private final String payload;
        private final Timestamp occurredAt;

        private OutboxEvent(String eventId, String eventType, String aggregateId, String payload, Timestamp occurredAt) {
            this.eventId = eventId;
            this.eventType = eventType;
            this.aggregateId = aggregateId;
            this.payload = payload;
            this.occurredAt = occurredAt;
        }
    }
}
