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
                .put("message", "Order Service API")
                .put("version", "1.0")
                .set("endpoints", Json.newObject()
                        .put("GET /api/orders", "Lấy danh sách đơn hàng")
                        .put("GET /api/orders/:id", "Lấy đơn hàng theo ID")
                        .put("GET /api/orders/status/:status", "Lấy đơn hàng theo trạng thái")
                        .put("POST /api/orders", "Tạo đơn hàng mới")
                        .put("PUT /api/orders/:id", "Cập nhật đơn hàng")
                        .put("PATCH /api/orders/:id/status", "Cập nhật trạng thái đơn hàng")
                        .put("DELETE /api/orders/:id", "Xóa đơn hàng"));
        return ok(Json.stringify(response)).as("application/json");
    }
}
