import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Mengelola koneksi JDBC antara backend Java dan database MySQL (notetask).
 */
public class DatabaseConnection {
    private static boolean driverLoaded = false;

    private static synchronized void ensureDriverLoaded() throws SQLException {
        if (!driverLoaded) {
            try {
                Class.forName("com.mysql.cj.jdbc.Driver");
                driverLoaded = true;
            } catch (ClassNotFoundException e) {
                throw new SQLException(
                    "MySQL Connector/J driver tidak ditemukan. Pastikan mysql-connector-j.jar berada di classpath.", e);
            }
        }
    }

    public static Connection getConnection() throws SQLException {
        ensureDriverLoaded();

        String host = EnvLoader.get("DB_HOST", "localhost");
        String port = EnvLoader.get("DB_PORT", "3306");
        String dbName = EnvLoader.get("DB_NAME", "notetask");
        String user = EnvLoader.getRequired("DB_USER");
        String password = EnvLoader.get("DB_PASSWORD", "");

        String url = String.format(
            "jdbc:mysql://%s:%s/%s?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Jakarta&characterEncoding=UTF-8",
            host, port, dbName
        );

        return DriverManager.getConnection(url, user, password);
    }

    public static boolean testConnection() {
        try (Connection conn = getConnection()) {
            return conn != null && conn.isValid(3);
        } catch (Exception e) {
            System.err.println("[DatabaseConnection] Koneksi MySQL gagal: " + e.getMessage());
            return false;
        }
    }
}
