package repositories;

import models.Order;
import models.OrderItem;
import play.Logger;
import utils.DatabaseUtil;
import services.OutboxEventPublisher;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Lớp repository thao tác với cơ sở dữ liệu cho Order và OrderItem.
 * Thực hiện các thao tác CRUD và truy vấn phức tạp.
 */
@Singleton
public class OrderRepository {
    
    private static final Logger.ALogger logger = Logger.of(OrderRepository.class);
    
    private final DatabaseUtil databaseUtil;
    private final OutboxEventPublisher outboxEventPublisher;
    
    /**
     * Hàm khởi tạo nhận tiện ích cơ sở dữ liệu thông qua cơ chế tiêm phụ thuộc.
     * @param databaseUtil Tiện ích quản lý kết nối cơ sở dữ liệu
     */
    @Inject
    public OrderRepository(DatabaseUtil databaseUtil, OutboxEventPublisher outboxEventPublisher) {
        this.databaseUtil = databaseUtil;
        this.outboxEventPublisher = outboxEventPublisher;
    }
    
    /**
     * Lấy danh sách tất cả đơn hàng
     * @return List các đơn hàng
     */
    public List<Order> findAll() {
        return findOrders(null, null);
    }

    public List<Order> findOrders(String search, String status) {
        List<Order> orders = new ArrayList<>();
        String sql = "SELECT OrderID, CustomerName, CustomerPhone, CustomerEmail, CustomerAddress, TotalAmount, Status, CreatedAt, UpdatedAt " +
                    "FROM Orders " +
                    "WHERE (? IS NULL OR Status = ?) " +
                    "AND (? IS NULL " +
                    "OR CHARINDEX(?, LOWER(CustomerName)) > 0 " +
                    "OR CHARINDEX(?, LOWER(ISNULL(CustomerPhone, ''))) > 0 " +
                    "OR CHARINDEX(?, LOWER(ISNULL(CustomerEmail, ''))) > 0 " +
                    "OR CHARINDEX(?, LOWER(CONVERT(NVARCHAR(20), OrderID))) > 0) " +
                    "ORDER BY CreatedAt DESC";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                String normalizedSearch = search == null ? null : search.toLowerCase(java.util.Locale.ROOT);
                String normalizedStatus = status == null ? null : status.toUpperCase(java.util.Locale.ROOT);
                stmt.setString(1, normalizedStatus);
                stmt.setString(2, normalizedStatus);
                stmt.setString(3, normalizedSearch);
                stmt.setString(4, normalizedSearch);
                stmt.setString(5, normalizedSearch);
                stmt.setString(6, normalizedSearch);
                stmt.setString(7, normalizedSearch);

                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        Order order = mapResultSetToOrder(rs);
                        order.setItems(findItemsByOrderId(order.getOrderId()));
                        orders.add(order);
                    }
                }
            }
            
            logger.info("Found {} orders (search={}, status={})", orders.size(), search, status);
        } catch (SQLException e) {
            logger.error("Error finding all orders", e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return orders;
    }
    
    /**
     * Tìm đơn hàng theo ID
     * @param orderId ID của đơn hàng
     * @return Optional chứa Order nếu tìm thấy
     */
    public Optional<Order> findById(Long orderId) {
        String sql = "SELECT OrderID, CustomerName, CustomerPhone, CustomerEmail, CustomerAddress, TotalAmount, Status, CreatedAt, UpdatedAt " +
                    "FROM Orders WHERE OrderID = ?";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setLong(1, orderId);
            
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                Order order = mapResultSetToOrder(rs);
                // Nạp các mặt hàng của đơn hàng này
                order.setItems(findItemsByOrderId(order.getOrderId()));
                logger.info("Found order with ID: {}", orderId);
                return Optional.of(order);
            }
        } catch (SQLException e) {
            logger.error("Error finding order by ID: {}", orderId, e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return Optional.empty();
    }

    private Optional<Order> loadOrder(Connection conn, Long orderId) throws SQLException {
        String sql = "SELECT OrderID, CustomerName, CustomerPhone, CustomerEmail, CustomerAddress, " +
                "TotalAmount, Status, CreatedAt, UpdatedAt FROM Orders WHERE OrderID = ?";
        Order order;
        try (PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setLong(1, orderId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                order = mapResultSetToOrder(resultSet);
            }
        }
        order.setItems(loadItems(conn, orderId));
        return Optional.of(order);
    }
    
    /**
     * Lấy danh sách sản phẩm trong đơn hàng
     * @param orderId ID của đơn hàng
     * @return List các OrderItem
     */
    public List<OrderItem> findItemsByOrderId(Long orderId) {
        List<OrderItem> items = new ArrayList<>();
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            items = loadItems(conn, orderId);
        } catch (SQLException e) {
            logger.error("Error finding items for order: {}", orderId, e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return items;
    }

    private List<OrderItem> loadItems(Connection conn, Long orderId) throws SQLException {
        List<OrderItem> items = new ArrayList<>();
        String sql = "SELECT OrderItemID, OrderID, ProductID, ProductName, Quantity, UnitPrice, UnitCost, Subtotal " +
                "FROM OrderItems WHERE OrderID = ?";
        try (PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setLong(1, orderId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    items.add(mapResultSetToOrderItem(resultSet));
                }
            }
        }
        return items;
    }
    
    /**
     * Tạo đơn hàng mới
     * @param order Đơn hàng cần tạo
     * @return Order đã được tạo với ID
     */
    public Order create(Order order) {
        String orderSql = "INSERT INTO Orders (CustomerName, CustomerPhone, CustomerEmail, CustomerAddress, TotalAmount, Status) " +
                         "VALUES (?, ?, ?, ?, ?, ?)";
        String itemSql = "INSERT INTO OrderItems (OrderID, ProductID, ProductName, Quantity, UnitPrice, UnitCost, Subtotal) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?)";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            conn.setAutoCommit(false); // Start transaction
            
            // Thêm đơn hàng
            PreparedStatement orderStmt = conn.prepareStatement(orderSql, Statement.RETURN_GENERATED_KEYS);
            orderStmt.setString(1, order.getCustomerName());
            orderStmt.setString(2, order.getCustomerPhone());
            orderStmt.setString(3, order.getCustomerEmail());
            orderStmt.setString(4, order.getCustomerAddress());
            orderStmt.setBigDecimal(5, order.getTotalAmount());
            orderStmt.setString(6, order.getStatus());
            
            int affectedRows = orderStmt.executeUpdate();
            
            if (affectedRows == 0) {
                throw new SQLException("Creating order failed, no rows affected.");
            }
            
            // Lấy OrderID vừa được sinh
            ResultSet generatedKeys = orderStmt.getGeneratedKeys();
            if (generatedKeys.next()) {
                order.setOrderId(generatedKeys.getLong(1));
            } else {
                throw new SQLException("Creating order failed, no ID obtained.");
            }
            
            // Thêm các mặt hàng của đơn hàng
            PreparedStatement itemStmt = conn.prepareStatement(itemSql);
            for (OrderItem item : order.getItems()) {
                itemStmt.setLong(1, order.getOrderId());
                itemStmt.setInt(2, item.getProductId());
                itemStmt.setString(3, item.getProductName());
                itemStmt.setInt(4, item.getQuantity());
                itemStmt.setBigDecimal(5, item.getUnitPrice());
                if (item.getUnitCost() == null) {
                    itemStmt.setNull(6, java.sql.Types.DECIMAL);
                } else {
                    itemStmt.setBigDecimal(6, item.getUnitCost());
                }
                itemStmt.setBigDecimal(7, item.getSubtotal());
                itemStmt.addBatch();
            }
            itemStmt.executeBatch();

            Order persistedOrder = loadOrder(conn, order.getOrderId())
                    .orElseThrow(() -> new SQLException("Created order could not be reloaded."));
            outboxEventPublisher.enqueue(conn, "order.upserted.v1",
                    persistedOrder.getOrderId().toString(), persistedOrder);
            conn.commit(); // Commit transaction
            logger.info("Created order with ID: {}", order.getOrderId());
            
            return persistedOrder;
            
        } catch (SQLException e) {
            logger.error("Error creating order", e);
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException ex) {
                    logger.error("Error rolling back transaction", ex);
                }
            }
            throw new RuntimeException("Failed to create order", e);
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException e) {
                    logger.error("Error resetting auto-commit", e);
                }
            }
            databaseUtil.closeConnection(conn);
        }
    }
    
    /**
     * Cập nhật thông tin đơn hàng
     * @param orderId ID của đơn hàng cần cập nhật
     * @param order Thông tin cập nhật
     * @return true nếu cập nhật thành công
     */
    public boolean update(Long orderId, Order order) {
        String sql = "UPDATE Orders SET CustomerName = ?, CustomerPhone = ?, CustomerEmail = ?, CustomerAddress = ?, Status = ?, UpdatedAt = SYSDATETIME() " +
                    "WHERE OrderID = ?";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            conn.setAutoCommit(false);
            int affectedRows;
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, order.getCustomerName());
                pstmt.setString(2, order.getCustomerPhone());
                pstmt.setString(3, order.getCustomerEmail());
                pstmt.setString(4, order.getCustomerAddress());
                pstmt.setString(5, order.getStatus());
                pstmt.setLong(6, orderId);
                affectedRows = pstmt.executeUpdate();
            }

            if (affectedRows > 0) {
                Order updatedOrder = loadOrder(conn, orderId)
                        .orElseThrow(() -> new SQLException("Updated order could not be reloaded."));
                outboxEventPublisher.enqueue(conn, "order.upserted.v1", orderId.toString(), updatedOrder);
                conn.commit();
                logger.info("Updated order with ID: {}", orderId);
                return true;
            }
            conn.rollback();
        } catch (SQLException e) {
            logger.error("Error updating order: {}", orderId, e);
            rollback(conn, e);
            throw new RuntimeException("Failed to update order", e);
        } finally {
            restoreAutoCommit(conn);
            databaseUtil.closeConnection(conn);
        }
        
        return false;
    }
    
    /**
     * Cập nhật trạng thái đơn hàng
     * @param orderId ID của đơn hàng
     * @param status Trạng thái mới
     * @return true nếu cập nhật thành công
     */
    public boolean updateStatus(Long orderId, String status) {
        String sql = "UPDATE Orders SET Status = ?, UpdatedAt = SYSDATETIME() WHERE OrderID = ?";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            conn.setAutoCommit(false);
            int affectedRows;
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, status);
                pstmt.setLong(2, orderId);
                affectedRows = pstmt.executeUpdate();
            }

            if (affectedRows > 0) {
                Order updatedOrder = loadOrder(conn, orderId)
                        .orElseThrow(() -> new SQLException("Updated order could not be reloaded."));
                outboxEventPublisher.enqueue(conn, "order.upserted.v1", orderId.toString(), updatedOrder);
                conn.commit();
                logger.info("Updated status for order {}: {}", orderId, status);
                return true;
            }
            conn.rollback();
        } catch (SQLException e) {
            logger.error("Error updating order status: {}", orderId, e);
            rollback(conn, e);
            throw new RuntimeException("Failed to update order status", e);
        } finally {
            restoreAutoCommit(conn);
            databaseUtil.closeConnection(conn);
        }
        
        return false;
    }
    
    /**
     * Xóa đơn hàng
     * @param orderId ID của đơn hàng cần xóa
     * @return true nếu xóa thành công
     */
    public boolean delete(Long orderId) {
        String deleteItemsSql = "DELETE FROM OrderItems WHERE OrderID = ?";
        String deleteOrderSql = "DELETE FROM Orders WHERE OrderID = ?";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            conn.setAutoCommit(false); // Start transaction
            
            // Xóa các mặt hàng trước để thỏa mãn ràng buộc khóa ngoại
            PreparedStatement deleteItemsStmt = conn.prepareStatement(deleteItemsSql);
            deleteItemsStmt.setLong(1, orderId);
            deleteItemsStmt.executeUpdate();
            
            // Xóa đơn hàng
            PreparedStatement deleteOrderStmt = conn.prepareStatement(deleteOrderSql);
            deleteOrderStmt.setLong(1, orderId);
            int affectedRows = deleteOrderStmt.executeUpdate();

            if (affectedRows > 0) {
                outboxEventPublisher.enqueue(conn, "order.deleted.v1",
                        orderId.toString(), Collections.singletonMap("orderId", orderId));
                conn.commit(); // Commit transaction
                logger.info("Deleted order with ID: {}", orderId);
                return true;
            }
            conn.rollback();
            
        } catch (SQLException e) {
            logger.error("Error deleting order: {}", orderId, e);
            rollback(conn, e);
            throw new RuntimeException("Failed to delete order", e);
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException e) {
                    logger.error("Error resetting auto-commit", e);
                }
            }
            databaseUtil.closeConnection(conn);
        }
        
        return false;
    }
    
    /**
     * Lấy danh sách đơn hàng theo trạng thái
     * @param status Trạng thái cần tìm
     * @return List các đơn hàng
     */
    public List<Order> findByStatus(String status) {
        return findOrders(null, status);
    }
    
    /**
     * Chuyển ResultSet thành đối tượng Order
     * @param rs ResultSet từ query
     * @return Đối tượng Order
     * @throws SQLException nếu có lỗi đọc dữ liệu
     */
    private Order mapResultSetToOrder(ResultSet rs) throws SQLException {
        Order order = new Order();
        order.setOrderId(rs.getLong("OrderID"));
        order.setCustomerName(rs.getString("CustomerName"));
        order.setCustomerPhone(rs.getString("CustomerPhone"));
        order.setCustomerEmail(rs.getString("CustomerEmail"));
        order.setCustomerAddress(rs.getString("CustomerAddress"));
        order.setTotalAmount(rs.getBigDecimal("TotalAmount"));
        order.setStatus(rs.getString("Status"));
        
        Timestamp createdAt = rs.getTimestamp("CreatedAt");
        if (createdAt != null) {
            order.setCreatedAt(createdAt.toLocalDateTime());
        }
        
        Timestamp updatedAt = rs.getTimestamp("UpdatedAt");
        if (updatedAt != null) {
            order.setUpdatedAt(updatedAt.toLocalDateTime());
        }
        
        return order;
    }
    
    /**
     * Chuyển ResultSet thành đối tượng OrderItem
     * @param rs ResultSet từ query
     * @return Đối tượng OrderItem
     * @throws SQLException nếu có lỗi đọc dữ liệu
     */
    private OrderItem mapResultSetToOrderItem(ResultSet rs) throws SQLException {
        OrderItem item = new OrderItem();
        item.setOrderItemId(rs.getLong("OrderItemID"));
        item.setOrderId(rs.getLong("OrderID"));
        item.setProductId(rs.getInt("ProductID"));
        item.setProductName(rs.getString("ProductName"));
        item.setQuantity(rs.getInt("Quantity"));
        item.setUnitPrice(rs.getBigDecimal("UnitPrice"));
        item.setUnitCost(rs.getBigDecimal("UnitCost"));
        item.setSubtotal(rs.getBigDecimal("Subtotal"));
        return item;
    }

    private void rollback(Connection conn, SQLException cause) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException rollbackError) {
                cause.addSuppressed(rollbackError);
                logger.error("Could not roll back order and outbox transaction", rollbackError);
            }
        }
    }

    private void restoreAutoCommit(Connection conn) {
        if (conn != null) {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException e) {
                logger.error("Could not restore auto-commit for order connection", e);
            }
        }
    }
}
