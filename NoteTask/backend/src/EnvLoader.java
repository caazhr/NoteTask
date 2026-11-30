import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Memuat konfigurasi dari file .env dan environment variables sistem.
 * Kredensial database tidak pernah ditulis langsung di source code.
 */
public class EnvLoader {
    private static final Map<String, String> envValues = new HashMap<>();
    private static boolean loaded = false;

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;

        File envFile = findEnvFile();
        if (envFile == null || !envFile.exists()) {
            return;
        }

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(envFile), StandardCharsets.UTF_8))) {
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                if (firstLine && line.startsWith("\uFEFF")) {
                    line = line.substring(1);
                }
                firstLine = false;
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int eqIndex = trimmed.indexOf('=');
                if (eqIndex <= 0) {
                    continue;
                }
                String key = trimmed.substring(0, eqIndex).trim();
                String value = trimmed.substring(eqIndex + 1).trim();
                if ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'"))) {
                    if (value.length() >= 2) {
                        value = value.substring(1, value.length() - 1);
                    }
                }
                envValues.put(key, value);
            }
        } catch (Exception e) {
            System.err.println("[EnvLoader] Gagal membaca file .env: " + e.getMessage());
        }
    }

    private static File findEnvFile() {
        String[] candidates = {
            ".env",
            "../.env",
            "../../.env"
        };
        for (String path : candidates) {
            File f = new File(path);
            if (f.exists() && f.isFile()) {
                return f;
            }
        }
        return null;
    }

    public static String get(String key, String defaultValue) {
        load();
        String sysVal = System.getenv(key);
        if (sysVal != null && !sysVal.isEmpty()) {
            return sysVal;
        }
        String fileVal = envValues.get(key);
        if (fileVal != null) {
            return fileVal;
        }
        return defaultValue;
    }

    public static String getRequired(String key) {
        load();
        String sysVal = System.getenv(key);
        if (sysVal != null) {
            return sysVal;
        }
        if (envValues.containsKey(key)) {
            return envValues.get(key);
        }
        throw new IllegalStateException(
            "Konfigurasi '" + key + "' belum diatur. Silakan salin .env.example menjadi .env dan isi konfigurasi MySQL.");
    }
}
