package models;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * Mô hình dữ liệu cho báo cáo tổng quan toàn hệ thống.
 */
public class DashboardReport {
    
    @JsonProperty("totalProducts")
    private Integer totalProducts;
    
    @JsonProperty("totalOrders")
    private Long totalOrders;
    
    @JsonProperty("completedOrders")
    private Long completedOrders;
    
    @JsonProperty("pendingOrders")
    private Long pendingOrders;
    
    @JsonProperty("totalRevenue")
    private BigDecimal totalRevenue;
    
    @JsonProperty("totalItemsSold")
    private Integer totalItemsSold;
    
    @JsonProperty("totalStockQuantity")
    private Integer totalStockQuantity;
    
    @JsonProperty("averageOrderValue")
    private BigDecimal averageOrderValue;
    
    public DashboardReport() {
        this.totalProducts = 0;
        this.totalOrders = 0L;
        this.completedOrders = 0L;
        this.pendingOrders = 0L;
        this.totalRevenue = BigDecimal.ZERO;
        this.totalItemsSold = 0;
        this.totalStockQuantity = 0;
        this.averageOrderValue = BigDecimal.ZERO;
    }
    
    // Các phương thức getter và setter
    
    public Integer getTotalProducts() {
        return totalProducts;
    }
    
    public void setTotalProducts(Integer totalProducts) {
        this.totalProducts = totalProducts;
    }
    
    public Long getTotalOrders() {
        return totalOrders;
    }
    
    public void setTotalOrders(Long totalOrders) {
        this.totalOrders = totalOrders;
    }
    
    public Long getCompletedOrders() {
        return completedOrders;
    }
    
    public void setCompletedOrders(Long completedOrders) {
        this.completedOrders = completedOrders;
    }
    
    public Long getPendingOrders() {
        return pendingOrders;
    }
    
    public void setPendingOrders(Long pendingOrders) {
        this.pendingOrders = pendingOrders;
    }
    
    public BigDecimal getTotalRevenue() {
        return totalRevenue;
    }
    
    public void setTotalRevenue(BigDecimal totalRevenue) {
        this.totalRevenue = totalRevenue;
    }
    
    public Integer getTotalItemsSold() {
        return totalItemsSold;
    }
    
    public void setTotalItemsSold(Integer totalItemsSold) {
        this.totalItemsSold = totalItemsSold;
    }
    
    public Integer getTotalStockQuantity() {
        return totalStockQuantity;
    }
    
    public void setTotalStockQuantity(Integer totalStockQuantity) {
        this.totalStockQuantity = totalStockQuantity;
    }
    
    public BigDecimal getAverageOrderValue() {
        return averageOrderValue;
    }
    
    public void setAverageOrderValue(BigDecimal averageOrderValue) {
        this.averageOrderValue = averageOrderValue;
    }
}
