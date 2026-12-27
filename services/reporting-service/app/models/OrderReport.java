package models;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * Mô hình dữ liệu cho báo cáo đơn hàng.
 */
public class OrderReport {
    
    @JsonProperty("orderId")
    private Long orderId;
    
    @JsonProperty("customerName")
    private String customerName;
    
    @JsonProperty("totalItems")
    private Integer totalItems;
    
    @JsonProperty("revenue")
    private BigDecimal revenue;

    @JsonProperty("cost")
    private BigDecimal cost;

    @JsonProperty("profit")
    private BigDecimal profit;
    
    @JsonProperty("orderStatus")
    private String orderStatus;
    
    @JsonProperty("orderedAt")
    private String orderedAt;
    
    public OrderReport() {
    }
    
    public OrderReport(Long orderId, String customerName, Integer totalItems,
                      BigDecimal revenue, BigDecimal cost, BigDecimal profit,
                      String orderStatus, String orderedAt) {
        this.orderId = orderId;
        this.customerName = customerName;
        this.totalItems = totalItems;
        this.revenue = revenue;
        this.cost = cost;
        this.profit = profit;
        this.orderStatus = orderStatus;
        this.orderedAt = orderedAt;
    }
    
    // Các phương thức getter và setter
    
    public Long getOrderId() {
        return orderId;
    }
    
    public void setOrderId(Long orderId) {
        this.orderId = orderId;
    }
    
    public String getCustomerName() {
        return customerName;
    }
    
    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }
    
    public Integer getTotalItems() {
        return totalItems;
    }
    
    public void setTotalItems(Integer totalItems) {
        this.totalItems = totalItems;
    }
    
    public BigDecimal getRevenue() {
        return revenue;
    }
    
    public void setRevenue(BigDecimal revenue) {
        this.revenue = revenue;
    }

    public BigDecimal getCost() {
        return cost;
    }

    public void setCost(BigDecimal cost) {
        this.cost = cost;
    }

    public BigDecimal getProfit() {
        return profit;
    }

    public void setProfit(BigDecimal profit) {
        this.profit = profit;
    }
    
    public String getOrderStatus() {
        return orderStatus;
    }
    
    public void setOrderStatus(String orderStatus) {
        this.orderStatus = orderStatus;
    }
    
    public String getOrderedAt() {
        return orderedAt;
    }
    
    public void setOrderedAt(String orderedAt) {
        this.orderedAt = orderedAt;
    }
}
