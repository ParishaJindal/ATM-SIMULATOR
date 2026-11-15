package com.atm.util;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight, zero-dependency JSON utility for serialization and deserialization.
 * Demonstrates: Core Java String parsing, recursion, Java Collections (Map, List),
 * Character manipulation, and custom object mapping.
 */
public class JsonUtil {

    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Serializes any supported Java object (Map, List, Primitive, String, Number, Boolean) to JSON.
     */
    public static String toJson(Object obj) {
        if (obj == null) {
            return "null";
        }
        if (obj instanceof String) {
            return "\"" + escapeString((String) obj) + "\"";
        }
        if (obj instanceof Number || obj instanceof Boolean) {
            return obj.toString();
        }
        if (obj instanceof LocalDateTime) {
            return "\"" + ((LocalDateTime) obj).format(ISO_FORMATTER) + "\"";
        }
        if (obj instanceof Map<?, ?> map) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) sb.append(",");
                sb.append("\"").append(escapeString(String.valueOf(entry.getKey()))).append("\":");
                sb.append(toJson(entry.getValue()));
                first = false;
            }
            sb.append("}");
            return sb.toString();
        }
        if (obj instanceof Iterable<?> list) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Object item : list) {
                if (!first) sb.append(",");
                sb.append(toJson(item));
                first = false;
            }
            sb.append("]");
            return sb.toString();
        }

        // POJO Reflection serialization for domain models (e.g., TransferReceipt, Transfer)
        try {
            java.lang.reflect.Method toMapMethod = null;
            try {
                toMapMethod = obj.getClass().getMethod("toMap");
            } catch (NoSuchMethodException ignored) {}

            if (toMapMethod != null) {
                Object mapResult = toMapMethod.invoke(obj);
                return toJson(mapResult);
            }

            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            java.lang.reflect.Method[] methods = obj.getClass().getMethods();
            for (java.lang.reflect.Method m : methods) {
                if (m.getParameterCount() == 0 && !m.getName().equals("getClass")) {
                    String propName = null;
                    if (m.getName().startsWith("get") && m.getName().length() > 3) {
                        propName = Character.toLowerCase(m.getName().charAt(3)) + m.getName().substring(4);
                    } else if (m.getName().startsWith("is") && m.getName().length() > 2) {
                        propName = Character.toLowerCase(m.getName().charAt(2)) + m.getName().substring(3);
                    }
                    if (propName != null) {
                        try {
                            Object val = m.invoke(obj);
                            if (!first) sb.append(",");
                            sb.append("\"").append(escapeString(propName)).append("\":");
                            sb.append(toJson(val));
                            first = false;
                        } catch (Exception ignored) {}
                    }
                }
            }
            if (!first) {
                sb.append("}");
                return sb.toString();
            }
        } catch (Exception ignored) {}

        return "\"" + escapeString(obj.toString()) + "\"";
    }

    private static String escapeString(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < ' ') {
                        String t = "000" + Integer.toHexString(c);
                        sb.append("\\u").append(t.substring(t.length() - 4));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    /**
     * Alias for parseJsonObject for convenient deserialization.
     */
    public static Map<String, Object> fromJson(String json) {
        return parseJsonObject(json);
    }

    /**
     * Parses a flat or nested JSON object string into a Map<String, Object>.
     */
    public static Map<String, Object> parseJsonObject(String json) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (json == null) return result;
        String trimmed = json.trim();
        if (trimmed.isEmpty() || !trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            return result;
        }

        trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        if (trimmed.isEmpty()) return result;

        int i = 0;
        int len = trimmed.length();

        while (i < len) {
            // Skip whitespace
            while (i < len && Character.isWhitespace(trimmed.charAt(i))) i++;
            if (i >= len) break;

            // Expect key starting with "
            if (trimmed.charAt(i) != '"') break;
            i++; // skip opening quote
            StringBuilder keyBuilder = new StringBuilder();
            while (i < len && trimmed.charAt(i) != '"') {
                if (trimmed.charAt(i) == '\\' && i + 1 < len) {
                    i++;
                }
                keyBuilder.append(trimmed.charAt(i));
                i++;
            }
            if (i < len) i++; // skip closing quote
            String key = keyBuilder.toString();

            // Skip whitespace until ':'
            while (i < len && Character.isWhitespace(trimmed.charAt(i))) i++;
            if (i < len && trimmed.charAt(i) == ':') i++;
            while (i < len && Character.isWhitespace(trimmed.charAt(i))) i++;

            // Parse value
            if (i >= len) break;
            char firstValChar = trimmed.charAt(i);

            if (firstValChar == '"') {
                i++; // skip quote
                StringBuilder valBuilder = new StringBuilder();
                while (i < len && trimmed.charAt(i) != '"') {
                    if (trimmed.charAt(i) == '\\' && i + 1 < len) {
                        i++;
                    }
                    valBuilder.append(trimmed.charAt(i));
                    i++;
                }
                if (i < len) i++;
                result.put(key, valBuilder.toString());
            } else if (firstValChar == '{') {
                int open = 1;
                int start = i;
                i++;
                while (i < len && open > 0) {
                    if (trimmed.charAt(i) == '{') open++;
                    else if (trimmed.charAt(i) == '}') open--;
                    i++;
                }
                String subJson = trimmed.substring(start, i);
                result.put(key, parseJsonObject(subJson));
            } else if (firstValChar == '[') {
                int open = 1;
                int start = i;
                i++;
                while (i < len && open > 0) {
                    if (trimmed.charAt(i) == '[') open++;
                    else if (trimmed.charAt(i) == ']') open--;
                    i++;
                }
                result.put(key, trimmed.substring(start, i));
            } else {
                // Number or boolean or null
                StringBuilder valBuilder = new StringBuilder();
                while (i < len && trimmed.charAt(i) != ',' && trimmed.charAt(i) != '}' && !Character.isWhitespace(trimmed.charAt(i))) {
                    valBuilder.append(trimmed.charAt(i));
                    i++;
                }
                String raw = valBuilder.toString();
                if ("true".equalsIgnoreCase(raw)) {
                    result.put(key, Boolean.TRUE);
                } else if ("false".equalsIgnoreCase(raw)) {
                    result.put(key, Boolean.FALSE);
                } else if ("null".equalsIgnoreCase(raw)) {
                    result.put(key, null);
                } else {
                    try {
                        if (raw.contains(".")) {
                            result.put(key, new BigDecimal(raw));
                        } else {
                            result.put(key, Long.parseLong(raw));
                        }
                    } catch (Exception ex) {
                        result.put(key, raw);
                    }
                }
            }

            // Skip whitespace and optional comma
            while (i < len && (Character.isWhitespace(trimmed.charAt(i)) || trimmed.charAt(i) == ',')) {
                i++;
            }
        }

        return result;
    }

    /**
     * Builds a standardized JSON API response map.
     */
    public static Map<String, Object> createSuccessResponse(String message, Object data) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("success", true);
        map.put("message", message);
        if (data != null) {
            map.put("data", data);
        }
        return map;
    }

    /**
     * Builds a standardized JSON API error response map.
     */
    public static Map<String, Object> createErrorResponse(String error, int statusCode) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("success", false);
        map.put("error", error);
        map.put("status", statusCode);
        return map;
    }
}

