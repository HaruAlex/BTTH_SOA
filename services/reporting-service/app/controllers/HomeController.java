package controllers;

import play.libs.Json;
import play.mvc.Controller;
import play.mvc.Result;

/**
 * Bộ điều khiển trang chủ.
 * API chỉ trả JSON, không có giao diện HTML.
 */
public class HomeController extends Controller {

    public Result index() {
        var response = Json.newObject()
                .put("message", "Report Service API")
                .put("version", "1.0")
                .set("endpoints", Json.newObject()
                        .put("GET /api/reports/dashboard", "Lấy dashboard báo cáo")
                        .put("GET /api/reports/orders", "Lấy báo cáo đơn hàng")
                        .put("GET /api/reports/products", "Lấy báo cáo sản phẩm")
                        .put("GET /api/reports/revenue", "Lấy báo cáo doanh thu")
                        .put("GET /api/reports/profit", "Lấy báo cáo lợi nhuận")
                        .put("GET /api/reports/inventory", "Lấy báo cáo tồn kho")
                        .put("GET /api/reports/health", "Kiểm tra trạng thái service"));
        return ok(Json.stringify(response)).as("application/json");
    }
}
