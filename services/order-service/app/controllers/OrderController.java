package controllers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import models.CreateOrderRequest;
import models.Order;
import models.UpdateOrderRequest;
import play.Logger;
import play.libs.Json;
import play.mvc.Controller;
import play.mvc.Http;
import play.mvc.Result;
import services.OrderService;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.List;
import java.util.Optional;

/**
 * Bộ điều khiển xử lý các endpoint REST API để quản lý đơn hàng.
 * Cung cấp các API CRUD cho đơn hàng.
 */
@Singleton
public class OrderController extends Controller {
    
    private static final Logger.ALogger logger = Logger.of(OrderController.class);
    
    private final OrderService orderService;
    private final ObjectMapper objectMapper;
    
    /**
     * Hàm khởi tạo nhận dịch vụ nghiệp vụ thông qua cơ chế tiêm phụ thuộc.
     * @param orderService Dịch vụ xử lý nghiệp vụ đơn hàng
     */
    @Inject
    public OrderController(OrderService orderService) {
        this.orderService = orderService;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
    }
    
    /**
     * Xử lý các yêu cầu preflight OPTIONS của CORS.
     */
    public Result options() {
        return ok()
            .withHeader("Access-Control-Allow-Origin", "*")
            .withHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS")
            .withHeader("Access-Control-Allow-Headers", "Content-Type, Authorization")
            .withHeader("Access-Control-Max-Age", "3600");
    }
    
    /**
     * API lấy danh sách tất cả đơn hàng
     * GET /api/orders
     * @param request HTTP request
     * @return JSON array các đơn hàng
     */
    public Result getAllOrders(Http.Request request) {
        try {
            String search = request.queryString("search")
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .orElse(null);
            String status = request.queryString("status")
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .orElse(null);
            logger.info("API: Get orders (search={}, status={})", search, status);
            List<Order> orders = orderService.searchOrders(search, status);
            
            JsonNode json = objectMapper.valueToTree(orders);
            return ok(json)
                .as("application/json")
                .withHeader("Access-Control-Allow-Origin", "*");
            
        } catch (Exception e) {
            logger.error("Error getting all orders", e);
            return internalServerError(createErrorResponse("Failed to retrieve orders: " + e.getMessage()))
                .withHeader("Access-Control-Allow-Origin", "*");
        }
    }
    
    /**
     * API lấy đơn hàng theo ID
     * GET /api/orders/:id
     * @param request HTTP request
     * @param id ID của đơn hàng
     * @return JSON object đơn hàng
     */
    public Result getOrderById(Http.Request request, Long id) {
        try {
            logger.info("API: Get order by ID: {}", id);
            Optional<Order> orderOpt = orderService.getOrderById(id);
            
            if (orderOpt.isPresent()) {
                JsonNode json = objectMapper.valueToTree(orderOpt.get());
                return ok(json).as("application/json");
            } else {
                return notFound(createErrorResponse("Order not found with ID: " + id));
            }
            
        } catch (Exception e) {
            logger.error("Error getting order by ID: {}", id, e);
            return internalServerError(createErrorResponse("Failed to retrieve order: " + e.getMessage()));
        }
    }
    
    /**
     * API lấy danh sách đơn hàng theo trạng thái
     * GET /api/orders/status/:status
     * @param request HTTP request
     * @param status Trạng thái đơn hàng
     * @return JSON array các đơn hàng
     */
    public Result getOrdersByStatus(Http.Request request, String status) {
        try {
            logger.info("API: Get orders by status: {}", status);
            List<Order> orders = orderService.getOrdersByStatus(status);
            
            JsonNode json = objectMapper.valueToTree(orders);
            return ok(json).as("application/json");
            
        } catch (Exception e) {
            logger.error("Error getting orders by status: {}", status, e);
            return internalServerError(createErrorResponse("Failed to retrieve orders: " + e.getMessage()));
        }
    }
    
    /**
     * API tạo đơn hàng mới
     * POST /api/orders
     * @param request HTTP request với body chứa CreateOrderRequest
     * @return JSON object đơn hàng đã tạo
     */
    public Result createOrder(Http.Request request) {
        try {
            logger.info("API: Create new order");
            
            JsonNode json = request.body().asJson();
            logger.info("Request body: {}", json);
            
            if (json == null) {
                logger.error("Request body is null");
                return badRequest(createErrorResponse("Missing request body"))
                    .withHeader("Access-Control-Allow-Origin", "*");
            }
            
            CreateOrderRequest createRequest = objectMapper.treeToValue(json, CreateOrderRequest.class);
            logger.info("Parsed request: {}", createRequest);
            
            if (!createRequest.isValid()) {
                logger.warn("Invalid request: {}", createRequest);
                return badRequest(createErrorResponse("Invalid request. Customer name and items are required."))
                    .withHeader("Access-Control-Allow-Origin", "*");
            }
            
            Order createdOrder = orderService.createOrder(createRequest);
            JsonNode responseJson = objectMapper.valueToTree(createdOrder);
            
            return created(responseJson)
                .as("application/json")
                .withHeader("Access-Control-Allow-Origin", "*");
            
        } catch (IllegalArgumentException e) {
            logger.warn("Invalid request for creating order", e);
            return badRequest(createErrorResponse(e.getMessage()))
                .withHeader("Access-Control-Allow-Origin", "*");
        } catch (RuntimeException e) {
            logger.error("Business logic error creating order", e);
            return badRequest(createErrorResponse(e.getMessage()))
                .withHeader("Access-Control-Allow-Origin", "*");
        } catch (Exception e) {
            logger.error("Error creating order", e);
            return internalServerError(createErrorResponse("Failed to create order: " + e.getMessage()))
                .withHeader("Access-Control-Allow-Origin", "*");
        }
    }
    
    /**
     * API cập nhật đơn hàng
     * PUT /api/orders/:id
     * @param request HTTP request với body chứa UpdateOrderRequest
     * @param id ID của đơn hàng
     * @return JSON object đơn hàng đã cập nhật
     */
    public Result updateOrder(Http.Request request, Long id) {
        try {
            logger.info("API: Update order: {}", id);
            
            JsonNode json = request.body().asJson();
            if (json == null) {
                return badRequest(createErrorResponse("Missing request body"));
            }
            
            UpdateOrderRequest updateRequest = objectMapper.treeToValue(json, UpdateOrderRequest.class);
            
            if (!updateRequest.hasUpdates()) {
                return badRequest(createErrorResponse("No updates provided"));
            }
            
            if (updateRequest.getStatus() != null && !updateRequest.isStatusValid()) {
                return badRequest(createErrorResponse("Invalid status"));
            }
            
            Optional<Order> updatedOrderOpt = orderService.updateOrder(id, updateRequest);
            
            if (updatedOrderOpt.isPresent()) {
                JsonNode responseJson = objectMapper.valueToTree(updatedOrderOpt.get());
                return ok(responseJson).as("application/json");
            } else {
                return notFound(createErrorResponse("Order not found with ID: " + id));
            }
            
        } catch (IllegalArgumentException e) {
            logger.warn("Invalid request for updating order", e);
            return badRequest(createErrorResponse(e.getMessage()));
        } catch (Exception e) {
            logger.error("Error updating order: {}", id, e);
            return internalServerError(createErrorResponse("Failed to update order: " + e.getMessage()));
        }
    }
    
    /**
     * API cập nhật trạng thái đơn hàng
     * PATCH /api/orders/:id/status
     * @param request HTTP request với body chứa status
     * @param id ID của đơn hàng
     * @return Phản hồi JSON
     */
    public Result updateOrderStatus(Http.Request request, Long id) {
        try {
            logger.info("API: Update order status: {}", id);
            
            JsonNode json = request.body().asJson();
            if (json == null || !json.has("status")) {
                return badRequest(createErrorResponse("Missing status in request body"));
            }
            
            String status = json.get("status").asText();
            
            boolean updated = orderService.updateOrderStatus(id, status);
            
            if (updated) {
                ObjectNode response = Json.newObject();
                response.put("success", true);
                response.put("message", "Order status updated successfully");
                return ok(response).as("application/json");
            } else {
                return notFound(createErrorResponse("Order not found with ID: " + id));
            }
            
        } catch (IllegalArgumentException e) {
            logger.warn("Invalid status for updating order", e);
            return badRequest(createErrorResponse(e.getMessage()));
        } catch (Exception e) {
            logger.error("Error updating order status: {}", id, e);
            return internalServerError(createErrorResponse("Failed to update order status: " + e.getMessage()));
        }
    }
    
    /**
     * API xóa đơn hàng
     * DELETE /api/orders/:id
     * @param request HTTP request
     * @param id ID của đơn hàng
     * @return JSON response
     */
    public Result deleteOrder(Http.Request request, Long id) {
        try {
            logger.info("API: Delete order: {}", id);
            
            boolean deleted = orderService.deleteOrder(id);
            
            if (deleted) {
                ObjectNode response = Json.newObject();
                response.put("success", true);
                response.put("message", "Order deleted successfully");
                return ok(response).as("application/json");
            } else {
                return notFound(createErrorResponse("Order not found with ID: " + id));
            }
            
        } catch (Exception e) {
            logger.error("Error deleting order: {}", id, e);
            return internalServerError(createErrorResponse("Failed to delete order: " + e.getMessage()));
        }
    }
    
    /**
     * API kiểm tra trạng thái hoạt động của dịch vụ
     * GET /api/orders/health
     * @param request HTTP request
     * @return Phản hồi JSON
     */
    public Result health(Http.Request request) {
        try {
            boolean productServiceHealthy = orderService.checkProductServiceHealth();
            
            ObjectNode response = Json.newObject();
            response.put("status", "UP");
            response.put("service", "Order Service");
            response.put("productServiceConnected", productServiceHealthy);
            
            return ok(response).as("application/json");
            
        } catch (Exception e) {
            logger.error("Error checking health", e);
            ObjectNode response = Json.newObject();
            response.put("status", "DOWN");
            response.put("error", e.getMessage());
            return internalServerError(response).as("application/json");
        }
    }
    
    /**
     * Tạo phản hồi JSON cho lỗi.
     * @param message Nội dung lỗi
     * @return JsonNode chứa thông tin lỗi
     */
    private JsonNode createErrorResponse(String message) {
        ObjectNode error = Json.newObject();
        error.put("success", false);
        error.put("error", message);
        return error;
    }
}
