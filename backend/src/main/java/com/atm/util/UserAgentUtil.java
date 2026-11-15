package com.atm.util;

/**
 * Utility for extracting user-friendly browser and operating system / device
 * representations from standard HTTP User-Agent headers.
 */
public final class UserAgentUtil {

    private UserAgentUtil() {}

    public static String parseBrowser(String ua) {
        if (ua == null || ua.trim().isEmpty()) {
            return "Web Browser";
        }
        String u = ua.toLowerCase();
        if (u.contains("edg/")) return "Microsoft Edge";
        if (u.contains("opr/") || u.contains("opera/")) return "Opera";
        if (u.contains("chrome/") && !u.contains("edg/") && !u.contains("opr/")) return "Chrome";
        if (u.contains("safari/") && !u.contains("chrome/") && !u.contains("android")) return "Safari";
        if (u.contains("firefox/")) return "Firefox";
        if (u.contains("curl/")) return "cURL CLI";
        if (u.contains("postman")) return "Postman";
        return "Web Browser";
    }

    public static String parseDevice(String ua) {
        if (ua == null || ua.trim().isEmpty()) {
            return "Standard Device";
        }
        String u = ua.toLowerCase();
        if (u.contains("iphone")) return "iPhone";
        if (u.contains("ipad")) return "iPad";
        if (u.contains("android")) return "Android Device";
        if (u.contains("macintosh") || u.contains("mac os x")) return "macOS";
        if (u.contains("windows")) return "Windows";
        if (u.contains("linux")) return "Linux";
        return "Desktop Device";
    }

    public static String parseClientLabel(String ua) {
        return parseBrowser(ua) + " on " + parseDevice(ua);
    }

    public static String extractClientIp(com.sun.net.httpserver.HttpExchange exchange) {
        if (exchange == null) return "127.0.0.1";
        String forwarded = exchange.getRequestHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.trim().isEmpty()) {
            String[] parts = forwarded.split(",");
            return parts[0].trim();
        }
        try {
            if (exchange.getRemoteAddress() != null && exchange.getRemoteAddress().getAddress() != null) {
                return exchange.getRemoteAddress().getAddress().getHostAddress();
            }
        } catch (Exception ignored) {}
        return "127.0.0.1";
    }
}

