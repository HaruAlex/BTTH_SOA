package repositories;

import models.DashboardReport;
import models.OrderReport;
import models.ProductReport;
import play.Logger;
import services.ReportEventConsumer;
import utils.DatabaseUtil;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Repository chỉ truy vấn read model do Reporting Service sở hữu trong ReportingDB.
 */
@Singleton
public class ReportRepository {
    
    private static final Logger.ALogger logger = Logger.of(ReportRepository.class);
    private final DatabaseUtil databaseUtil;
    private final ReportEventConsumer reportEventConsumer;
    
    @Inject
    public ReportRepository(DatabaseUtil databaseUtil, ReportEventConsumer reportEventConsumer) {
        this.databaseUtil = databaseUtil;
        this.reportEventConsumer = reportEventConsumer;
    }
    
    /**
     * Lấy báo cáo tổng quan toàn hệ thống
     */
    public DashboardReport getDashboardReport() {
        DashboardReport report = new DashboardReport();
        Connection conn = null;
        
        try {
            conn = databaseUtil.getConnection();
            Statement stmt = conn.createStatement();
            
            // Lấy tổng quan từ ProductReportSummary
            String productSql = "SELECT " +
                    "ISNULL(SUM(StockQuantity), 0) as TotalStock, " +
                    "ISNULL(SUM(SoldQuantity), 0) as TotalSold, " +
                    "ISNULL(SUM(TotalRevenue), 0) as TotalRevenue, " +
                    "ISNULL(SUM(TotalCost), 0) as TotalCost, " +
                    "COUNT(*) as TotalProducts " +
                    "FROM ProductReportSummary";
            
            ResultSet rs = stmt.executeQuery(productSql);
            if (rs.next()) {
                report.setTotalProducts(rs.getInt("TotalProducts"));
                report.setTotalRevenue(rs.getBigDecimal("TotalRevenue"));
                report.setTotalStockQuantity(rs.getInt("TotalStock"));
                report.setTotalItemsSold(rs.getInt("TotalSold"));
            }
            
            // Lấy thông tin đơn hàng từ OrderReportSummary
            String orderSql = "SELECT " +
                    "COUNT(*) as TotalOrders, " +
                    "SUM(CASE WHEN OrderStatus = 'COMPLETED' THEN 1 ELSE 0 END) as CompletedOrders, " +
                    "SUM(CASE WHEN OrderStatus = 'PENDING' THEN 1 ELSE 0 END) as PendingOrders " +
                    "FROM OrderReportSummary";
            
            rs = stmt.executeQuery(orderSql);
            if (rs.next()) {
                report.setTotalOrders((long) rs.getInt("TotalOrders"));
                report.setCompletedOrders((long) rs.getInt("CompletedOrders"));
                report.setPendingOrders((long) rs.getInt("PendingOrders"));
            }
            
            // Tính giá trị đơn hàng trung bình
            String avgSql = "SELECT AVG(Revenue) as AvgRevenue FROM OrderReportSummary WHERE OrderStatus != 'CANCELLED'";
            rs = stmt.executeQuery(avgSql);
            if (rs.next()) {
                BigDecimal avg = rs.getBigDecimal("AvgRevenue");
                report.setAverageOrderValue(avg != null ? avg : BigDecimal.ZERO);
            }
            
            logger.info("Dashboard report generated successfully");
            
        } catch (SQLException e) {
            logger.error("Error generating dashboard report", e);
            throw new IllegalStateException("Failed to generate dashboard report", e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return report;
    }
    
    /**
     * Lấy báo cáo đơn hàng từ OrderReportSummary
     */
    public List<OrderReport> getOrderReport() {
        List<OrderReport> reports = new ArrayList<>();
        Connection conn = null;
        
        try {
            conn = databaseUtil.getConnection();
            
            String sql = "SELECT OrderID, CustomerName, TotalItems, " +
                    "Revenue, Cost, Profit, OrderStatus, OrderedAt " +
                    "FROM OrderReportSummary " +
                    "ORDER BY OrderID DESC";
            
            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(sql);
            
            while (rs.next()) {
                OrderReport report = new OrderReport(
                    rs.getLong("OrderID"),
                    rs.getString("CustomerName"),
                    rs.getInt("TotalItems"),
                    rs.getBigDecimal("Revenue"),
                    rs.getBigDecimal("Cost"),
                    rs.getBigDecimal("Profit"),
                    rs.getString("OrderStatus"),
                    rs.getTimestamp("OrderedAt").toLocalDateTime().toString()
                );
                reports.add(report);
            }
            
            logger.info("Order report generated: {} records", reports.size());
            
        } catch (SQLException e) {
            logger.error("Error generating order report", e);
            throw new IllegalStateException("Failed to generate order report", e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return reports;
    }
    
    /**
     * Lấy báo cáo tồn kho từ ProductReportSummary
     */
    public List<ProductReport> getInventoryReport() {
        List<ProductReport> reports = new ArrayList<>();
        Connection conn = null;
        
        try {
            conn = databaseUtil.getConnection();
            
            String sql = "SELECT ProductID, ProductName, StockQuantity, SoldQuantity, " +
                    "TotalRevenue, TotalCost, TotalProfit " +
                    "FROM ProductReportSummary " +
                    "ORDER BY ProductID";
            
            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(sql);
            
            while (rs.next()) {
                ProductReport report = new ProductReport(
                    rs.getInt("ProductID"),
                    rs.getString("ProductName"),
                    rs.getInt("StockQuantity"),
                    rs.getInt("SoldQuantity"),
                    rs.getBigDecimal("TotalRevenue"),
                    rs.getBigDecimal("TotalCost")
                );
                reports.add(report);
            }
            
            logger.info("Inventory report generated: {} products", reports.size());
            
        } catch (SQLException e) {
            logger.error("Error generating inventory report", e);
            throw new IllegalStateException("Failed to generate inventory report", e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return reports;
    }
    
    /**
     * Lấy báo cáo sản phẩm (alias cho RevenueReport để frontend dùng)
     */
    public List<ProductReport> getProductReport() {
        return getRevenueReport();
    }
    
    /**
     * Lấy báo cáo doanh thu từ ProductReportSummary
     */
    public List<ProductReport> getRevenueReport() {
        List<ProductReport> reports = new ArrayList<>();
        Connection conn = null;
        
        try {
            conn = databaseUtil.getConnection();
            
            String sql = "SELECT ProductID, ProductName, SoldQuantity, " +
                    "TotalRevenue, TotalCost, TotalProfit, StockQuantity " +
                    "FROM ProductReportSummary " +
                    "ORDER BY TotalRevenue DESC";
            
            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(sql);
            
            while (rs.next()) {
                ProductReport report = new ProductReport(
                    rs.getInt("ProductID"),
                    rs.getString("ProductName"),
                    rs.getInt("StockQuantity"),
                    rs.getInt("SoldQuantity"),
                    rs.getBigDecimal("TotalRevenue"),
                    rs.getBigDecimal("TotalCost")
                );
                reports.add(report);
            }
            
            logger.info("Revenue report generated: {} products", reports.size());
            
        } catch (SQLException e) {
            logger.error("Error generating revenue report", e);
            throw new IllegalStateException("Failed to generate revenue report", e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return reports;
    }
    
    /**
     * Lấy báo cáo lợi nhuận từ ProductReportSummary
     */
    public List<ProductReport> getProfitReport() {
        List<ProductReport> reports = new ArrayList<>();
        Connection conn = null;
        
        try {
            conn = databaseUtil.getConnection();
            
            String sql = "SELECT ProductID, ProductName, SoldQuantity, " +
                    "TotalRevenue, TotalCost, TotalProfit, StockQuantity " +
                    "FROM ProductReportSummary " +
                    "ORDER BY TotalProfit DESC";
            
            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(sql);
            
            while (rs.next()) {
                ProductReport report = new ProductReport(
                    rs.getInt("ProductID"),
                    rs.getString("ProductName"),
                    rs.getInt("StockQuantity"),
                    rs.getInt("SoldQuantity"),
                    rs.getBigDecimal("TotalRevenue"),
                    rs.getBigDecimal("TotalCost")
                );
                reports.add(report);
            }
            
            logger.info("Profit report generated: {} products", reports.size());
            
        } catch (SQLException e) {
            logger.error("Error generating profit report", e);
            throw new IllegalStateException("Failed to generate profit report", e);
        } finally {
            databaseUtil.closeConnection(conn);
        }
        
        return reports;
    }

}
