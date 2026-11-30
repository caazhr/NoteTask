import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * buat menangani request terkait kategori: daftar kategori, tambah kategori, ubah kategori, hapus kategori.    
 */
public class CategoryController implements HttpHandler {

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
            if ("/api/categories".equals(path) || "/api/categories/".equals(path)) {
                if ("GET".equals(method)) {
                    handleList(exchange, userId);
                } else if ("POST".equals(method)) {
                    handleCreate(exchange, userId);
                } else {
                    HttpUtil.sendError(exchange, 405, "Method HTTP tidak diizinkan.");
                }
                return;
            }

            Integer categoryId = HttpUtil.extractTrailingId(path, "/api/categories");
            if (categoryId != null) {
                if ("PUT".equals(method)) {
                    handleUpdate(exchange, userId, categoryId);
                } else if ("DELETE".equals(method)) {
                    handleDelete(exchange, userId, categoryId);
                } else {
                    HttpUtil.sendError(exchange, 405, "Method HTTP tidak diizinkan.");
                }
                return;
            }

            HttpUtil.sendError(exchange, 404, "Endpoint kategori tidak ditemukan.");
        } catch (IllegalArgumentException e) {
            HttpUtil.sendError(exchange, 400, e.getMessage());
        } catch (IllegalStateException e) {
            System.err.println("[CategoryController] Configuration error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, e.getMessage());
        } catch (SQLException e) {
            System.err.println("[CategoryController] Database error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, "Terjadi kesalahan pada database MySQL.");
        } catch (Exception e) {
            System.err.println("[CategoryController] Unexpected error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, "Terjadi kesalahan internal server.");
        }
    }

    private void handleList(HttpExchange exchange, int userId) throws IOException, SQLException {
        String sql = "SELECT c.id, c.category_name, c.created_at, COUNT(t.id) AS task_count "
                   + "FROM categories c "
                   + "LEFT JOIN tasks t ON t.category_id = c.id AND t.user_id = c.user_id "
                   + "WHERE c.user_id = ? "
                   + "GROUP BY c.id, c.category_name, c.created_at "
                   + "ORDER BY c.created_at DESC, c.id DESC";

        List<Map<String, Object>> categories = new ArrayList<>();
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", rs.getInt("id"));
                    item.put("category_name", rs.getString("category_name"));
                    item.put("task_count", rs.getInt("task_count"));
                    item.put("created_at", rs.getTimestamp("created_at") != null
                        ? rs.getTimestamp("created_at").toString() : null);
                    categories.add(item);
                }
            }
        }
        HttpUtil.sendSuccess(exchange, 200, null, categories);
    }

    private void handleCreate(HttpExchange exchange, int userId) throws IOException, SQLException {
        Map<String, Object> body = JsonUtil.parseObject(HttpUtil.readBody(exchange));
        String name = JsonUtil.getString(body, "category_name");
        name = name == null ? "" : name.trim();

        if (name.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "Nama kategori wajib diisi.");
            return;
        }
        if (name.length() > 100) {
            HttpUtil.sendError(exchange, 400, "Nama kategori maksimal 100 karakter.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            // buat cek kalau nama kategori sudah dipakai oleh akun pengguna yang sama
            try (PreparedStatement check = conn.prepareStatement(
                    "SELECT id FROM categories WHERE user_id = ? AND LOWER(category_name) = LOWER(?) LIMIT 1")) {
                check.setInt(1, userId);
                check.setString(2, name);
                try (ResultSet rs = check.executeQuery()) {
                    if (rs.next()) {
                        HttpUtil.sendError(exchange, 409, "Kategori dengan nama tersebut sudah ada.");
                        return;
                    }
                }
            }

            int newId;
            try (PreparedStatement insert = conn.prepareStatement(
                    "INSERT INTO categories (user_id, category_name) VALUES (?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                insert.setInt(1, userId);
                insert.setString(2, name);
                insert.executeUpdate();
                try (ResultSet keys = insert.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Gagal membuat kategori.");
                    }
                    newId = keys.getInt(1);
                }
            }

            Map<String, Object> created = new LinkedHashMap<>();
            created.put("id", newId);
            created.put("category_name", name);
            created.put("task_count", 0);

            HttpUtil.sendSuccess(exchange, 201, "Kategori berhasil ditambahkan.", created);
        }
    }

    private void handleUpdate(HttpExchange exchange, int userId, int categoryId) throws IOException, SQLException {
        Map<String, Object> body = JsonUtil.parseObject(HttpUtil.readBody(exchange));
        String name = JsonUtil.getString(body, "category_name");
        name = name == null ? "" : name.trim();

        if (name.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "Nama kategori wajib diisi.");
            return;
        }
        if (name.length() > 100) {
            HttpUtil.sendError(exchange, 400, "Nama kategori maksimal 100 karakter.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            // buat cek kalau kategori yang ingin diubah memang milik user yang lagi login
            try (PreparedStatement ownerCheck = conn.prepareStatement(
                    "SELECT id FROM categories WHERE id = ? AND user_id = ? LIMIT 1")) {
                ownerCheck.setInt(1, categoryId);
                ownerCheck.setInt(2, userId);
                try (ResultSet rs = ownerCheck.executeQuery()) {
                    if (!rs.next()) {
                        HttpUtil.sendError(exchange, 404, "Kategori tidak ditemukan.");
                        return;
                    }
                }
            }

            // buat cek kalau nama kategori sudah dipakai oleh akun pengguna yang sama
            try (PreparedStatement dupCheck = conn.prepareStatement(
                    "SELECT id FROM categories WHERE user_id = ? AND LOWER(category_name) = LOWER(?) AND id <> ? LIMIT 1")) {
                dupCheck.setInt(1, userId);
                dupCheck.setString(2, name);
                dupCheck.setInt(3, categoryId);
                try (ResultSet rs = dupCheck.executeQuery()) {
                    if (rs.next()) {
                        HttpUtil.sendError(exchange, 409, "Kategori dengan nama tersebut sudah ada.");
                        return;
                    }
                }
            }

            try (PreparedStatement update = conn.prepareStatement(
                    "UPDATE categories SET category_name = ? WHERE id = ? AND user_id = ?")) {
                update.setString(1, name);
                update.setInt(2, categoryId);
                update.setInt(3, userId);
                update.executeUpdate();
            }

            Map<String, Object> updated = new LinkedHashMap<>();
            updated.put("id", categoryId);
            updated.put("category_name", name);

            HttpUtil.sendSuccess(exchange, 200, "Kategori berhasil diperbarui.", updated);
        }
    }

    private void handleDelete(HttpExchange exchange, int userId, int categoryId) throws IOException, SQLException {
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement delete = conn.prepareStatement(
                 "DELETE FROM categories WHERE id = ? AND user_id = ?")) {
            delete.setInt(1, categoryId);
            delete.setInt(2, userId);
            int affected = delete.executeUpdate();
            if (affected == 0) {
                HttpUtil.sendError(exchange, 404, "Kategori tidak ditemukan.");
                return;
            }
            HttpUtil.sendSuccess(exchange, 200, "Kategori berhasil dihapus.", null);
        }
    }
}
