package services;

import models.*;
import play.Logger;
import repositories.OrderRepository;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Tầng dịch vụ xử lý nghiệp vụ đơn hàng.
 * Tích hợp với ProductServiceClient để kiểm tra và cập nhật tồn kho.
 */
@Singleton
public class OrderService {
    
    private static final Logger.ALogger logger = Logger.of(OrderService.class);
    
    private final OrderRepository orderRepository;
    private final ProductServiceClient productServiceClient;
    
    /**
     * Hàm khởi tạo nhận các thành phần phụ thuộc.
     * @param orderRepository Repository thao tác với cơ sở dữ liệu
     * @param productServiceClient Thành phần gọi Product Service
     */
    @Inject
    public OrderService(OrderRepository orderRepository, ProductServiceClient productServiceClient) {
        this.orderRepository = orderRepository;
        this.productServiceClient = productServiceClient;
    }
    
    /**
     * Lấy tất cả đơn hàng
     * @return List các đơn hàng
     */
    public List<Order> getAllOrders() {
        logger.info("Getting all orders");
        return orderRepository.findAll();
    }

    public List<Order> searchOrders(String search, String status) {
        logger.info("Searching orders (search={}, status={})", search, status);
        return orderRepository.findOrders(search, status);
    }
    
    /**
     * Lấy đơn hàng theo ID
     * @param orderId ID của đơn hàng
     * @return Optional chứa Order nếu tìm thấy
     */
    public Optional<Order> getOrderById(Long orderId) {
        logger.info("Getting order by ID: {}", orderId);
        return orderRepository.findById(orderId);
    }
    
    /**
     * Lấy danh sách đơn hàng theo trạng thái
     * @param status Trạng thái cần tìm
     * @return List các đơn hàng
     */
    public List<Order> getOrdersByStatus(String status) {
        logger.info("Getting orders by status: {}", status);
        return orderRepository.findByStatus(status);
    }
    
    /**
     * Tạo đơn hàng mới
     * @param request Request chứa thông tin đơn hàng
     * @return Order đã được tạo
     * @throws IllegalArgumentException nếu dữ liệu không hợp lệ
     * @throws RuntimeException nếu không đủ tồn kho hoặc sản phẩm không tồn tại
     */
    public Order createOrder(CreateOrderRequest request) {
        logger.info("Creating new order for customer: {}", request.getCustomerName());
        
        // Kiểm tra dữ liệu yêu cầu
        if (!request.isValid()) {
            logger.error("Invalid create order request: {}", request);
            throw new IllegalArgumentException("Invalid order request. Customer name and items are required.");
        }
        
        // Kiểm tra các mặt hàng
        for (CreateOrderRequest.OrderItemRequest itemRequest : request.getItems()) {
            if (!itemRequest.isValid()) {
                logger.error("Invalid order item: {}", itemRequest);
                throw new IllegalArgumentException("Invalid order item. Product ID and quantity must be positive.");
            }
        }
        
        // Tạo đối tượng Order
        Order order = new Order();
        order.setCustomerName(request.getCustomerName());
        order.setCustomerPhone(request.getCustomerPhone());
        order.setCustomerEmail(request.getCustomerEmail());
        order.setCustomerAddress(request.getCustomerAddress());
        order.setStatus("PENDING");
        
        List<OrderItem> orderItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        
        // Xử lý từng mặt hàng
        for (CreateOrderRequest.OrderItemRequest itemRequest : request.getItems()) {
            Integer productId = itemRequest.getProductId();
            Integer quantity = itemRequest.getQuantity();
            
            // Lấy thông tin sản phẩm từ Product Service
            Optional<Product> productOpt = productServiceClient.getProduct(productId);
            
            if (!productOpt.isPresent()) {
                logger.error("Product not found: {}", productId);
                throw new RuntimeException("Product not found: " + productId);
            }
            
            Product product = productOpt.get();

            if (product.getCost() == null) {
                throw new IllegalStateException("Product cost is unavailable: " + productId);
            }
            
            // Kiểm tra sản phẩm có đang hoạt động hay không
            if (product.getIsActive() != null && !product.getIsActive()) {
                logger.error("Product is not active: {}", productId);
                throw new RuntimeException("Product is not active: " + product.getProductName());
            }
            
            // Kiểm tra số lượng tồn kho
            if (!product.hasEnoughStock(quantity)) {
                logger.error("Not enough stock for product {}. Available: {}, Requested: {}", 
                           productId, product.getStockQuantity(), quantity);
                throw new RuntimeException("Not enough stock for product: " + product.getProductName() + 
                                         ". Available: " + product.getStockQuantity() + 
                                         ", Requested: " + quantity);
            }
            
            // Tạo OrderItem
            OrderItem orderItem = new OrderItem();
            orderItem.setProductId(productId);
            orderItem.setProductName(product.getProductName());
            orderItem.setQuantity(quantity);
            orderItem.setUnitPrice(product.getPrice());
            orderItem.setUnitCost(product.getCost());
            orderItem.calculateSubtotal();
            
            orderItems.add(orderItem);
            totalAmount = totalAmount.add(orderItem.getSubtotal());
            
            logger.debug("Added item to order: {} x {} = {}", 
                       product.getProductName(), quantity, orderItem.getSubtotal());
        }
        
        order.setItems(orderItems);
        order.setTotalAmount(totalAmount);
        
        // Lưu đơn hàng vào cơ sở dữ liệu
        Order createdOrder = orderRepository.create(order);
        
        // Giảm tồn kho cho từng sản phẩm
        for (OrderItem item : createdOrder.getItems()) {
            boolean decreased = productServiceClient.decreaseStock(item.getProductId(), item.getQuantity());
            if (!decreased) {
                logger.error("Failed to decrease stock for product: {}", item.getProductId());
                // Trong môi trường thực tế, cần triển khai cơ chế bù trừ hoặc hoàn tác
            }
        }
        
        logger.info("Order created successfully with ID: {}", createdOrder.getOrderId());
        return createdOrder;
    }
    
    /**
     * Cập nhật thông tin đơn hàng
     * @param orderId ID của đơn hàng cần cập nhật
     * @param request Request chứa thông tin cập nhật
     * @return Optional chứa Order đã cập nhật
     * @throws IllegalArgumentException nếu request không hợp lệ
     */
    public Optional<Order> updateOrder(Long orderId, UpdateOrderRequest request) {
        logger.info("Updating order: {}", orderId);
        
        // Kiểm tra dữ liệu yêu cầu
        if (!request.hasUpdates()) {
            logger.error("No updates provided in request");
            throw new IllegalArgumentException("No updates provided");
        }
        
        if (request.getStatus() != null && !request.isStatusValid()) {
            logger.error("Invalid status: {}", request.getStatus());
            throw new IllegalArgumentException("Invalid status. Must be one of: PENDING, CONFIRMED, SHIPPED, COMPLETED, CANCELLED");
        }
        
        // Lấy đơn hàng hiện có
        Optional<Order> existingOrderOpt = orderRepository.findById(orderId);
        
        if (!existingOrderOpt.isPresent()) {
            logger.warn("Order not found: {}", orderId);
            return Optional.empty();
        }
        
        Order existingOrder = existingOrderOpt.get();
        
        // Cập nhật các trường dữ liệu
        if (request.getCustomerName() != null && !request.getCustomerName().trim().isEmpty()) {
            existingOrder.setCustomerName(request.getCustomerName());
        }
        
        if (request.getCustomerPhone() != null && !request.getCustomerPhone().trim().isEmpty()) {
            existingOrder.setCustomerPhone(request.getCustomerPhone());
        }
        
        if (request.getCustomerEmail() != null && !request.getCustomerEmail().trim().isEmpty()) {
            existingOrder.setCustomerEmail(request.getCustomerEmail());
        }
        
        if (request.getCustomerAddress() != null && !request.getCustomerAddress().trim().isEmpty()) {
            existingOrder.setCustomerAddress(request.getCustomerAddress());
        }
        
        if (request.getStatus() != null && !request.getStatus().trim().isEmpty()) {
            String oldStatus = existingOrder.getStatus();
            String newStatus = request.getStatus();
            
            // Nếu trạng thái chuyển thành CANCELLED, khôi phục tồn kho
            if (!oldStatus.equals("CANCELLED") && newStatus.equals("CANCELLED")) {
                logger.info("Order {} is being cancelled. Restoring stock...", orderId);
                restoreStock(existingOrder);
            }
            
            existingOrder.setStatus(newStatus);
        }
        
        // Cập nhật cơ sở dữ liệu
        boolean updated = orderRepository.update(orderId, existingOrder);
        
        if (updated) {
            logger.info("Order updated successfully: {}", orderId);
            return orderRepository.findById(orderId);
        } else {
            logger.error("Failed to update order: {}", orderId);
            return Optional.empty();
        }
    }
    
    /**
     * Cập nhật trạng thái đơn hàng
     * @param orderId ID của đơn hàng
     * @param status Trạng thái mới
     * @return true nếu cập nhật thành công
     */
    public boolean updateOrderStatus(Long orderId, String status) {
        logger.info("Updating order status: {} -> {}", orderId, status);
        
        // Kiểm tra trạng thái
        if (!isValidStatus(status)) {
            logger.error("Invalid status: {}", status);
            throw new IllegalArgumentException("Invalid status");
        }
        
        // Lấy đơn hàng hiện có để kiểm tra trạng thái hiện tại
        Optional<Order> existingOrderOpt = orderRepository.findById(orderId);
        
        if (!existingOrderOpt.isPresent()) {
            logger.warn("Order not found: {}", orderId);
            return false;
        }
        
        Order existingOrder = existingOrderOpt.get();
        String oldStatus = existingOrder.getStatus();
        
        // Nếu trạng thái chuyển thành CANCELLED, khôi phục tồn kho
        if (!oldStatus.equals("CANCELLED") && status.equals("CANCELLED")) {
            logger.info("Order {} is being cancelled. Restoring stock...", orderId);
            restoreStock(existingOrder);
        }
        
        return orderRepository.updateStatus(orderId, status);
    }
    
    /**
     * Xóa đơn hàng
     * @param orderId ID của đơn hàng cần xóa
     * @return true nếu xóa thành công
     */
    public boolean deleteOrder(Long orderId) {
        logger.info("Deleting order: {}", orderId);
        
        // Lấy đơn hàng để khôi phục tồn kho nếu cần
        Optional<Order> orderOpt = orderRepository.findById(orderId);
        
        if (orderOpt.isPresent()) {
            Order order = orderOpt.get();
            
            // Khôi phục tồn kho nếu đơn hàng chưa bị hủy
            if (!order.getStatus().equals("CANCELLED")) {
                logger.info("Restoring stock before deleting order: {}", orderId);
                restoreStock(order);
            }
        }
        
        boolean deleted = orderRepository.delete(orderId);
        
        if (deleted) {
            logger.info("Order deleted successfully: {}", orderId);
        } else {
            logger.error("Failed to delete order: {}", orderId);
        }
        
        return deleted;
    }
    
    /**
     * Khôi phục tồn kho khi hủy hoặc xóa đơn hàng
     * @param order Đơn hàng cần khôi phục tồn kho
     */
    private void restoreStock(Order order) {
        for (OrderItem item : order.getItems()) {
            boolean increased = productServiceClient.increaseStock(item.getProductId(), item.getQuantity());
            if (increased) {
                logger.info("Restored stock for product {}: {} units", 
                          item.getProductId(), item.getQuantity());
            } else {
                logger.error("Failed to restore stock for product: {}", item.getProductId());
            }
        }
    }
    
    /**
     * Kiểm tra trạng thái có hợp lệ không
     * @param status Trạng thái cần kiểm tra
     * @return true nếu hợp lệ
     */
    private boolean isValidStatus(String status) {
        return status != null && (
            status.equals("PENDING") ||
            status.equals("CONFIRMED") ||
            status.equals("SHIPPED") ||
            status.equals("COMPLETED") ||
            status.equals("CANCELLED")
        );
    }
    
    /**
     * Kiểm tra kết nối với Product Service
     * @return true nếu service hoạt động
     */
    public boolean checkProductServiceHealth() {
        return productServiceClient.isServiceAvailable();
    }
}
