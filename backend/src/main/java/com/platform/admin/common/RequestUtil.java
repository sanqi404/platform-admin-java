package com.platform.admin.common;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;

import java.util.Locale;

/**
 * 请求元信息提取：IP / UA / OS / 浏览器 / 设备。
 * 客户端来源信息解析（IP、设备、浏览器、操作系统）。
 */
public final class RequestUtil {

    private RequestUtil() {
    }

    @Data
    public static class ClientInfo {
        private String ip = "";
        private String userAgent = "";
        private String os = "";
        private String browser = "";
        private String device = "";
    }

    public static ClientInfo parse(HttpServletRequest request) {
        ClientInfo info = new ClientInfo();
        if (request == null) {
            return info;
        }
        info.setIp(clientIp(request));
        String ua = request.getHeader("User-Agent");
        ua = ua == null ? "" : ua;
        info.setUserAgent(ua);
        info.setOs(parseOs(ua));
        info.setBrowser(parseBrowser(ua));
        info.setDevice(parseDevice(ua));
        return info;
    }

    public static String clientIp(HttpServletRequest request) {
        String[] headers = {"X-Forwarded-For", "X-Real-IP", "Proxy-Client-IP", "WL-Proxy-Client-IP"};
        for (String h : headers) {
            String v = request.getHeader(h);
            if (v != null && !v.isBlank() && !"unknown".equalsIgnoreCase(v)) {
                int comma = v.indexOf(',');
                return (comma > 0 ? v.substring(0, comma) : v).trim();
            }
        }
        String remote = request.getRemoteAddr();
        if (remote == null) {
            return "";
        }
        // IPv6 回环归一化为 IPv4 回环，避免前端展示不一致
        return "0:0:0:0:0:0:0:1".equals(remote) || "::1".equals(remote) ? "127.0.0.1" : remote;
    }

    private static String parseOs(String ua) {
        if (ua.isEmpty()) {
            return "未知";
        }
        String s = ua.toLowerCase(Locale.ROOT);
        if (s.contains("windows nt 10")) return "Windows 10/11";
        if (s.contains("windows")) return "Windows";
        if (s.contains("android")) return "Android";
        if (s.contains("iphone") || s.contains("ipad") || s.contains("ios")) return "iOS";
        if (s.contains("mac os x") || s.contains("macintosh")) return "macOS";
        if (s.contains("linux")) return "Linux";
        return "未知";
    }

    private static String parseBrowser(String ua) {
        if (ua.isEmpty()) {
            return "未知";
        }
        String s = ua.toLowerCase(Locale.ROOT);
        if (s.contains("edg/")) return "Edge";
        if (s.contains("opr/") || s.contains("opera")) return "Opera";
        if (s.contains("firefox")) return "Firefox";
        if (s.contains("chrome") || s.contains("crios")) return "Chrome";
        if (s.contains("safari")) return "Safari";
        if (s.contains("curl")) return "curl";
        if (s.contains("postman")) return "Postman";
        return "未知";
    }

    private static String parseDevice(String ua) {
        if (ua.isEmpty()) {
            return "未知";
        }
        String s = ua.toLowerCase(Locale.ROOT);
        if (s.contains("ipad") || s.contains("tablet")) return "平板";
        if (s.contains("mobile") || s.contains("iphone") || s.contains("android")) return "手机";
        return "桌面";
    }
}
