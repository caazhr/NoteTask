import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Buat menjalankan server HTTP untuk NoteTask, menangani request API dan menyajikan file frontend statis.
 */
public class Main {

    public static void main(String[] args) throws Exception {
        EnvLoader.load();

        int port = 8080;
        try {
            port = Integer.parseInt(
                EnvLoader.get("PORT", EnvLoader.get("SERVER_PORT", "8080"))
             );
        } catch (NumberFormatException ignored) {
        }

        // buat cek koneksi ke database MySQL saat server dijalankan
        boolean dbOk = DatabaseConnection.testConnection();
        if (dbOk) {
            System.out.println("[NoteTask] Koneksi ke database MySQL berhasil.");
        } else {
            System.err.println("[NoteTask] PERINGATAN: Koneksi MySQL belum berhasil. Periksa file .env dan pastikan layanan MySQL berjalan.");
        }

        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.setExecutor(Executors.newFixedThreadPool(16));

        // Buat endpoint health check untuk memeriksa status server dan koneksi database
        server.createContext("/api/health", exchange -> {
            if (HttpUtil.handlePreflight(exchange)) return;
            Map<String, Object> status = new LinkedHashMap<>();
            status.put("app", "NoteTask API");
            status.put("database_connected", DatabaseConnection.testConnection());
            HttpUtil.sendSuccess(exchange, 200, "Server aktif.", status);
        });

        // buat endpoint API untuk autentikasi, kategori, tugas, dan pengguna
        server.createContext("/api/auth", new AuthController());
        server.createContext("/api/categories", new CategoryController());

        TaskController taskController = new TaskController();
        server.createContext("/api/dashboard", taskController);
        server.createContext("/api/tasks", taskController);

        server.createContext("/api/user", new UserController());

        // buat menyajikan file frontend statis dari direktori "frontend" atau subdirektori relatif
        File frontendDir = resolveFrontendDir();
        server.createContext("/", new StaticFileHandler(frontendDir));

        server.start();
        System.out.println("====================================================");
        System.out.println("  NoteTask Server berjalan di http://localhost:" + port);
        if (frontendDir != null) {
            System.out.println("  Frontend disajikan dari: " + frontendDir.getAbsolutePath());
        }
        System.out.println("====================================================");
    }

    private static File resolveFrontendDir() {
        String[] candidates = {
            "frontend",
            "../frontend",
            "../../frontend"
        };
        for (String c : candidates) {
            File dir = new File(c);
            if (dir.exists() && dir.isDirectory()) {
                return dir;
            }
        }
        return null;
    }

    private static class StaticFileHandler implements HttpHandler {
        private final File baseDir;

        StaticFileHandler(File baseDir) {
            this.baseDir = baseDir;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String requestPath = exchange.getRequestURI().getPath();
            if (requestPath.startsWith("/api/")) {
                HttpUtil.sendError(exchange, 404, "Endpoint API tidak ditemukan.");
                return;
            }
            if (baseDir == null) {
                HttpUtil.sendError(exchange, 404, "Direktori frontend tidak ditemukan.");
                return;
            }

            if ("/".equals(requestPath)) {
                requestPath = "/index.html";
            }

            Path basePath = baseDir.toPath().toAbsolutePath().normalize();
            Path targetPath = basePath.resolve(requestPath.substring(1)).normalize();

            // Cegah path traversal
            if (!targetPath.startsWith(basePath) || !Files.exists(targetPath) || Files.isDirectory(targetPath)) {
                byte[] notFound = "404 - Halaman tidak ditemukan".getBytes();
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
                exchange.sendResponseHeaders(404, notFound.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(notFound);
                }
                return;
            }

            byte[] content = Files.readAllBytes(targetPath);
            exchange.getResponseHeaders().set("Content-Type", detectContentType(targetPath.toString()));
            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
            exchange.sendResponseHeaders(200, content.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(content);
            }
        }

        private String detectContentType(String fileName) {
            String lower = fileName.toLowerCase();
            if (lower.endsWith(".html")) return "text/html; charset=UTF-8";
            if (lower.endsWith(".css")) return "text/css; charset=UTF-8";
            if (lower.endsWith(".js")) return "application/javascript; charset=UTF-8";
            if (lower.endsWith(".svg")) return "image/svg+xml";
            if (lower.endsWith(".png")) return "image/png";
            if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
            if (lower.endsWith(".ico")) return "image/x-icon";
            if (lower.endsWith(".json")) return "application/json; charset=UTF-8";
            return "application/octet-stream";
        }
    }
}
