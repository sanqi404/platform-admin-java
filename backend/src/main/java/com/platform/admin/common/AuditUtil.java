package com.platform.admin.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 操作日志文案推断与参数脱敏。 */
public final class AuditUtil {

    private AuditUtil() {
    }

    private static final ObjectMapper OM = new ObjectMapper();
    private static final String MASK = "******";
    private static final int MAX_PARAM_LEN = 4000;

    private static final Set<String> SENSITIVE = new LinkedHashSet<>(List.of(
            "password", "old_password", "new_password", "password_hash", "pwd", "passwd",
            "secret", "token", "access_token", "refresh_token", "api_key", "apikey",
            "private_key", "credential", "authorization"));

    private static final Map<String, String> MODULE_MAP = new LinkedHashMap<>();
    private static final Map<String, String> RESOURCE_MAP = new LinkedHashMap<>();
    private static final Map<String, String> MODULE_TO_RESOURCE = new LinkedHashMap<>();

    static {
        MODULE_MAP.put("auth", "认证");
        MODULE_MAP.put("users", "用户管理");
        MODULE_MAP.put("roles", "角色权限");
        MODULE_MAP.put("menus", "菜单管理");
        MODULE_MAP.put("permissions", "权限点");
        MODULE_MAP.put("tenants", "租户管理");
        MODULE_MAP.put("logs", "日志审计");
        MODULE_MAP.put("depts", "部门管理");

        RESOURCE_MAP.put("users", "用户");
        RESOURCE_MAP.put("roles", "角色");
        RESOURCE_MAP.put("menus", "菜单");
        RESOURCE_MAP.put("tenants", "租户");
        RESOURCE_MAP.put("depts", "部门");
        RESOURCE_MAP.put("logs", "日志");
        RESOURCE_MAP.put("permissions", "权限");
        RESOURCE_MAP.put("auth", "账号");

        for (Map.Entry<String, String> e : MODULE_MAP.entrySet()) {
            MODULE_TO_RESOURCE.put(e.getValue(), RESOURCE_MAP.getOrDefault(e.getKey(), e.getValue()));
        }
    }

    /** (method, 路径关键字) → (动作码, 中文动作)，顺序敏感 */
    private static final List<String[]> ACTION_RULES = List.of(
            new String[]{"POST", "login", "login", "登录"},
            new String[]{"POST", "logout", "logout", "退出登录"},
            new String[]{"POST", "refresh", "refresh", "刷新令牌"},
            new String[]{"PUT", "/password", "reset_password", "重置密码"},
            new String[]{"POST", "/password", "reset_password", "重置密码"},
            new String[]{"PUT", "/grants", "grant", "分配权限"},
            new String[]{"PUT", "/roles", "assign_role", "分配角色"},
            new String[]{"GET", "export", "export", "导出数据"},
            new String[]{"POST", "export", "export", "导出数据"},
            new String[]{"POST", "", "create", "新增"},
            new String[]{"PUT", "", "update", "更新"},
            new String[]{"PATCH", "", "update", "更新"},
            new String[]{"DELETE", "", "delete", "删除"});

    /** 返回 [动作码, 中文动作] */
    public static String[] resolveAction(String method, String path) {
        String m = method == null ? "" : method.toUpperCase();
        String lower = path == null ? "" : path.toLowerCase();
        for (String[] rule : ACTION_RULES) {
            if (!rule[0].equals(m)) {
                continue;
            }
            if (rule[1].isEmpty() || lower.contains(rule[1])) {
                return new String[]{rule[2], rule[3]};
            }
        }
        return new String[]{"other", "访问"};
    }

    private static List<String> segments(String path) {
        List<String> parts = new ArrayList<>();
        if (path == null) {
            return parts;
        }
        for (String p : path.split("/")) {
            if (!p.isEmpty() && !"api".equals(p) && !"v1".equals(p)) {
                parts.add(p);
            }
        }
        return parts;
    }

    public static String resolveModule(String path) {
        List<String> parts = segments(path);
        if (parts.isEmpty()) {
            return "系统";
        }
        return MODULE_MAP.getOrDefault(parts.get(0), parts.get(0));
    }

    public static String resolveTarget(String path) {
        List<String> parts = segments(path);
        if (parts.isEmpty()) {
            return "";
        }
        String resource = parts.get(0);
        String target = RESOURCE_MAP.getOrDefault(resource, resource);
        String firstNum = null;
        String lastSub = null;
        for (int i = 1; i < parts.size(); i++) {
            String p = parts.get(i);
            if (p.chars().allMatch(Character::isDigit)) {
                if (firstNum == null) {
                    firstNum = p;
                }
            } else {
                lastSub = p;
            }
        }
        if (firstNum != null) {
            target = target + " #" + firstNum;
        }
        if (lastSub != null) {
            if (Set.of("password", "grants", "tree", "refresh", "logout").contains(lastSub)) {
                target = target + "." + lastSub;
            } else {
                target = target + "/" + lastSub;
            }
        }
        return target.length() > 255 ? target.substring(0, 255) : target;
    }

    public static String composeActionLabel(String module, String actionLabel) {
        String noun = MODULE_TO_RESOURCE.getOrDefault(module, module);
        switch (actionLabel) {
            case "登录":
            case "退出登录":
            case "刷新令牌":
                return actionLabel;
            case "访问":
                return "访问" + module;
            case "分配权限":
                return "分配权限给" + noun;
            case "分配角色":
                return "分配角色给" + noun;
            case "重置密码":
                return "重置" + noun + "密码";
            default:
                return actionLabel + noun;
        }
    }

    private static JsonNode maskNode(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isObject()) {
            ObjectNode out = OM.createObjectNode();
            node.fields().forEachRemaining(e -> {
                if (SENSITIVE.contains(e.getKey().toLowerCase())) {
                    out.put(e.getKey(), MASK);
                } else {
                    out.set(e.getKey(), maskNode(e.getValue()));
                }
            });
            return out;
        }
        if (node.isArray()) {
            ArrayNode out = OM.createArrayNode();
            for (JsonNode item : node) {
                out.add(maskNode(item));
            }
            return out;
        }
        return node;
    }

    public static String maskParams(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return null;
        }
        String dumped;
        try {
            dumped = OM.writeValueAsString(maskNode(OM.readTree(text)));
        } catch (Exception e) {
            dumped = text;
        }
        return dumped.length() > MAX_PARAM_LEN ? dumped.substring(0, MAX_PARAM_LEN) + "...(已截断)" : dumped;
    }
}
