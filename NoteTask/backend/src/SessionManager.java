import com.sun.net.httpserver.HttpExchange;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mengelola session autentikasi pengguna berbasis token acak aman.
 * Mendukung header Authorization Bearer maupun cookie HttpOnly.
 */
public class SessionManager {
    public static final String COOKIE_NAME = "notetask_session";
    private static final long SESSION_TTL_SECONDS = 24L * 60L * 60L; // 24 jam
    private static final SecureRandom secureRandom = new SecureRandom();
    private static final Map<String, SessionInfo> sessions = new ConcurrentHashMap<>();

    private static class SessionInfo {
        final int userId;
        volatile long expiresAt;

        SessionInfo(int userId, long expiresAt) {
            this.userId = userId;
            this.expiresAt = expiresAt;
        }
    }

    public static String createSession(int userId) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        long expiresAt = Instant.now().getEpochSecond() + SESSION_TTL_SECONDS;
        sessions.put(token, new SessionInfo(userId, expiresAt));
        return token;
    }

    public static Integer getUserId(String token) {
        if (token == null || token.trim().isEmpty()) {
            return null;
        }
        SessionInfo info = sessions.get(token);
        if (info == null) {
            return null;
        }
        long now = Instant.now().getEpochSecond();
        if (now > info.expiresAt) {
            sessions.remove(token);
            return null;
        }
        // Perpanjang masa aktif secara sliding
        info.expiresAt = now + SESSION_TTL_SECONDS;
        return info.userId;
    }

    public static void invalidate(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    public static String extractToken(HttpExchange exchange) {
        // 1. Cek header Authorization: Bearer <token>
        String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
        if (authHeader != null && authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = authHeader.substring(7).trim();
            if (!token.isEmpty()) {
                return token;
            }
        }

        // 2. Cek cookie notetask_session
        List<String> cookieHeaders = exchange.getRequestHeaders().get("Cookie");
        if (cookieHeaders != null) {
            for (String header : cookieHeaders) {
                String[] pairs = header.split(";");
                for (String pair : pairs) {
                    String[] kv = pair.trim().split("=", 2);
                    if (kv.length == 2 && COOKIE_NAME.equals(kv[0].trim())) {
                        String val = kv[1].trim();
                        if (!val.isEmpty()) {
                            return val;
                        }
                    }
                }
            }
        }
        return null;
    }

    public static Integer authenticate(HttpExchange exchange) {
        String token = extractToken(exchange);
        return getUserId(token);
    }
}
