package models;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * Mô hình dữ liệu cho báo cáo sản phẩm.
 */
public class ProductReport {
    
    @JsonProperty("productId")
    private Integer productId;
    
    @JsonProperty("productName")
    private String productName;
    
    @JsonProperty("stockQuantity")
    private Integer stockQuantity;
    
    @JsonProperty("unitsSold")
    private Integer unitsSold;
    
    @JsonProperty("totalRevenue")
    private BigDecimal totalRevenue;
    
    @JsonProperty("totalCost")
    private BigDecimal totalCost;
    
    @JsonProperty("profit")
    private BigDecimal profit;
    
    public ProductReport() {
    }
    
    public ProductReport(Integer productId, String productName, Integer stockQuantity,
                        Integer unitsSold, BigDecimal totalRevenue, BigDecimal totalCost) {
        this.productId = productId;
        this.productName = productName;
        this.stockQuantity = stockQuantity;
        this.unitsSold = unitsSold;
        this.totalRevenue = totalRevenue;
        this.totalCost = totalCost;
        // Tính lợi nhuận
        this.profit = (totalRevenue != null && totalCost != null)
            ? totalRevenue.subtract(totalCost)
            : null;
    }
    
    // Các phương thức getter và setter
    
    public Integer getProductId() {
        return productId;
    }
    
    public void setProductId(Integer productId) {
        this.productId = productId;
    }
    
    public String getProductName() {
        return productName;
    }
    
    public void setProductName(String productName) {
        this.productName = productName;
    }
    
    public Integer getStockQuantity() {
        return stockQuantity;
    }
    
    public void setStockQuantity(Integer stockQuantity) {
        this.stockQuantity = stockQuantity;
    }
    
    public Integer getUnitsSold() {
        return unitsSold;
    }
    
    public void setUnitsSold(Integer unitsSold) {
        this.unitsSold = unitsSold;
    }
    
    public BigDecimal getTotalRevenue() {
        return totalRevenue;
    }
    
    public void setTotalRevenue(BigDecimal totalRevenue) {
        this.totalRevenue = totalRevenue;
    }
    
    public BigDecimal getTotalCost() {
        return totalCost;
    }
    
    public void setTotalCost(BigDecimal totalCost) {
        this.totalCost = totalCost;
    }
    
    public BigDecimal getProfit() {
        return profit;
    }
    
    public void setProfit(BigDecimal profit) {
        this.profit = profit;
    }
}
