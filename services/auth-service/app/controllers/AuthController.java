package controllers;

import com.fasterxml.jackson.databind.JsonNode;
import play.db.Database;
import play.libs.Json;
import play.mvc.*;
import utils.JwtUtil;
import utils.PasswordUtil;

import javax.inject.Inject;
import java.sql.*;
import java.util.HashMap;
import java.util.Map;

/**
 * Controller xử lý xác thực người dùng và quản lý JWT token.
 * 
 * Chức năng:
 * - POST /login: Đăng nhập bằng username/password và trả về JWT token
 * - POST /auth: Xác thực JWT token
 * 
 * Bảo mật:
 * - Mật khẩu được băm bằng BCrypt (cost factor 10)
 * - JWT token có thời gian hết hạn 1 giờ
 * - Token được lưu vào cơ sở dữ liệu để có thể thu hồi
 * 
 * @author Đội ngũ SOA
 * @version 2.0
 */
public class AuthController extends Controller {

    private final Database db;

    /**
     * Hàm khởi tạo nhận kết nối cơ sở dữ liệu thông qua cơ chế tiêm phụ thuộc.
     * 
     * @param db Đối tượng cơ sở dữ liệu được Play Framework tự động tiêm vào
     */
    @Inject
    public AuthController(Database db) {
        this.db = db;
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
     * API đăng nhập và sinh JWT token.
     * 
     * Đường dẫn: POST /login
     * Content-Type: application/json
     * 
     * Nội dung yêu cầu:
     * <pre>
     * {
     *   "userName": "admin",
     *   "password": "123456"  // Mật khẩu gốc sẽ được so sánh với mã băm BCrypt trong cơ sở dữ liệu
     * }
     * </pre>
     * 
     * Luồng xử lý:
     * 1. Kiểm tra nội dung yêu cầu có đúng định dạng JSON không
     * 2. Truy vấn cơ sở dữ liệu để tìm người dùng theo userName
     * 3. So sánh mật khẩu gốc với mã băm BCrypt trong cơ sở dữ liệu
     * 4. Nếu đúng: sinh JWT token, lưu vào cơ sở dữ liệu, cập nhật LastLogin và trả về token
     * 5. Nếu sai: trả về lỗi 401 Unauthorized
     * 
     * Phản hồi (thành công):
     * <pre>
     * {
     *   "success": true,
     *   "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
     *   "userName": "admin",
     *   "expiresIn": 3600
     * }
     * </pre>
     * 
     * Phản hồi (thất bại):
     * <pre>
     * {
     *   "success": false,
     *   "message": "Tài khoản hoặc mật khẩu không chính xác"
     * }
     * </pre>
     * 
     * @param request Yêu cầu HTTP chứa userName và password
     * @return Kết quả JSON chứa token (200 OK) hoặc thông báo lỗi (401/400)
     */
    public Result login(Http.Request request) {
        JsonNode json = request.body().asJson();
        
        // Kiểm tra request body
        if (json == null) {
            return badRequest(createErrorResponse("Dữ liệu gửi lên phải là định dạng JSON"));
        }

        String userName = json.has("userName") ? json.get("userName").asText() : "";
        String password = json.has("password") ? json.get("password").asText() : "";

        // Kiểm tra dữ liệu đầu vào
        if (userName.isEmpty() || password.isEmpty()) {
            return badRequest(createErrorResponse("Tài khoản và mật khẩu không được để trống"));
        }

        // Truy vấn cơ sở dữ liệu để tìm người dùng
        try {
            User user = db.withConnection(conn -> {
                String sql = "SELECT IdUser, UserName, Password FROM [User] WHERE UserName = ?";
                try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                    stmt.setString(1, userName);
                    try (ResultSet rs = stmt.executeQuery()) {
                        if (rs.next()) {
                            return new User(
                                rs.getInt("IdUser"),
                                rs.getString("UserName"),
                                rs.getString("Password")
                            );
                        }
                    }
                }
                return null;
            });

            // Kiểm tra user có tồn tại không
            if (user == null) {
                return unauthorized(createErrorResponse("Tài khoản hoặc mật khẩu không chính xác"));
            }

            // So sánh password với BCrypt hash
            boolean isPasswordValid = PasswordUtil.checkPassword(password, user.getPassword());
            
            if (!isPasswordValid) {
                return unauthorized(createErrorResponse("Tài khoản hoặc mật khẩu không chính xác"));
            }

            // Sinh JWT token
            String token = JwtUtil.generateToken(userName);

            // Lưu token vào cơ sở dữ liệu và cập nhật LastLogin
            db.withConnection(conn -> {
                String updateSql = "UPDATE [User] SET Token = ?, LastLogin = GETDATE(), UpdatedAt = GETDATE() WHERE IdUser = ?";
                try (PreparedStatement stmt = conn.prepareStatement(updateSql)) {
                    stmt.setString(1, token);
                    stmt.setInt(2, user.getIdUser());
                    stmt.executeUpdate();
                }
            });

            // Trả về phản hồi thành công
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("token", token);
            response.put("userName", userName);
            response.put("expiresIn", 3600); // 1 giờ

            return ok(Json.toJson(response))
                .withHeader("Access-Control-Allow-Origin", "*")
                .withHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS")
                .withHeader("Access-Control-Allow-Headers", "Content-Type, Authorization");

        } catch (Exception e) {
            // Ghi log lỗi (trong môi trường thực tế nên dùng thư viện ghi log)
            e.printStackTrace();
            return internalServerError(createErrorResponse("Lỗi hệ thống: " + e.getMessage()));
        }
    }

    /**
     * API xác thực JWT token.
     * 
     * Đường dẫn: POST /auth
     * Header: Authorization: Bearer <token>
     * 
     * Luồng xử lý:
     * 1. Lấy token từ header Authorization
     * 2. Giải mã và xác thực token bằng JwtUtil
     * 3. Kiểm tra token có tồn tại trong cơ sở dữ liệu và chưa bị thu hồi hay không
     * 4. Trả về thông tin người dùng nếu token hợp lệ
     * 
     * Phản hồi (thành công):
     * <pre>
     * {
     *   "success": true,
     *   "userName": "admin",
     *   "message": "Token hợp lệ"
     * }
     * </pre>
     * 
     * Phản hồi (thất bại):
     * <pre>
     * {
     *   "success": false,
     *   "message": "Token không hợp lệ hoặc đã hết hạn"
     * }
     * </pre>
     * 
     * @param request Yêu cầu HTTP chứa header Authorization
     * @return Kết quả JSON (200 OK hoặc 401 Unauthorized)
     */
    public Result verifyToken(Http.Request request) {
        // Lấy header Authorization
        String authHeader = request.header("Authorization").orElse("");
        
        if (!authHeader.startsWith("Bearer ")) {
            return unauthorized(createErrorResponse("Thiếu token hoặc định dạng header không hợp lệ"));
        }

        // Trích xuất token (bỏ 7 ký tự "Bearer ")
        String token = authHeader.substring(7);

        try {
            // Xác thực token bằng JwtUtil
            var decodedJWT = JwtUtil.verifyToken(token);
            
            if (decodedJWT == null) {
                return unauthorized(createErrorResponse("Token không hợp lệ hoặc đã hết hạn"));
            }

            // Lấy userName từ token
            String userName = decodedJWT.getSubject();

            // Kiểm tra token có tồn tại trong cơ sở dữ liệu và chưa bị thu hồi hay không
            Boolean isTokenValid = db.withConnection(conn -> {
                String sql = "SELECT COUNT(*) as cnt FROM [User] WHERE UserName = ? AND Token = ?";
                try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                    stmt.setString(1, userName);
                    stmt.setString(2, token);
                    try (ResultSet rs = stmt.executeQuery()) {
                        if (rs.next()) {
                            return rs.getInt("cnt") > 0;
                        }
                    }
                }
                return false;
            });

            if (!Boolean.TRUE.equals(isTokenValid)) {
                return unauthorized(createErrorResponse("Token đã bị thu hồi hoặc không hợp lệ"));
            }

            // Trả về phản hồi thành công
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("valid", true);
            response.put("userName", userName);
            response.put("message", "Token hợp lệ");

            return ok(Json.toJson(response));

        } catch (Exception e) {
            e.printStackTrace();
            return internalServerError(createErrorResponse("Lỗi hệ thống: " + e.getMessage()));
        }
    }

    /**
     * Tạo JSON response cho thông báo lỗi.
     * 
     * @param message Nội dung thông báo lỗi
     * @return JsonNode chứa {success: false, message: "..."}
     */
    private JsonNode createErrorResponse(String message) {
        Map<String, Object> error = new HashMap<>();
        error.put("success", false);
        error.put("message", message);
        return Json.toJson(error);
    }

    /**
     * Lớp lồng đại diện cho thực thể người dùng (tránh tạo tệp riêng trong bản demo đơn giản).
     */
    private static class User {
        private final int idUser;
        private final String userName;
        private final String password; // BCrypt hash

        public User(int idUser, String userName, String password) {
            this.idUser = idUser;
            this.userName = userName;
            this.password = password;
        }

        public int getIdUser() {
            return idUser;
        }

        public String getUserName() {
            return userName;
        }

        public String getPassword() {
            return password;
        }
    }
}
