import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Controller autentikasi: Register, Login, Logout, dan cek session aktif.
 */
public class AuthController implements HttpHandler {
    private static final Pattern EMAIL_PATTERN =
        Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern USERNAME_PATTERN =
        Pattern.compile("^[A-Za-z0-9._-]{3,50}$");

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (HttpUtil.handlePreflight(exchange)) return;

        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod().toUpperCase();

        try {
            if ("/api/auth/register".equals(path) && "POST".equals(method)) {
                handleRegister(exchange);
            } else if ("/api/auth/login".equals(path) && "POST".equals(method)) {
                handleLogin(exchange);
            } else if ("/api/auth/logout".equals(path) && "POST".equals(method)) {
                handleLogout(exchange);
            } else if ("/api/auth/me".equals(path) && "GET".equals(method)) {
                handleMe(exchange);
            } else {
                HttpUtil.sendError(exchange, 404, "Endpoint autentikasi tidak ditemukan.");
            }
        } catch (IllegalArgumentException e) {
            HttpUtil.sendError(exchange, 400, e.getMessage());
        } catch (IllegalStateException e) {
            System.err.println("[AuthController] Configuration error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, e.getMessage());
        } catch (SQLException e) {
            System.err.println("[AuthController] Database error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, "Terjadi kesalahan pada database MySQL. Pastikan MySQL berjalan dan database 'notetask' sudah diimpor.");
        } catch (Exception e) {
            System.err.println("[AuthController] Unexpected error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, "Terjadi kesalahan internal server.");
        }
    }

    private void handleRegister(HttpExchange exchange) throws IOException, SQLException {
        Map<String, Object> body = JsonUtil.parseObject(HttpUtil.readBody(exchange));

        String fullName = trimOrEmpty(JsonUtil.getString(body, "full_name"));
        String username = trimOrEmpty(JsonUtil.getString(body, "username"));
        String email = trimOrEmpty(JsonUtil.getString(body, "email")).toLowerCase();
        String password = JsonUtil.getString(body, "password");
        String confirmPassword = JsonUtil.getString(body, "confirm_password");

        if (fullName.isEmpty() || username.isEmpty() || email.isEmpty()
                || password == null || password.isEmpty()
                || confirmPassword == null || confirmPassword.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "Seluruh kolom pendaftaran wajib diisi.");
            return;
        }
        if (fullName.length() < 2 || fullName.length() > 100) {
            HttpUtil.sendError(exchange, 400, "Nama lengkap harus terdiri dari 2 hingga 100 karakter.");
            return;
        }
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            HttpUtil.sendError(exchange, 400, "Username harus 3-50 karakter (huruf, angka, titik, garis bawah, atau tanda hubung).");
            return;
        }
        if (email.length() > 100 || !EMAIL_PATTERN.matcher(email).matches()) {
            HttpUtil.sendError(exchange, 400, "Format email tidak valid.");
            return;
        }
        if (password.length() < 6) {
            HttpUtil.sendError(exchange, 400, "Password minimal terdiri dari 6 karakter.");
            return;
        }
        if (!password.equals(confirmPassword)) {
            HttpUtil.sendError(exchange, 400, "Konfirmasi password tidak cocok.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            // Cek apakah username sudah terdaftar
            try (PreparedStatement checkUser = conn.prepareStatement(
                    "SELECT id FROM users WHERE LOWER(username) = LOWER(?) LIMIT 1")) {
                checkUser.setString(1, username);
                try (ResultSet rs = checkUser.executeQuery()) {
                    if (rs.next()) {
                        HttpUtil.sendError(exchange, 409, "Username sudah digunakan oleh akun lain.");
                        return;
                    }
                }
            }

            // Cek apakah email sudah terdaftar
            try (PreparedStatement checkEmail = conn.prepareStatement(
                    "SELECT id FROM users WHERE LOWER(email) = LOWER(?) LIMIT 1")) {
                checkEmail.setString(1, email);
                try (ResultSet rs = checkEmail.executeQuery()) {
                    if (rs.next()) {
                        HttpUtil.sendError(exchange, 409, "Email sudah terdaftar pada akun lain.");
                        return;
                    }
                }
            }

            String hashedPassword = PasswordUtil.hashPassword(password);

            String insertSql = "INSERT INTO users (full_name, username, email, password) VALUES (?, ?, ?, ?)";
            int newUserId;
            try (PreparedStatement stmt = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                stmt.setString(1, fullName);
                stmt.setString(2, username);
                stmt.setString(3, email);
                stmt.setString(4, hashedPassword);
                stmt.executeUpdate();

                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Gagal mendapatkan ID pengguna baru.");
                    }
                    newUserId = keys.getInt(1);
                }
            }

            Map<String, Object> userData = new LinkedHashMap<>();
            userData.put("id", newUserId);
            userData.put("full_name", fullName);
            userData.put("username", username);
            userData.put("email", email);

            HttpUtil.sendSuccess(exchange, 201, "Pendaftaran berhasil. Silakan login menggunakan akun Anda.", userData);
        }
    }

    private void handleLogin(HttpExchange exchange) throws IOException, SQLException {
        Map<String, Object> body = JsonUtil.parseObject(HttpUtil.readBody(exchange));

        String identifier = trimOrEmpty(JsonUtil.getString(body, "identifier"));
        if (identifier.isEmpty()) {
            identifier = trimOrEmpty(JsonUtil.getString(body, "username"));
        }
        if (identifier.isEmpty()) {
            identifier = trimOrEmpty(JsonUtil.getString(body, "email"));
        }
        String password = JsonUtil.getString(body, "password");

        if (identifier.isEmpty() || password == null || password.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "Username/email dan password wajib diisi.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            String sql = "SELECT id, full_name, username, email, password, created_at "
                       + "FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(email) = LOWER(?) LIMIT 1";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, identifier);
                stmt.setString(2, identifier);

                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) {
                        HttpUtil.sendError(exchange, 401, "Username/email atau password salah.");
                        return;
                    }

                    String storedHash = rs.getString("password");
                    if (!PasswordUtil.verifyPassword(password, storedHash)) {
                        HttpUtil.sendError(exchange, 401, "Username/email atau password salah.");
                        return;
                    }

                    int userId = rs.getInt("id");
                    String token = SessionManager.createSession(userId);

                    // Set HttpOnly session cookie
                    exchange.getResponseHeaders().add(
                        "Set-Cookie",
                        SessionManager.COOKIE_NAME + "=" + token + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=86400"
                    );

                    Map<String, Object> user = new LinkedHashMap<>();
                    user.put("id", userId);
                    user.put("full_name", rs.getString("full_name"));
                    user.put("username", rs.getString("username"));
                    user.put("email", rs.getString("email"));
                    user.put("created_at", rs.getTimestamp("created_at") != null
                        ? rs.getTimestamp("created_at").toString() : null);

                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("token", token);
                    data.put("user", user);

                    HttpUtil.sendSuccess(exchange, 200, "Login berhasil.", data);
                }
            }
        }
    }

    private void handleLogout(HttpExchange exchange) throws IOException {
        String token = SessionManager.extractToken(exchange);
        SessionManager.invalidate(token);

        exchange.getResponseHeaders().add(
            "Set-Cookie",
            SessionManager.COOKIE_NAME + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0"
        );

        HttpUtil.sendSuccess(exchange, 200, "Berhasil keluar dari akun.", null);
    }

    private void handleMe(HttpExchange exchange) throws IOException, SQLException {
        Integer userId = SessionManager.authenticate(exchange);
        if (userId == null) {
            HttpUtil.sendError(exchange, 401, "Sesi login tidak valid atau telah berakhir.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            String sql = "SELECT id, full_name, username, email, created_at FROM users WHERE id = ? LIMIT 1";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setInt(1, userId);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) {
                        HttpUtil.sendError(exchange, 401, "Akun tidak ditemukan.");
                        return;
                    }
                    Map<String, Object> user = new LinkedHashMap<>();
                    user.put("id", rs.getInt("id"));
                    user.put("full_name", rs.getString("full_name"));
                    user.put("username", rs.getString("username"));
                    user.put("email", rs.getString("email"));
                    user.put("created_at", rs.getTimestamp("created_at") != null
                        ? rs.getTimestamp("created_at").toString() : null);

                    HttpUtil.sendSuccess(exchange, 200, null, user);
                }
            }
        }
    }

    private String trimOrEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}
