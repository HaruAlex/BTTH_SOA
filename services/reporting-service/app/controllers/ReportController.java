package controllers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import models.DashboardReport;
import models.OrderReport;
import models.ProductReport;
import play.Logger;
import play.libs.Json;
import play.mvc.Controller;
import play.mvc.Http;
import play.mvc.Result;
import play.mvc.Results;
import repositories.ReportRepository;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.List;

/**
 * Bộ điều khiển xử lý các endpoint REST API để quản lý báo cáo.
 * Cung cấp các API để lấy báo cáo từ hệ thống.
 */
@Singleton
public class ReportController extends Controller {
    
    private static final Logger.ALogger logger = Logger.of(ReportController.class);
    
    private final ReportRepository reportRepository;
    private final ObjectMapper objectMapper;
    
    /**
     * Hàm khởi tạo nhận repository thông qua cơ chế tiêm phụ thuộc.
     * @param reportRepository Repository truy xuất dữ liệu báo cáo
     */
    @Inject
    public ReportController(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
    }
    
    /**
     * API lấy dashboard report - tổng quan toàn hệ thống
     * GET /api/reports/dashboard
     * @param request HTTP request
     * @return Đối tượng JSON chứa báo cáo tổng quan
     */
    public Result getDashboardReport(Http.Request request) {
        try {
            logger.info("API: Get dashboard report");
            DashboardReport report = reportRepository.getDashboardReport();
            
            JsonNode json = objectMapper.valueToTree(report);
            return Results.ok(json).as("application/json");
            
        } catch (Exception e) {
            logger.error("Error getting dashboard report", e);
            return internalServerError(createErrorResponse("Failed to retrieve dashboard report: " + e.getMessage()));
        }
    }
    
    /**
     * API lấy báo cáo đơn hàng
     * GET /api/reports/orders
     * @param request HTTP request
     * @return Mảng JSON chứa báo cáo đơn hàng
     */
    public Result getOrderReport(Http.Request request) {
        try {
            logger.info("API: Get order report");
            List<OrderReport> reports = reportRepository.getOrderReport();
            
            JsonNode json = objectMapper.valueToTree(reports);
            return Results.ok(json).as("application/json");
            
        } catch (Exception e) {
            logger.error("Error getting order report", e);
            return internalServerError(createErrorResponse("Failed to retrieve order report: " + e.getMessage()));
        }
    }
    
    /**
     * API lấy báo cáo sản phẩm
     * GET /api/reports/products
     * @param request HTTP request
     * @return Mảng JSON chứa báo cáo sản phẩm
     */
    public Result getProductReport(Http.Request request) {
        try {
            logger.info("API: Get product report");
            List<ProductReport> reports = reportRepository.getProductReport();
            
            JsonNode json = objectMapper.valueToTree(reports);
            return Results.ok(json).as("application/json");
            
        } catch (Exception e) {
            logger.error("Error getting product report", e);
            return internalServerError(createErrorResponse("Failed to retrieve product report: " + e.getMessage()));
        }
    }

    public Result getRevenueReport(Http.Request request) {
        try {
            logger.info("API: Get revenue report");
            JsonNode json = objectMapper.valueToTree(reportRepository.getRevenueReport());
            return Results.ok(json).as("application/json");
        } catch (Exception e) {
            logger.error("Error getting revenue report", e);
            return internalServerError(createErrorResponse("Failed to retrieve revenue report: " + e.getMessage()));
        }
    }

    public Result getProfitReport(Http.Request request) {
        try {
            logger.info("API: Get profit report");
            JsonNode json = objectMapper.valueToTree(reportRepository.getProfitReport());
            return Results.ok(json).as("application/json");
        } catch (Exception e) {
            logger.error("Error getting profit report", e);
            return internalServerError(createErrorResponse("Failed to retrieve profit report: " + e.getMessage()));
        }
    }

    public Result getInventoryReport(Http.Request request) {
        try {
            logger.info("API: Get inventory report");
            JsonNode json = objectMapper.valueToTree(reportRepository.getInventoryReport());
            return Results.ok(json).as("application/json");
        } catch (Exception e) {
            logger.error("Error getting inventory report", e);
            return internalServerError(createErrorResponse("Failed to retrieve inventory report: " + e.getMessage()));
        }
    }
    
    /**
     * API kiểm tra trạng thái hoạt động của dịch vụ
     * GET /api/reports/health
     * @param request HTTP request
     * @return Phản hồi JSON
     */
    public Result health(Http.Request request) {
        try {
            logger.info("API: Check report service health");
            
            ObjectNode response = Json.newObject();
            response.put("status", "UP");
            response.put("service", "Report Service");
            
            return Results.ok(response).as("application/json");
            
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
     * @return ObjectNode chứa thông tin lỗi
     */
    private ObjectNode createErrorResponse(String message) {
        ObjectNode error = Json.newObject();
        error.put("success", false);
        error.put("error", message);
        return error;
    }
}
