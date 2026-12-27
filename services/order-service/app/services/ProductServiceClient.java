package services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.typesafe.config.Config;
import models.Product;
import play.Logger;
import utils.JwtUtil;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

/**
 * Client để gọi API của Product Service.
 * 
 * Lớp này đóng vai trò làm cầu nối giữa Order Service và Product Service.
 * 
 * @author Đội ngũ SOA
 * @version 2.0
 */
@Singleton
public class ProductServiceClient {
    
    private static final Logger.ALogger logger = Logger.of(ProductServiceClient.class);
    
    private final String productServiceUrl;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    
    /**
     * Constructor với dependency injection.
     * 
     * @param config Configuration từ application.conf
     */
    @Inject
    public ProductServiceClient(Config config) {
        this.productServiceUrl = config.getString("product.service.url");
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        
        // Cấu hình ObjectMapper bỏ qua các thuộc tính không xác định
        this.objectMapper.configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        
        logger.info("ProductServiceClient initialized with URL: {}", productServiceUrl);
    }
    
    /**
     * Lấy thông tin sản phẩm theo ID.
     * 
     * @param productId ID của sản phẩm
     * @return Optional chứa Product nếu tìm thấy
     */
    public Optional<Product> getProduct(Integer productId) {
        String url = productServiceUrl + "/api/products/" + productId;
        logger.info("Calling Product Service: {}", url);
        
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .GET()
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + JwtUtil.generateServiceToken())
                    .build();
            
            logger.info("Sending HTTP request to Product Service...");
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            logger.info("Product Service response status: {}", response.statusCode());
            logger.info("Product Service response body: {}", response.body());
            
            if (response.statusCode() == 200) {
                try {
                    Product product = objectMapper.readValue(response.body(), Product.class);
                    logger.info("Successfully parsed product: ID={}, Name={}, Stock={}", 
                        product.getProductId(), product.getProductName(), product.getStockQuantity());
                    return Optional.of(product);
                } catch (Exception parseEx) {
                    logger.error("Failed to parse product JSON: {}", parseEx.getMessage(), parseEx);
                    return Optional.empty();
                }
            } else {
                logger.warn("Product not found: {} (Status: {})", productId, response.statusCode());
                return Optional.empty();
            }
        } catch (IOException e) {
            logger.error("IOException getting product {}: {}", productId, e.getMessage(), e);
            return Optional.empty();
        } catch (InterruptedException e) {
            logger.error("InterruptedException getting product {}: {}", productId, e.getMessage(), e);
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception e) {
            logger.error("Unexpected error getting product {}: {}", productId, e.getMessage(), e);
            return Optional.empty();
        }
    }
    
    /**
     * Kiểm tra tồn kho đủ hay không.
     * 
     * @param productId ID của sản phẩm
     * @param quantity Số lượng cần kiểm tra
     * @return true nếu đủ hàng, false nếu không
     */
    public boolean checkStock(Integer productId, int quantity) {
        Optional<Product> product = getProduct(productId);
        if (product.isPresent()) {
            int availableStock = product.get().getStockQuantity();
            logger.info("Stock check - Product: {}, Available: {}, Required: {}", 
                      productId, availableStock, quantity);
            return availableStock >= quantity;
        }
        return false;
    }
    
    /**
     * Giảm số lượng tồn kho của sản phẩm.
     * 
     * @param productId ID của sản phẩm
     * @param quantity Số lượng cần giảm
     * @return true nếu thành công, false nếu thất bại
     */
    public boolean decreaseStock(Integer productId, int quantity) {
        String url = productServiceUrl + "/api/products/" + productId + "/decrease-stock";
        
        try {
            String requestBody = String.format("{\"quantity\":%d}", quantity);
            
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + JwtUtil.generateServiceToken())
                    .build();
            
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            
            if (response.statusCode() == 200) {
                logger.info("Decreased stock successfully - Product: {}, Quantity: {}", productId, quantity);
                return true;
            } else {
                logger.error("Failed to decrease stock. Status: {}, Body: {}", 
                           response.statusCode(), response.body());
                return false;
            }
        } catch (IOException | InterruptedException e) {
            logger.error("Error decreasing stock", e);
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return false;
        }
    }
    
    /**
     * Tăng số lượng tồn kho của sản phẩm (khi hủy đơn).
     * 
     * @param productId ID của sản phẩm
     * @param quantity Số lượng cần tăng
     * @return true nếu thành công, false nếu thất bại
     */
    public boolean increaseStock(Integer productId, int quantity) {
        String url = productServiceUrl + "/api/products/" + productId + "/increase-stock";
        
        try {
            String requestBody = String.format("{\"quantity\":%d}", quantity);
            
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + JwtUtil.generateServiceToken())
                    .build();
            
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            
            if (response.statusCode() == 200) {
                logger.info("Increased stock successfully - Product: {}, Quantity: {}", productId, quantity);
                return true;
            } else {
                logger.error("Failed to increase stock. Status: {}, Body: {}", 
                           response.statusCode(), response.body());
                return false;
            }
        } catch (IOException | InterruptedException e) {
            logger.error("Error increasing stock", e);
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return false;
        }
    }
    
    /**
     * Kiểm tra Product Service có hoạt động không.
     * 
     * @return true nếu service đang chạy, false nếu không
     */
    public boolean isServiceAvailable() {
        String url = productServiceUrl + "/health";
        
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .GET()
                    .timeout(Duration.ofSeconds(5))
                    .build();
            
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            boolean available = response.statusCode() == 200;
            logger.info("Product Service availability: {}", available ? "UP" : "DOWN");
            return available;
        } catch (IOException | InterruptedException e) {
            logger.error("Product Service is not available", e);
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return false;
        }
    }
    
    /**
     * Lấy URL của Product Service.
     * 
     * @return URL string
     */
    public String getServiceUrl() {
        return productServiceUrl;
    }
}
