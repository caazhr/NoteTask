import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parser dan serializer JSON ringan tanpa dependensi eksternal tambahan.
 */
public class JsonUtil {

    // ======================== SERIALIZER ========================

    public static String stringify(Object value) {
        StringBuilder sb = new StringBuilder();
        writeValue(sb, value);
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private static void writeValue(StringBuilder sb, Object value) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String) {
            writeString(sb, (String) value);
        } else if (value instanceof Number || value instanceof Boolean) {
            sb.append(value.toString());
        } else if (value instanceof Map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (!first) sb.append(',');
                first = false;
                writeString(sb, String.valueOf(entry.getKey()));
                sb.append(':');
                writeValue(sb, entry.getValue());
            }
            sb.append('}');
        } else if (value instanceof List) {
            sb.append('[');
            boolean first = true;
            for (Object item : (List<?>) value) {
                if (!first) sb.append(',');
                first = false;
                writeValue(sb, item);
            }
            sb.append(']');
        } else {
            writeString(sb, value.toString());
        }
    }

    private static void writeString(StringBuilder sb, String str) {
        sb.append('"');
        for (int i = 0; i < str.length(); i++) {
            char c = str.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    // ======================== PARSER ========================

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        Parser parser = new Parser(json);
        Object result = parser.parseValue();
        parser.skipWhitespace();
        if (!parser.isEnd()) {
            throw new IllegalArgumentException("Format JSON tidak valid");
        }
        if (!(result instanceof Map)) {
            throw new IllegalArgumentException("Body JSON harus berupa objek");
        }
        return (Map<String, Object>) result;
    }

    public static String getString(Map<String, Object> map, String key) {
        if (map == null || !map.containsKey(key)) return null;
        Object val = map.get(key);
        if (val == null) return null;
        return String.valueOf(val);
    }

    public static Integer getInt(Map<String, Object> map, String key) {
        if (map == null || !map.containsKey(key)) return null;
        Object val = map.get(key);
        if (val == null) return null;
        if (val instanceof Number) {
            return ((Number) val).intValue();
        }
        String s = String.valueOf(val).trim();
        if (s.isEmpty()) return null;
        return Integer.parseInt(s);
    }

    private static class Parser {
        private final String src;
        private int pos = 0;

        Parser(String src) {
            this.src = src;
        }

        boolean isEnd() {
            return pos >= src.length();
        }

        void skipWhitespace() {
            while (!isEnd()) {
                char c = src.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        Object parseValue() {
            skipWhitespace();
            if (isEnd()) {
                throw new IllegalArgumentException("JSON berakhir tidak terduga");
            }
            char c = src.charAt(pos);
            if (c == '{') return parseObjectInternal();
            if (c == '[') return parseArrayInternal();
            if (c == '"') return parseStringInternal();
            if (c == 't' || c == 'f') return parseBooleanInternal();
            if (c == 'n') return parseNullInternal();
            if (c == '-' || (c >= '0' && c <= '9')) return parseNumberInternal();
            throw new IllegalArgumentException("Karakter JSON tidak valid pada posisi " + pos);
        }

        private Map<String, Object> parseObjectInternal() {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++; // skip '{'
            skipWhitespace();
            if (!isEnd() && src.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (isEnd() || src.charAt(pos) != '"') {
                    throw new IllegalArgumentException("Key objek JSON harus berupa string");
                }
                String key = parseStringInternal();
                skipWhitespace();
                if (isEnd() || src.charAt(pos) != ':') {
                    throw new IllegalArgumentException("Diharapkan ':' setelah key JSON");
                }
                pos++;
                Object val = parseValue();
                map.put(key, val);
                skipWhitespace();
                if (isEnd()) {
                    throw new IllegalArgumentException("Objek JSON belum ditutup");
                }
                char next = src.charAt(pos);
                if (next == '}') {
                    pos++;
                    return map;
                } else if (next == ',') {
                    pos++;
                } else {
                    throw new IllegalArgumentException("Diharapkan ',' atau '}' pada objek JSON");
                }
            }
        }

        private List<Object> parseArrayInternal() {
            List<Object> list = new ArrayList<>();
            pos++; // skip '['
            skipWhitespace();
            if (!isEnd() && src.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWhitespace();
                if (isEnd()) {
                    throw new IllegalArgumentException("Array JSON belum ditutup");
                }
                char next = src.charAt(pos);
                if (next == ']') {
                    pos++;
                    return list;
                } else if (next == ',') {
                    pos++;
                } else {
                    throw new IllegalArgumentException("Diharapkan ',' atau ']' pada array JSON");
                }
            }
        }

        private String parseStringInternal() {
            pos++; // skip opening '"'
            StringBuilder sb = new StringBuilder();
            while (!isEnd()) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                } else if (c == '\\') {
                    if (isEnd()) throw new IllegalArgumentException("Escape string JSON tidak lengkap");
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > src.length()) {
                                throw new IllegalArgumentException("Unicode escape tidak lengkap");
                            }
                            String hex = src.substring(pos, pos + 4);
                            sb.append((char) Integer.parseInt(hex, 16));
                            pos += 4;
                            break;
                        default:
                            throw new IllegalArgumentException("Escape karakter tidak dikenal: \\" + esc);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("String JSON belum ditutup");
        }

        private Boolean parseBooleanInternal() {
            if (src.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (src.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            throw new IllegalArgumentException("Nilai boolean JSON tidak valid");
        }

        private Object parseNullInternal() {
            if (src.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            throw new IllegalArgumentException("Nilai null JSON tidak valid");
        }

        private Number parseNumberInternal() {
            int start = pos;
            if (src.charAt(pos) == '-') pos++;
            while (!isEnd() && Character.isDigit(src.charAt(pos))) pos++;
            boolean isFloat = false;
            if (!isEnd() && src.charAt(pos) == '.') {
                isFloat = true;
                pos++;
                while (!isEnd() && Character.isDigit(src.charAt(pos))) pos++;
            }
            if (!isEnd() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                isFloat = true;
                pos++;
                if (!isEnd() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) pos++;
                while (!isEnd() && Character.isDigit(src.charAt(pos))) pos++;
            }
            String numStr = src.substring(start, pos);
            return isFloat ? Double.parseDouble(numStr) : Long.parseLong(numStr);
        }
    }
}
