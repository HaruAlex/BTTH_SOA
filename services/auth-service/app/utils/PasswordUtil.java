package utils;

import org.mindrot.jbcrypt.BCrypt;

/**
 * Tiện ích mã hóa và xác thực mật khẩu sử dụng BCrypt.
 * 
 * BCrypt là thuật toán băm mật khẩu an toàn, chống lại tấn công dò mật khẩu
 * nhờ hệ số độ khó tính toán và salt được tạo tự động.
 * 
 * @author Đội ngũ SOA
 * @version 2.0
 */
public class PasswordUtil {
    
    /**
     * Hệ số độ khó của BCrypt (số vòng lặp = 2^10 = 1024).
     * Giá trị từ 10 đến 12 được khuyến nghị cho môi trường production.
     * Hệ số càng cao thì càng an toàn nhưng thời gian xử lý càng lâu.
     */
    private static final int BCRYPT_COST_FACTOR = 10;
    
    /**
     * Băm mật khẩu dạng bản rõ thành mã băm BCrypt.
     * 
     * BCrypt tự động sinh salt ngẫu nhiên và đưa vào chuỗi mã băm,
     * do đó cùng một mật khẩu sẽ tạo ra mã băm khác nhau mỗi lần gọi hàm này.
     * 
     * @param plainPassword Mật khẩu dạng bản rõ từ người dùng
     * @return Chuỗi mã băm BCrypt (60 ký tự), gồm: $2a$10$[salt][hash]
     * 
     * @throws IllegalArgumentException nếu plainPassword null hoặc rỗng
     * 
     * Ví dụ:
     * <pre>
     * String hashed = PasswordUtil.hashPassword("123456");
     * // → "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy"
     * </pre>
     */
    public static String hashPassword(String plainPassword) {
        if (plainPassword == null || plainPassword.isEmpty()) {
            throw new IllegalArgumentException("Mật khẩu không được để trống");
        }
        
        // BCrypt.gensalt() tạo salt ngẫu nhiên với cost factor 10
        // BCrypt.hashpw() kết hợp salt + password để tạo hash cuối cùng
        return BCrypt.hashpw(plainPassword, BCrypt.gensalt(BCRYPT_COST_FACTOR));
    }
    
    /**
     * Kiểm tra mật khẩu dạng bản rõ có khớp với mã băm BCrypt đã lưu hay không.
     * 
     * Hàm này tách salt từ hashedPassword, băm plainPassword với salt đó,
     * rồi so sánh hai chuỗi mã băm. Nếu trùng khớp thì mật khẩu chính xác.
     * 
     * @param plainPassword Mật khẩu dạng bản rõ người dùng nhập vào (ví dụ: "123456")
     * @param hashedPassword Chuỗi mã băm BCrypt lưu trong cơ sở dữ liệu (60 ký tự)
     * @return true nếu mật khẩu đúng, false nếu sai
     * 
     * @throws IllegalArgumentException nếu plainPassword hoặc hashedPassword null/rỗng
     * 
     * Ví dụ:
     * <pre>
     * String dbHash = "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";
     * boolean isValid = PasswordUtil.checkPassword("123456", dbHash);
     * // → true
     * 
     * boolean isWrong = PasswordUtil.checkPassword("wrong", dbHash);
     * // → false
     * </pre>
     */
    public static boolean checkPassword(String plainPassword, String hashedPassword) {
        if (plainPassword == null || plainPassword.isEmpty()) {
            throw new IllegalArgumentException("Mật khẩu không được để trống");
        }
        
        if (hashedPassword == null || hashedPassword.isEmpty()) {
            throw new IllegalArgumentException("Hash mật khẩu không hợp lệ");
        }
        
        try {
            // BCrypt.checkpw() tự động tách salt từ hashedPassword và so sánh
            return BCrypt.checkpw(plainPassword, hashedPassword);
        } catch (Exception e) {
            // Nếu hashedPassword không đúng định dạng BCrypt
            return false;
        }
    }
    
    /**
     * Kiểm tra chuỗi có phải là mã băm BCrypt hợp lệ hay không.
     * 
     * BCrypt hash có định dạng: $2a$10$[22 ký tự salt][31 ký tự hash]
     * Tổng chiều dài: 60 ký tự
     * 
     * @param hash Chuỗi cần kiểm tra
     * @return true nếu là mã băm BCrypt hợp lệ, false nếu không
     * 
     * Ví dụ:
     * <pre>
     * boolean isValid = PasswordUtil.isBCryptHash("$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy");
     * // → true
     * 
     * boolean isInvalid = PasswordUtil.isBCryptHash("e10adc3949ba59abbe56e057f20f883e");
     * // → false (đây là MD5, không phải BCrypt)
     * </pre>
     */
    public static boolean isBCryptHash(String hash) {
        if (hash == null || hash.isEmpty()) {
            return false;
        }
        
        // BCrypt hash bắt đầu bằng $2a$ hoặc $2b$ hoặc $2y$ và có độ dài 60
        return hash.matches("^\\$2[aby]\\$\\d{2}\\$.{53}$");
    }
    
    /**
     * Chuyển đổi mật khẩu MD5 cũ sang BCrypt (dùng để di chuyển dữ liệu).
     * 
     * LƯU Ý: Hàm này CHỈ dùng trong quá trình chuyển đổi hệ thống cũ.
     * Nó KHÔNG tăng bảo mật vì vẫn dựa trên MD5 (đã bị bẻ khóa).
     * Cách đúng là yêu cầu người dùng đổi mật khẩu và băm lại từ bản rõ.
     * 
     * @param md5Hash Chuỗi MD5 32 ký tự hệ thập lục phân từ cơ sở dữ liệu cũ
     * @return Chuỗi mã băm BCrypt của chuỗi MD5 đó
     * @deprecated Chỉ dùng tạm thời; nên yêu cầu người dùng đổi mật khẩu rồi băm bản rõ bằng BCrypt
     */
    @Deprecated
    public static String migrateMD5ToBCrypt(String md5Hash) {
        if (md5Hash == null || !md5Hash.matches("^[a-f0-9]{32}$")) {
            throw new IllegalArgumentException("MD5 hash không hợp lệ (phải là 32 ký tự hex)");
        }
        
        // Băm chuỗi MD5 bằng BCrypt (không làm tăng mức độ bảo mật thực sự)
        return hashPassword(md5Hash);
    }
}
