import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Controller untuk Dashboard dan CRUD Tugas (termasuk pencarian, filter, dan ubah status).
 */
public class TaskController implements HttpHandler {

    private static final Set<String> VALID_STATUSES = new HashSet<>(Arrays.asList(
        "Belum Dikerjakan",
        "Sedang Dikerjakan",
        "Selesai"
    ));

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
            if ("/api/dashboard".equals(path) && "GET".equals(method)) {
                handleDashboard(exchange, userId);
                return;
            }

            if ("/api/tasks".equals(path) || "/api/tasks/".equals(path)) {
                if ("GET".equals(method)) {
                    handleList(exchange, userId);
                } else if ("POST".equals(method)) {
                    handleCreate(exchange, userId);
                } else {
                    HttpUtil.sendError(exchange, 405, "Method HTTP tidak diizinkan.");
                }
                return;
            }

            // Cek endpoint status: /api/tasks/{id}/status
            if (path.startsWith("/api/tasks/") && path.endsWith("/status")) {
                String middle = path.substring("/api/tasks/".length(), path.length() - "/status".length());
                Integer taskId = parsePositiveInt(middle);
                if (taskId != null && ("PATCH".equals(method) || "PUT".equals(method))) {
                    handleUpdateStatus(exchange, userId, taskId);
                    return;
                }
            }

            Integer taskId = HttpUtil.extractTrailingId(path, "/api/tasks");
            if (taskId != null) {
                if ("GET".equals(method)) {
                    handleGetOne(exchange, userId, taskId);
                } else if ("PUT".equals(method)) {
                    handleUpdate(exchange, userId, taskId);
                } else if ("DELETE".equals(method)) {
                    handleDelete(exchange, userId, taskId);
                } else {
                    HttpUtil.sendError(exchange, 405, "Method HTTP tidak diizinkan.");
                }
                return;
            }

            HttpUtil.sendError(exchange, 404, "Endpoint tugas tidak ditemukan.");
        } catch (IllegalArgumentException e) {
            HttpUtil.sendError(exchange, 400, e.getMessage());
        } catch (IllegalStateException e) {
            System.err.println("[TaskController] Configuration error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, e.getMessage());
        } catch (SQLException e) {
            System.err.println("[TaskController] Database error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, "Terjadi kesalahan pada database MySQL.");
        } catch (Exception e) {
            System.err.println("[TaskController] Unexpected error: " + e.getMessage());
            HttpUtil.sendError(exchange, 500, "Terjadi kesalahan internal server.");
        }
    }

    private void handleDashboard(HttpExchange exchange, int userId) throws IOException, SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            int total = 0;
            int notStarted = 0;
            int inProgress = 0;
            int completed = 0;

            String statsSql = "SELECT "
                + "COUNT(*) AS total, "
                + "SUM(CASE WHEN status = 'Belum Dikerjakan' THEN 1 ELSE 0 END) AS not_started, "
                + "SUM(CASE WHEN status = 'Sedang Dikerjakan' THEN 1 ELSE 0 END) AS in_progress, "
                + "SUM(CASE WHEN status = 'Selesai' THEN 1 ELSE 0 END) AS completed "
                + "FROM tasks WHERE user_id = ?";

            try (PreparedStatement stmt = conn.prepareStatement(statsSql)) {
                stmt.setInt(1, userId);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        total = rs.getInt("total");
                        notStarted = rs.getInt("not_started");
                        inProgress = rs.getInt("in_progress");
                        completed = rs.getInt("completed");
                    }
                }
            }

            int unfinished = total - completed;

            // Tugas terbaru (maks 5)
            List<Map<String, Object>> recentTasks = new ArrayList<>();
            String recentSql = "SELECT t.id, t.title, t.description, t.category_id, c.category_name, "
                + "t.deadline, t.status, t.created_at "
                + "FROM tasks t "
                + "LEFT JOIN categories c ON t.category_id = c.id "
                + "WHERE t.user_id = ? "
                + "ORDER BY t.created_at DESC, t.id DESC LIMIT 5";
            try (PreparedStatement stmt = conn.prepareStatement(recentSql)) {
                stmt.setInt(1, userId);
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        recentTasks.add(mapTaskRow(rs));
                    }
                }
            }

            // Tugas dengan deadline terdekat (belum selesai & memiliki deadline, maks 5)
            List<Map<String, Object>> upcomingTasks = new ArrayList<>();
            String upcomingSql = "SELECT t.id, t.title, t.description, t.category_id, c.category_name, "
                + "t.deadline, t.status, t.created_at "
                + "FROM tasks t "
                + "LEFT JOIN categories c ON t.category_id = c.id "
                + "WHERE t.user_id = ? AND t.status <> 'Selesai' AND t.deadline IS NOT NULL "
                + "ORDER BY t.deadline ASC, t.id ASC LIMIT 5";
            try (PreparedStatement stmt = conn.prepareStatement(upcomingSql)) {
                stmt.setInt(1, userId);
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        upcomingTasks.add(mapTaskRow(rs));
                    }
                }
            }

            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("total_tasks", total);
            summary.put("unfinished_tasks", unfinished);
            summary.put("not_started_tasks", notStarted);
            summary.put("in_progress_tasks", inProgress);
            summary.put("completed_tasks", completed);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("summary", summary);
            data.put("recent_tasks", recentTasks);
            data.put("upcoming_tasks", upcomingTasks);

            HttpUtil.sendSuccess(exchange, 200, null, data);
        }
    }

    private void handleList(HttpExchange exchange, int userId) throws IOException, SQLException {
        Map<String, String> query = HttpUtil.parseQueryParams(exchange.getRequestURI().getRawQuery());
        String search = query.getOrDefault("search", "").trim();
        String categoryParam = query.getOrDefault("category_id", "").trim();
        String statusParam = query.getOrDefault("status", "").trim();

        StringBuilder sql = new StringBuilder(
            "SELECT t.id, t.title, t.description, t.category_id, c.category_name, "
          + "t.deadline, t.status, t.created_at "
          + "FROM tasks t "
          + "LEFT JOIN categories c ON t.category_id = c.id "
          + "WHERE t.user_id = ?"
        );
        List<Object> params = new ArrayList<>();
        params.add(userId);

        if (!search.isEmpty()) {
            sql.append(" AND LOWER(t.title) LIKE LOWER(?)");
            params.add("%" + search + "%");
        }

        if (!categoryParam.isEmpty()) {
            if ("none".equalsIgnoreCase(categoryParam)) {
                sql.append(" AND t.category_id IS NULL");
            } else {
                Integer catId = parsePositiveInt(categoryParam);
                if (catId == null) {
                    HttpUtil.sendError(exchange, 400, "Parameter filter kategori tidak valid.");
                    return;
                }
                sql.append(" AND t.category_id = ?");
                params.add(catId);
            }
        }

        if (!statusParam.isEmpty()) {
            if (!VALID_STATUSES.contains(statusParam)) {
                HttpUtil.sendError(exchange, 400, "Parameter filter status tidak valid.");
                return;
            }
            sql.append(" AND t.status = ?");
            params.add(statusParam);
        }

        sql.append(" ORDER BY CASE WHEN t.status = 'Selesai' THEN 1 ELSE 0 END ASC, "
                 + "CASE WHEN t.deadline IS NULL THEN 1 ELSE 0 END ASC, "
                 + "t.deadline ASC, t.created_at DESC, t.id DESC");

        List<Map<String, Object>> tasks = new ArrayList<>();
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                Object p = params.get(i);
                if (p instanceof Integer) {
                    stmt.setInt(i + 1, (Integer) p);
                } else {
                    stmt.setString(i + 1, String.valueOf(p));
                }
            }
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    tasks.add(mapTaskRow(rs));
                }
            }
        }
        HttpUtil.sendSuccess(exchange, 200, null, tasks);
    }

    private void handleGetOne(HttpExchange exchange, int userId, int taskId) throws IOException, SQLException {
        String sql = "SELECT t.id, t.title, t.description, t.category_id, c.category_name, "
                   + "t.deadline, t.status, t.created_at "
                   + "FROM tasks t "
                   + "LEFT JOIN categories c ON t.category_id = c.id "
                   + "WHERE t.id = ? AND t.user_id = ? LIMIT 1";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, taskId);
            stmt.setInt(2, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    HttpUtil.sendError(exchange, 404, "Tugas tidak ditemukan.");
                    return;
                }
                HttpUtil.sendSuccess(exchange, 200, null, mapTaskRow(rs));
            }
        }
    }

    private void handleCreate(HttpExchange exchange, int userId) throws IOException, SQLException {
        Map<String, Object> body = JsonUtil.parseObject(HttpUtil.readBody(exchange));

        String title = trimOrEmpty(JsonUtil.getString(body, "title"));
        String description = trimOrEmpty(JsonUtil.getString(body, "description"));
        Integer categoryId = parseOptionalCategoryId(body);
        LocalDate deadline = parseOptionalDate(JsonUtil.getString(body, "deadline"));
        String status = trimOrEmpty(JsonUtil.getString(body, "status"));
        if (status.isEmpty()) {
            status = "Belum Dikerjakan";
        }

        if (title.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "Judul tugas wajib diisi.");
            return;
        }
        if (title.length() > 200) {
            HttpUtil.sendError(exchange, 400, "Judul tugas maksimal 200 karakter.");
            return;
        }
        if (description.length() > 2000) {
            HttpUtil.sendError(exchange, 400, "Deskripsi tugas maksimal 2000 karakter.");
            return;
        }
        if (!VALID_STATUSES.contains(status)) {
            HttpUtil.sendError(exchange, 400, "Status tugas harus: Belum Dikerjakan, Sedang Dikerjakan, atau Selesai.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            if (categoryId != null && !userOwnsCategory(conn, userId, categoryId)) {
                HttpUtil.sendError(exchange, 400, "Kategori yang dipilih tidak valid atau bukan milik akun Anda.");
                return;
            }

            String insertSql = "INSERT INTO tasks (user_id, category_id, title, description, deadline, status) "
                             + "VALUES (?, ?, ?, ?, ?, ?)";
            int newId;
            try (PreparedStatement stmt = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                stmt.setInt(1, userId);
                if (categoryId != null) {
                    stmt.setInt(2, categoryId);
                } else {
                    stmt.setNull(2, Types.INTEGER);
                }
                stmt.setString(3, title);
                stmt.setString(4, description);
                if (deadline != null) {
                    stmt.setDate(5, Date.valueOf(deadline));
                } else {
                    stmt.setNull(5, Types.DATE);
                }
                stmt.setString(6, status);
                stmt.executeUpdate();

                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Gagal membuat tugas baru.");
                    }
                    newId = keys.getInt(1);
                }
            }

            Map<String, Object> created = fetchTaskById(conn, userId, newId);
            HttpUtil.sendSuccess(exchange, 201, "Tugas berhasil ditambahkan.", created);
        }
    }

    private void handleUpdate(HttpExchange exchange, int userId, int taskId) throws IOException, SQLException {
        Map<String, Object> body = JsonUtil.parseObject(HttpUtil.readBody(exchange));

        String title = trimOrEmpty(JsonUtil.getString(body, "title"));
        String description = trimOrEmpty(JsonUtil.getString(body, "description"));
        Integer categoryId = parseOptionalCategoryId(body);
        LocalDate deadline = parseOptionalDate(JsonUtil.getString(body, "deadline"));
        String status = trimOrEmpty(JsonUtil.getString(body, "status"));

        if (title.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "Judul tugas wajib diisi.");
            return;
        }
        if (title.length() > 200) {
            HttpUtil.sendError(exchange, 400, "Judul tugas maksimal 200 karakter.");
            return;
        }
        if (description.length() > 2000) {
            HttpUtil.sendError(exchange, 400, "Deskripsi tugas maksimal 2000 karakter.");
            return;
        }
        if (!VALID_STATUSES.contains(status)) {
            HttpUtil.sendError(exchange, 400, "Status tugas harus: Belum Dikerjakan, Sedang Dikerjakan, atau Selesai.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            if (!userOwnsTask(conn, userId, taskId)) {
                HttpUtil.sendError(exchange, 404, "Tugas tidak ditemukan.");
                return;
            }
            if (categoryId != null && !userOwnsCategory(conn, userId, categoryId)) {
                HttpUtil.sendError(exchange, 400, "Kategori yang dipilih tidak valid atau bukan milik akun Anda.");
                return;
            }

            String sql = "UPDATE tasks SET category_id = ?, title = ?, description = ?, deadline = ?, status = ? "
                       + "WHERE id = ? AND user_id = ?";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                if (categoryId != null) {
                    stmt.setInt(1, categoryId);
                } else {
                    stmt.setNull(1, Types.INTEGER);
                }
                stmt.setString(2, title);
                stmt.setString(3, description);
                if (deadline != null) {
                    stmt.setDate(4, Date.valueOf(deadline));
                } else {
                    stmt.setNull(4, Types.DATE);
                }
                stmt.setString(5, status);
                stmt.setInt(6, taskId);
                stmt.setInt(7, userId);
                stmt.executeUpdate();
            }

            Map<String, Object> updated = fetchTaskById(conn, userId, taskId);
            HttpUtil.sendSuccess(exchange, 200, "Tugas berhasil diperbarui.", updated);
        }
    }

    private void handleUpdateStatus(HttpExchange exchange, int userId, int taskId) throws IOException, SQLException {
        Map<String, Object> body = JsonUtil.parseObject(HttpUtil.readBody(exchange));
        String status = trimOrEmpty(JsonUtil.getString(body, "status"));

        if (!VALID_STATUSES.contains(status)) {
            HttpUtil.sendError(exchange, 400, "Status tugas harus: Belum Dikerjakan, Sedang Dikerjakan, atau Selesai.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                 "UPDATE tasks SET status = ? WHERE id = ? AND user_id = ?")) {
            stmt.setString(1, status);
            stmt.setInt(2, taskId);
            stmt.setInt(3, userId);
            int affected = stmt.executeUpdate();
            if (affected == 0) {
                HttpUtil.sendError(exchange, 404, "Tugas tidak ditemukan.");
                return;
            }
            Map<String, Object> updated = fetchTaskById(conn, userId, taskId);
            HttpUtil.sendSuccess(exchange, 200, "Status tugas berhasil diperbarui.", updated);
        }
    }

    private void handleDelete(HttpExchange exchange, int userId, int taskId) throws IOException, SQLException {
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                 "DELETE FROM tasks WHERE id = ? AND user_id = ?")) {
            stmt.setInt(1, taskId);
            stmt.setInt(2, userId);
            int affected = stmt.executeUpdate();
            if (affected == 0) {
                HttpUtil.sendError(exchange, 404, "Tugas tidak ditemukan.");
                return;
            }
            HttpUtil.sendSuccess(exchange, 200, "Tugas berhasil dihapus.", null);
        }
    }

    private boolean userOwnsCategory(Connection conn, int userId, int categoryId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT id FROM categories WHERE id = ? AND user_id = ? LIMIT 1")) {
            stmt.setInt(1, categoryId);
            stmt.setInt(2, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    private boolean userOwnsTask(Connection conn, int userId, int taskId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT id FROM tasks WHERE id = ? AND user_id = ? LIMIT 1")) {
            stmt.setInt(1, taskId);
            stmt.setInt(2, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    private Map<String, Object> fetchTaskById(Connection conn, int userId, int taskId) throws SQLException {
        String sql = "SELECT t.id, t.title, t.description, t.category_id, c.category_name, "
                   + "t.deadline, t.status, t.created_at "
                   + "FROM tasks t LEFT JOIN categories c ON t.category_id = c.id "
                   + "WHERE t.id = ? AND t.user_id = ? LIMIT 1";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, taskId);
            stmt.setInt(2, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? mapTaskRow(rs) : null;
            }
        }
    }

    private Map<String, Object> mapTaskRow(ResultSet rs) throws SQLException {
        Map<String, Object> task = new LinkedHashMap<>();
        task.put("id", rs.getInt("id"));
        task.put("title", rs.getString("title"));
        task.put("description", rs.getString("description") != null ? rs.getString("description") : "");
        int catId = rs.getInt("category_id");
        task.put("category_id", rs.wasNull() ? null : catId);
        task.put("category_name", rs.getString("category_name"));
        Date deadline = rs.getDate("deadline");
        task.put("deadline", deadline != null ? deadline.toString() : null);
        task.put("status", rs.getString("status"));
        task.put("created_at", rs.getTimestamp("created_at") != null
            ? rs.getTimestamp("created_at").toString() : null);
        return task;
    }

    private Integer parseOptionalCategoryId(Map<String, Object> body) {
        if (!body.containsKey("category_id") || body.get("category_id") == null) {
            return null;
        }
        Object val = body.get("category_id");
        if (val instanceof Number) {
            int n = ((Number) val).intValue();
            if (n <= 0) {
                throw new IllegalArgumentException("ID kategori tidak valid.");
            }
            return n;
        }
        String raw = String.valueOf(val).trim();
        if (raw.isEmpty() || "null".equalsIgnoreCase(raw)) {
            return null;
        }
        Integer id = parsePositiveInt(raw);
        if (id == null) {
            throw new IllegalArgumentException("ID kategori tidak valid.");
        }
        return id;
    }

    private LocalDate parseOptionalDate(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Format deadline harus YYYY-MM-DD.");
        }
    }

    private Integer parsePositiveInt(String s) {
        if (s == null || s.isEmpty()) return null;
        try {
            int val = Integer.parseInt(s);
            return val > 0 ? val : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String trimOrEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}
