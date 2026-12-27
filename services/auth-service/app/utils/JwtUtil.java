package utils;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.auth0.jwt.interfaces.JWTVerifier;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.typesafe.config.ConfigFactory;
import java.util.Date;

/**
 * Tiện ích sinh và xác thực JWT (JSON Web Token).
 * 
 * JWT được dùng để xác thực người dùng trong hệ thống SOA.
 * Token gồm 3 phần: Header, Payload và chữ ký.
 * 
 * Thuật toán: HMAC SHA-256 (HS256)
 * Thời gian hết hạn: 1 giờ (3600 giây)
 * 
 * @author Đội ngũ SOA
 * @version 2.0
 */
public class JwtUtil {
    
    /**
     * Khóa bí mật dùng để ký JWT token.
     * Được đọc từ application.conf: play.http.secret.key
     * 
     * LƯU Ý BẢO MẬT:
     * - Khóa bí mật phải giống nhau ở tất cả dịch vụ để xác thực token
     * - Trong môi trường production, nên lưu khóa bí mật trong biến môi trường
     * - Khóa bí mật phải đủ dài và phức tạp (ít nhất 32 ký tự)
     */
    private static final String SECRET_KEY = loadSecretKey();
    
    /**
     * Thời gian hết hạn của JWT token: 1 giờ = 3600000 mili giây.
     * 
     * Sau khi hết hạn, client phải đăng nhập lại để lấy token mới.
     * Trong hệ thống thực tế, nên triển khai refresh token để người dùng không phải
     * đăng nhập lại quá thường xuyên.
     */
    private static final long EXPIRATION_TIME = 3600000; // 1 giờ

    private static String loadSecretKey() {
        String secret = System.getenv("JWT_SECRET");
        if (secret == null || secret.trim().isEmpty()) {
            secret = ConfigFactory.load().getString("play.http.secret.key");
        }
        if (secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET must contain at least 32 characters");
        }
        return secret;
    }

    /**
     * Sinh JWT token mới cho người dùng.
     * 
     * Token bao gồm:
     * - Chủ thể: userName của người dùng
     * - Thời điểm phát hành: thời điểm hiện tại
     * - Thời điểm hết hạn: hiện tại + 1 giờ
     * - Chữ ký: tạo bằng HMAC SHA-256 với SECRET_KEY
     * 
     * @param username Tên đăng nhập (được lưu trong payload của token)
     * @return Chuỗi JWT token (3 phần ngăn cách bởi dấu chấm)
     * 
     * Ví dụ:
     * <pre>
     * String token = JwtUtil.generateToken("admin");
     * // → "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJhZG1pbiIsImlhdCI6MTY..."
     * </pre>
     */
    public static String generateToken(String username) {
        return JWT.create()
                .withSubject(username)                                      // Lưu userName vào payload
                .withIssuedAt(new Date())                                   // Thời điểm sinh token
                .withExpiresAt(new Date(System.currentTimeMillis() + EXPIRATION_TIME)) // Hết hạn sau 1 giờ
                .sign(Algorithm.HMAC256(SECRET_KEY));                       // Ký bằng HS256
    }

    /**
     * Xác thực JWT token và giải mã payload.
     * 
     * Hàm này thực hiện 3 bước:
     * 1. Kiểm tra chữ ký token có đúng với SECRET_KEY không
     * 2. Kiểm tra token có hết hạn chưa
     * 3. Giải mã payload để lấy thông tin user
     * 
     * @param token Chuỗi JWT token cần xác thực (đã bỏ "Bearer " ở đầu)
     * @return Đối tượng DecodedJWT chứa payload (userName, iat, exp) nếu token hợp lệ
     *         null nếu token không hợp lệ hoặc đã hết hạn
     * 
     * Ví dụ:
     * <pre>
     * DecodedJWT jwt = JwtUtil.verifyToken("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...");
     * if (jwt != null) {
     *     String userName = jwt.getSubject();  // Lấy userName từ payload
     *     Date expiredAt = jwt.getExpiresAt(); // Lấy thời điểm hết hạn
     * } else {
     *     // Token không hợp lệ hoặc đã hết hạn
     * }
     * </pre>
     */
    public static DecodedJWT verifyToken(String token) {
        try {
            Algorithm algorithm = Algorithm.HMAC256(SECRET_KEY);
            JWTVerifier verifier = JWT.require(algorithm).build();
            return verifier.verify(token); // Trả về DecodedJWT nếu hợp lệ
        } catch (JWTVerificationException exception) {
            // Token không hợp lệ: sai chữ ký, hết hạn, hoặc format sai
            return null;
        }
    }
}
