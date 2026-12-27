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
                .put("message", "Product Service API")
                .put("version", "1.0")
                .set("endpoints", Json.newObject()
                        .put("GET /api/products", "Lấy danh sách sản phẩm")
                        .put("GET /api/products/:id", "Lấy sản phẩm theo ID")
                        .put("POST /api/products", "Tạo sản phẩm mới")
                        .put("PUT /api/products/:id", "Cập nhật sản phẩm")
                        .put("DELETE /api/products/:id", "Xóa sản phẩm")
                        .put("POST /api/products/:id/decrease-stock", "Giảm tồn kho")
                        .put("POST /api/products/:id/increase-stock", "Tăng tồn kho"));
        return ok(Json.stringify(response)).as("application/json");
    }
}
