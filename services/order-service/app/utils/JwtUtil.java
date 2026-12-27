package utils;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.auth0.jwt.interfaces.JWTVerifier;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.typesafe.config.ConfigFactory;
import java.util.Date;

/**
 * Tiện ích xác thực JWT (JSON Web Token) cho Order Service.
 * 
 * Xác thực user token và tạo token ngắn hạn cho lời gọi nội bộ tới Product Service.
 * 
 * Thuật toán: HMAC SHA-256 (HS256)
 * Khóa bí mật phải giống với Auth Service.
 * 
 * @author Đội ngũ SOA
 * @version 2.0
 */
public class JwtUtil {
    
    /**
     * Khóa bí mật dùng để xác thực JWT token.
     * Được đọc từ application.conf: play.http.secret.key
     * 
     * LƯU Ý BẢO MẬT:
     * - Khóa bí mật PHẢI GIỐNG với Auth Service để xác thực được token
     * - Trong môi trường production, nên lưu khóa bí mật trong biến môi trường
     */
    private static final String SECRET_KEY = loadSecretKey();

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

    public static String generateServiceToken() {
        long now = System.currentTimeMillis();
        return JWT.create()
                .withIssuer("order-service")
                .withSubject("order-service")
                .withClaim("token_type", "service")
                .withIssuedAt(new Date(now))
                .withExpiresAt(new Date(now + 300_000))
                .sign(Algorithm.HMAC256(SECRET_KEY));
    }

    /**
     * Xác thực JWT token và giải mã payload.
     * 
     * Hàm này thực hiện:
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
     * } else {
     *     // Token không hợp lệ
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
