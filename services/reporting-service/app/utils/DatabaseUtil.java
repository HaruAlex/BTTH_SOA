package utils;

import play.db.Database;
import javax.inject.Inject;
import javax.inject.Singleton;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Tiện ích cơ sở dữ liệu cho Reporting Service.
 */
@Singleton
public class DatabaseUtil {
    
    private final Database db;
    
    @Inject
    public DatabaseUtil(Database db) {
        this.db = db;
    }
    
    public Connection getConnection() throws SQLException {
        return db.getConnection();
    }
    
    public void closeConnection(Connection conn) {
        if (conn != null) {
            try {
                conn.close();
            } catch (SQLException e) {
                // Không ném ngoại lệ khi đóng kết nối thất bại
            }
        }
    }
    
    public Database getDatabase() {
        return db;
    }
}
