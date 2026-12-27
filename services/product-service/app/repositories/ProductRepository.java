package repositories;

import models.Product;
import play.Logger;
import utils.DatabaseUtil;
import services.OutboxEventPublisher;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Repository để thao tác với database cho Product
 */
@Singleton
public class ProductRepository {
    
    private static final Logger.ALogger logger = Logger.of(ProductRepository.class);
    private final DatabaseUtil databaseUtil;
    private final OutboxEventPublisher outboxEventPublisher;
    
    @Inject
    public ProductRepository(DatabaseUtil databaseUtil, OutboxEventPublisher outboxEventPublisher) {
        this.databaseUtil = databaseUtil;
        this.outboxEventPublisher = outboxEventPublisher;
    }
    
    public List<Product> findAll() {
        List<Product> products = new ArrayList<>();
        String sql = "SELECT * FROM Products ORDER BY ProductID";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(sql);
            
            while (rs.next()) {
                products.add(mapResultSetToProduct(rs));
            }
        } catch (SQLException e) {
            logger.error("Error finding all products", e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return products;
    }
    
    public List<Product> searchByName(String searchTerm) {
        List<Product> products = new ArrayList<>();
        String sql = "SELECT * FROM Products WHERE ProductName LIKE ? OR Description LIKE ? ORDER BY ProductID";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            String searchPattern = "%" + searchTerm + "%";
            pstmt.setString(1, searchPattern);
            pstmt.setString(2, searchPattern);
            
            ResultSet rs = pstmt.executeQuery();
            
            while (rs.next()) {
                products.add(mapResultSetToProduct(rs));
            }
        } catch (SQLException e) {
            logger.error("Error searching products by term: {}", searchTerm, e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return products;
    }
    
    public Optional<Product> findById(Integer productId) {
        String sql = "SELECT * FROM Products WHERE ProductID = ?";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, productId);
            
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                return Optional.of(mapResultSetToProduct(rs));
            }
        } catch (SQLException e) {
            logger.error("Error finding product by ID: {}", productId, e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return Optional.empty();
    }
    
    public Product create(Product product) {
        String sql = "INSERT INTO Products (ProductName, Description, Price, Cost, StockQuantity, IsActive) VALUES (?, ?, ?, ?, ?, ?)";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            conn.setAutoCommit(false);
            try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                pstmt.setString(1, product.getProductName());
                pstmt.setString(2, product.getDescription());
                pstmt.setBigDecimal(3, product.getPrice());
                pstmt.setBigDecimal(4, product.getCost() != null ? product.getCost() : BigDecimal.ZERO);
                pstmt.setInt(5, product.getStockQuantity());
                pstmt.setBoolean(6, product.getIsActive());
                pstmt.executeUpdate();

                try (ResultSet generatedKeys = pstmt.getGeneratedKeys()) {
                    if (!generatedKeys.next()) {
                        throw new SQLException("Creating product failed, no ID obtained.");
                    }
                    product.setProductId(generatedKeys.getInt(1));
                }
            }

            Product createdProduct = findById(conn, product.getProductId())
                    .orElseThrow(() -> new SQLException("Created product could not be reloaded."));
            outboxEventPublisher.enqueue(
                    conn, "product.upserted.v1", createdProduct.getProductId().toString(), createdProduct);
            conn.commit();
            logger.info("Created product with ID: {}", product.getProductId());
            return createdProduct;
            
        } catch (SQLException e) {
            rollback(conn, e);
            logger.error("Error creating product", e);
            throw new RuntimeException("Failed to create product", e);
        } finally {
            restoreAutoCommit(conn);
            databaseUtil.closeConnection(conn);
        }
    }
    
    public boolean update(Integer productId, Product product) {
        String sql = "UPDATE Products SET ProductName = ?, Description = ?, Price = ?, Cost = ?, StockQuantity = ?, IsActive = ?, UpdatedAt = SYSDATETIME() WHERE ProductID = ?";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            conn.setAutoCommit(false);
            int affectedRows;
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, product.getProductName());
                pstmt.setString(2, product.getDescription());
                pstmt.setBigDecimal(3, product.getPrice());
                pstmt.setBigDecimal(4, product.getCost() != null ? product.getCost() : BigDecimal.ZERO);
                pstmt.setInt(5, product.getStockQuantity());
                pstmt.setBoolean(6, product.getIsActive());
                pstmt.setInt(7, productId);
                affectedRows = pstmt.executeUpdate();
            }

            if (affectedRows > 0) {
                Product updatedProduct = findById(conn, productId)
                        .orElseThrow(() -> new SQLException("Updated product could not be reloaded."));
                outboxEventPublisher.enqueue(conn, "product.upserted.v1", productId.toString(), updatedProduct);
                conn.commit();
                logger.info("Updated product with ID: {}", productId);
                return true;
            }
            conn.rollback();
        } catch (SQLException e) {
            rollback(conn, e);
            logger.error("Error updating product: {}", productId, e);
            throw new RuntimeException("Failed to update product", e);
        } finally {
            restoreAutoCommit(conn);
            databaseUtil.closeConnection(conn);
        }
        
        return false;
    }
    
    public boolean delete(Integer productId) {
        String sql = "DELETE FROM Products WHERE ProductID = ?";
        
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            conn.setAutoCommit(false);
            Optional<Product> existingProduct = findById(conn, productId);
            if (!existingProduct.isPresent()) {
                conn.rollback();
                return false;
            }
            int affectedRows;
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, productId);
                affectedRows = pstmt.executeUpdate();
            }

            if (affectedRows > 0) {
                outboxEventPublisher.enqueue(
                        conn, "product.deleted.v1", productId.toString(), existingProduct.get());
                conn.commit();
                logger.info("Deleted product with ID: {}", productId);
                return true;
            }
            conn.rollback();
        } catch (SQLException e) {
            rollback(conn, e);
            logger.error("Error deleting product: {}", productId, e);
            throw new RuntimeException("Failed to delete product", e);
        } finally {
            restoreAutoCommit(conn);
            databaseUtil.closeConnection(conn);
        }
        
        return false;
    }
    
    public boolean decreaseStock(Integer productId, Integer quantity) {
        return changeStock(productId, quantity, false);
    }
    
    public boolean increaseStock(Integer productId, Integer quantity) {
        return changeStock(productId, quantity, true);
    }

    private boolean changeStock(Integer productId, Integer quantity, boolean increase) {
        String sql = increase
                ? "UPDATE Products SET StockQuantity = StockQuantity + ?, UpdatedAt = SYSDATETIME() WHERE ProductID = ?"
                : "UPDATE Products SET StockQuantity = StockQuantity - ?, UpdatedAt = SYSDATETIME() WHERE ProductID = ? AND StockQuantity >= ?";
        Connection conn = null;
        try {
            conn = databaseUtil.getConnection();
            conn.setAutoCommit(false);
            int affectedRows;
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, quantity);
                pstmt.setInt(2, productId);
                if (!increase) {
                    pstmt.setInt(3, quantity);
                }
                affectedRows = pstmt.executeUpdate();
            }

            if (affectedRows > 0) {
                Product updatedProduct = findById(conn, productId)
                        .orElseThrow(() -> new SQLException("Updated product could not be reloaded."));
                outboxEventPublisher.enqueue(conn, "product.upserted.v1", productId.toString(), updatedProduct);
                conn.commit();
                logger.info("{} stock for product {}: {} units",
                        increase ? "Increased" : "Decreased", productId, quantity);
                return true;
            }
            conn.rollback();
        } catch (SQLException e) {
            rollback(conn, e);
            logger.error("Error {} stock for product: {}", increase ? "increasing" : "decreasing", productId, e);
            throw new RuntimeException("Failed to update product stock", e);
        } finally {
            restoreAutoCommit(conn);
            databaseUtil.closeConnection(conn);
        }
        
        return false;
    }

    private Optional<Product> findById(Connection conn, Integer productId) throws SQLException {
        String sql = "SELECT * FROM Products WHERE ProductID = ?";
        try (PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setInt(1, productId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapResultSetToProduct(resultSet)) : Optional.empty();
            }
        }
    }

    private void rollback(Connection conn, SQLException cause) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException rollbackError) {
                cause.addSuppressed(rollbackError);
                logger.error("Could not roll back product and outbox transaction", rollbackError);
            }
        }
    }

    private void restoreAutoCommit(Connection conn) {
        if (conn != null) {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException e) {
                logger.error("Could not restore auto-commit for product connection", e);
            }
        }
    }
    
    private Product mapResultSetToProduct(ResultSet rs) throws SQLException {
        Product product = new Product();
        product.setProductId(rs.getInt("ProductID"));
        product.setProductName(rs.getString("ProductName"));
        product.setDescription(rs.getString("Description"));
        product.setPrice(rs.getBigDecimal("Price"));
        
        // Read Cost from database
        BigDecimal cost = rs.getBigDecimal("Cost");
        product.setCost(cost != null ? cost : java.math.BigDecimal.ZERO);
        
        product.setStockQuantity(rs.getInt("StockQuantity"));
        product.setIsActive(rs.getBoolean("IsActive"));
        
        Timestamp createdAt = rs.getTimestamp("CreatedAt");
        if (createdAt != null) {
            product.setCreatedAt(createdAt.toLocalDateTime());
        }
        
        Timestamp updatedAt = rs.getTimestamp("UpdatedAt");
        if (updatedAt != null) {
            product.setUpdatedAt(updatedAt.toLocalDateTime());
        }
        
        return product;
    }
}
