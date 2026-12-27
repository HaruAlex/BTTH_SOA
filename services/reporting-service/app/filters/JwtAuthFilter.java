package filters;

import play.mvc.EssentialFilter;
import play.mvc.EssentialAction;
import play.mvc.Result;
import play.mvc.Results;
import play.libs.streams.Accumulator;
import play.libs.Json;
import utils.JwtUtil;
import org.apache.pekko.stream.Materializer;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.HashMap;
import java.util.Map;

/**
 * Filter xác thực JWT cho Reporting Service.
 * Kiểm tra JWT token trong header Authorization.
 * Bỏ qua trang gốc, /health và /assets.
 */
@Singleton
public class JwtAuthFilter extends EssentialFilter {

    private final Materializer mat;

    @Inject
    public JwtAuthFilter(Materializer materializer) {
        this.mat = materializer;
    }

    @Override
    public EssentialAction apply(EssentialAction next) {
        return EssentialAction.of(requestHeader -> {
            String path = requestHeader.path();
            
            if ("OPTIONS".equals(requestHeader.method())
                    || "/".equals(path)
                    || "/health".equals(path)
                    || "/api/reports/health".equals(path)
                    || path.startsWith("/assets")) {
                return next.apply(requestHeader);
            }

            // Lấy header Authorization
            String authHeader = requestHeader.header("Authorization").orElse("");

            if (!authHeader.startsWith("Bearer ")) {
                return Accumulator.done(
                    Results.unauthorized(Json.toJson(createError("Missing or invalid Authorization header")))
                );
            }

            String token = authHeader.substring(7);
            var decoded = JwtUtil.verifyToken(token);

            if (decoded == null) {
                return Accumulator.done(
                    Results.unauthorized(Json.toJson(createError("Invalid or expired token")))
                );
            }

            // Token hợp lệ → tiếp tục xử lý yêu cầu
            return next.apply(requestHeader);
        });
    }

    private Map<String, String> createError(String message) {
        Map<String, String> error = new HashMap<>();
        error.put("error", message);
        return error;
    }
}
