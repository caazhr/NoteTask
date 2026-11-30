import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Controller Pengaturan Akun: melihat profil, mengubah profil, dan mengubah password.
 */
public class UserController implements HttpHandler {
    private static final Pattern EMAIL_PATTERN =
        Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern USERNAME_PATTERN =
        Pattern.compile("^[A-Za-z0-9._-]{3,50}$");

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (HttpUtil.handlePreflight(exchange)) return;

        Integer userId = SessionManager.authenticate(exchange);
        if (userId == null) {
            HttpUtil.sendError(exchange, 401, "Silakan login terlebih dahulu.");
            return;
        }

        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod().toUpperCase();

        try {
            if ("/api/user/profile".equals(path)) {
                if ("GET".equals(method)) {
                    handleGetProfile(exchange, userId);
                } else if ("PUT".equals(method)) {
                    handleUpdateProfile(exchange, userId);
                } else {
                    HttpUtil.sendError(exchange, 405, "Method HTTP tidak diizinkan.");
                }
            } else if ("/api/user/password".equals(path) && "PUT".equals(method)) {
                handleChangePassword(exchange, userId);
            } else {
                HttpUtil.sendError(exchange, 404, "Endpoint pengaturan akun tidak ditemukan.");
            }
        } catch (IllegalArgumentException e) {
            HttpUtil.sendError(exchange, 400, e.getMessage());
        } catch (IllegalStateException e) {
            System.err.println("[UserController] Configuration error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, e.getMessage());
        } catch (SQLException e) {
            System.err.println("[UserController] Database error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, "Terjadi kesalahan pada database MySQL.");
        } catch (Exception e) {
            System.err.println("[UserController] Unexpected error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, "Terjadi kesalahan internal server.");
        }
    }

    private void handleGetProfile(HttpExchange exchange, int userId) throws IOException, SQLException {
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                 "SELECT id, full_name, username, email, created_at FROM users WHERE id = ? LIMIT 1")) {
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    HttpUtil.sendError(exchange, 404, "Pengguna tidak ditemukan.");
                    return;
                }
                Map<String, Object> profile = new LinkedHashMap<>();
                profile.put("id", rs.getInt("id"));
                profile.put("full_name", rs.getString("full_name"));
                profile.put("username", rs.getString("username"));
                profile.put("email", rs.getString("email"));
                profile.put("created_at", rs.getTimestamp("created_at") != null
                    ? rs.getTimestamp("created_at").toString() : null);

                HttpUtil.sendSuccess(exchange, 200, null, profile);
            }
        }
    }

    private void handleUpdateProfile(HttpExchange exchange, int userId) throws IOException, SQLException {
        Map<String, Object> body = JsonUtil.parseObject(HttpUtil.readBody(exchange));

        String fullName = trimOrEmpty(JsonUtil.getString(body, "full_name"));
        String username = trimOrEmpty(JsonUtil.getString(body, "username"));
        String email = trimOrEmpty(JsonUtil.getString(body, "email")).toLowerCase();

        if (fullName.isEmpty() || username.isEmpty() || email.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "Nama lengkap, username, dan email wajib diisi.");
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

        try (Connection conn = DatabaseConnection.getConnection()) {
            // Cek apakah username dipakai pengguna lain
            try (PreparedStatement checkUser = conn.prepareStatement(
                    "SELECT id FROM users WHERE LOWER(username) = LOWER(?) AND id <> ? LIMIT 1")) {
                checkUser.setString(1, username);
                checkUser.setInt(2, userId);
                try (ResultSet rs = checkUser.executeQuery()) {
                    if (rs.next()) {
                        HttpUtil.sendError(exchange, 409, "Username sudah digunakan oleh akun lain.");
                        return;
                    }
                }
            }

            // Cek apakah email dipakai pengguna lain
            try (PreparedStatement checkEmail = conn.prepareStatement(
                    "SELECT id FROM users WHERE LOWER(email) = LOWER(?) AND id <> ? LIMIT 1")) {
                checkEmail.setString(1, email);
                checkEmail.setInt(2, userId);
                try (ResultSet rs = checkEmail.executeQuery()) {
                    if (rs.next()) {
                        HttpUtil.sendError(exchange, 409, "Email sudah digunakan oleh akun lain.");
                        return;
                    }
                }
            }

            try (PreparedStatement update = conn.prepareStatement(
                    "UPDATE users SET full_name = ?, username = ?, email = ? WHERE id = ?")) {
                update.setString(1, fullName);
                update.setString(2, username);
                update.setString(3, email);
                update.setInt(4, userId);
                update.executeUpdate();
            }

            Map<String, Object> updated = new LinkedHashMap<>();
            updated.put("id", userId);
            updated.put("full_name", fullName);
            updated.put("username", username);
            updated.put("email", email);

            HttpUtil.sendSuccess(exchange, 200, "Profil berhasil diperbarui.", updated);
        }
    }

    private void handleChangePassword(HttpExchange exchange, int userId) throws IOException, SQLException {
        Map<String, Object> body = JsonUtil.parseObject(HttpUtil.readBody(exchange));

        String currentPassword = JsonUtil.getString(body, "current_password");
        String newPassword = JsonUtil.getString(body, "new_password");
        String confirmPassword = JsonUtil.getString(body, "confirm_password");

        if (currentPassword == null || currentPassword.isEmpty()
                || newPassword == null || newPassword.isEmpty()
                || confirmPassword == null || confirmPassword.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "Semua kolom kata sandi wajib diisi.");
            return;
        }
        if (newPassword.length() < 6) {
            HttpUtil.sendError(exchange, 400, "Password baru minimal terdiri dari 6 karakter.");
            return;
        }
        if (!newPassword.equals(confirmPassword)) {
            HttpUtil.sendError(exchange, 400, "Konfirmasi password baru tidak cocok.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            String storedHash;
            try (PreparedStatement stmt = conn.prepareStatement(
                    "SELECT password FROM users WHERE id = ? LIMIT 1")) {
                stmt.setInt(1, userId);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) {
                        HttpUtil.sendError(exchange, 404, "Pengguna tidak ditemukan.");
                        return;
                    }
                    storedHash = rs.getString("password");
                }
            }

            if (!PasswordUtil.verifyPassword(currentPassword, storedHash)) {
                HttpUtil.sendError(exchange, 400, "Password saat ini tidak sesuai.");
                return;
            }

            String newHash = PasswordUtil.hashPassword(newPassword);
            try (PreparedStatement update = conn.prepareStatement(
                    "UPDATE users SET password = ? WHERE id = ?")) {
                update.setString(1, newHash);
                update.setInt(2, userId);
                update.executeUpdate();
            }

            HttpUtil.sendSuccess(exchange, 200, "Password berhasil diubah.", null);
        }
    }

    private String trimOrEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}
