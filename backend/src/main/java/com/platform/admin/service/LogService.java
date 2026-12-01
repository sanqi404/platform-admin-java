package com.platform.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.admin.common.BizException;
import com.platform.admin.common.PageQuery;
import com.platform.admin.common.PageResult;
import com.platform.admin.common.RequestUtil;
import com.platform.admin.dto.LogDtos;
import com.platform.admin.entity.LoginLog;
import com.platform.admin.entity.OperationLog;
import com.platform.admin.mapper.LoginLogMapper;
import com.platform.admin.mapper.OperationLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 登录日志 / 操作日志的写入、分页查询、清理。
 * 操作日志的参数需脱敏：password / secret / token 等键一律替换为 ***。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LogService {

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "old_password", "new_password", "password_hash",
            "secret", "secret_key", "token", "access_token", "refresh_token", "api_key");

    private static final int MAX_TEXT = 2000;

    private static final org.slf4j.Logger LOGGER =
            org.slf4j.LoggerFactory.getLogger(LogService.class);

    private final LoginLogMapper loginLogMapper;
    private final OperationLogMapper operationLogMapper;
    private final ObjectMapper objectMapper;

    // ---------------- 写入 ----------------

    public void recordLogin(Long tenantId, Long userId, String username, String loginType,
                            int status, String failReason, RequestUtil.ClientInfo info) {
        LoginLog log = new LoginLog();
        log.setTenantId(tenantId);
        log.setUserId(userId);
        log.setUsername(username);
        log.setLoginType(loginType);
        log.setStatus(status);
        log.setFailReason(failReason);
        log.setIp(info == null ? "" : info.getIp());
        log.setIpRegion("");
        log.setUserAgent(info == null ? "" : info.getUserAgent());
        log.setOs(info == null ? "" : info.getOs());
        log.setBrowser(info == null ? "" : info.getBrowser());
        log.setDevice(info == null ? "" : info.getDevice());
        log.setLoginAt(LocalDateTime.now());
        try {
            loginLogMapper.insert(log);
        } catch (Exception e) {
            LOGGER.warn("写登录日志失败: {}", e.getMessage());
        }
    }

    public void recordOperation(Long tenantId, Long userId, String username, String module,
                                String action, String actionLabel, String method, String path,
                                String query, String target, String params, int statusCode,
                                boolean success, String errorMsg, long durationMs,
                                RequestUtil.ClientInfo info) {
        OperationLog log = new OperationLog();
        log.setTenantId(tenantId);
        log.setUserId(userId);
        log.setUsername(username);
        log.setModule(module);
        log.setAction(action);
        log.setActionLabel(actionLabel);
        log.setMethod(method);
        log.setPath(path);
        log.setQuery(cut(query));
        log.setTarget(cut(target));
        log.setParams(maskParams(params));
        log.setStatusCode(statusCode);
        log.setSuccess(success);
        log.setErrorMsg(cut(errorMsg));
        log.setDurationMs((int) durationMs);
        log.setIp(info == null ? "" : info.getIp());
        log.setIpRegion("");
        log.setOs(info == null ? "" : info.getOs());
        log.setBrowser(info == null ? "" : info.getBrowser());
        log.setDevice(info == null ? "" : info.getDevice());
        log.setUserAgent(info == null ? "" : info.getUserAgent());
        log.setCreatedAt(LocalDateTime.now());
        try {
            operationLogMapper.insert(log);
        } catch (Exception e) {
            LOGGER.warn("写操作日志失败: {}", e.getMessage());
        }
    }

    /** JSON 参数脱敏；非 JSON 原文按 key=value 粗略处理 */
    public String maskParams(String params) {
        if (params == null || params.isBlank()) {
            return "";
        }
        String masked = params;
        try {
            Object node = objectMapper.readTree(params);
            maskNode(node);
            masked = objectMapper.writeValueAsString(node);
        } catch (Exception ignored) {
            for (String key : SENSITIVE_KEYS) {
                masked = masked.replaceAll("(?i)(\"" + key + "\"\\s*:\\s*)\"[^\"]*\"", "$1\"***\"");
            }
        }
        return cut(masked);
    }

    @SuppressWarnings("unchecked")
    private void maskNode(Object node) {
        if (node instanceof com.fasterxml.jackson.databind.node.ObjectNode obj) {
            List<String> names = new ArrayList<>();
            obj.fieldNames().forEachRemaining(names::add);
            for (String n : names) {
                if (SENSITIVE_KEYS.contains(n.toLowerCase())) {
                    obj.put(n, "***");
                } else {
                    maskNode(obj.get(n));
                }
            }
        } else if (node instanceof com.fasterxml.jackson.databind.node.ArrayNode arr) {
            for (int i = 0; i < arr.size(); i++) {
                maskNode(arr.get(i));
            }
        }
    }

    private String cut(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT);
    }

    // ---------------- 查询 ----------------

    public PageResult<LogDtos.LoginLogOut> pageLogin(PageQuery q, Long tenantId, Long userId,
                                                     String username, Integer status, String loginType,
                                                     String ip, LocalDateTime start, LocalDateTime end) {
        QueryWrapper<LoginLog> w = new QueryWrapper<>();
        if (tenantId != null) w.eq("tenant_id", tenantId);
        if (userId != null) w.eq("user_id", userId);
        if (username != null && !username.isBlank()) w.like("username", username);
        if (status != null) w.eq("status", status);
        if (loginType != null && !loginType.isBlank()) w.eq("login_type", loginType);
        if (ip != null && !ip.isBlank()) w.like("ip", ip);
        if (start != null) w.ge("login_at", start);
        if (end != null) w.le("login_at", end);
        w.orderByDesc("login_at").orderByDesc("id");
        Page<LoginLog> page = loginLogMapper.selectPage(new Page<>(Math.max(q.getPage(), 1), q.limit()), w);
        List<LogDtos.LoginLogOut> items = new ArrayList<>();
        for (LoginLog e : page.getRecords()) items.add(toLoginOut(e));
        return PageResult.of(page.getTotal(), items);
    }

    public PageResult<LogDtos.OperationLogOut> pageOperation(PageQuery q, Long tenantId, Long userId,
                                                             String username, String module, String action,
                                                             Boolean success, String keyword,
                                                             LocalDateTime start, LocalDateTime end) {
        QueryWrapper<OperationLog> w = new QueryWrapper<>();
        if (tenantId != null) w.eq("tenant_id", tenantId);
        if (userId != null) w.eq("user_id", userId);
        if (username != null && !username.isBlank()) w.like("username", username);
        if (module != null && !module.isBlank()) w.eq("module", module);
        if (action != null && !action.isBlank()) w.eq("action", action);
        if (success != null) w.eq("success", success);
        if (keyword != null && !keyword.isBlank()) {
            w.and(x -> x.like("path", keyword).or().like("target", keyword).or().like("action_label", keyword));
        }
        if (start != null) w.ge("created_at", start);
        if (end != null) w.le("created_at", end);
        w.orderByDesc("created_at").orderByDesc("id");
        Page<OperationLog> page = operationLogMapper.selectPage(new Page<>(Math.max(q.getPage(), 1), q.limit()), w);
        List<LogDtos.OperationLogOut> items = new ArrayList<>();
        for (OperationLog e : page.getRecords()) items.add(toOpOut(e));
        return PageResult.of(page.getTotal(), items);
    }

    public long cleanLogin(Long tenantId, LocalDateTime before) {
        if (before == null) {
            return 0L;
        }
        QueryWrapper<LoginLog> w = new QueryWrapper<LoginLog>().lt("login_at", before);
        if (tenantId != null) w.eq("tenant_id", tenantId);
        return loginLogMapper.delete(w);
    }

    public long cleanOperation(Long tenantId, LocalDateTime before) {
        if (before == null) {
            return 0L;
        }
        QueryWrapper<OperationLog> w = new QueryWrapper<OperationLog>().lt("created_at", before);
        if (tenantId != null) w.eq("tenant_id", tenantId);
        return operationLogMapper.delete(w);
    }

    /** 单条查询/删除均校验租户，避免越权读取他人日志 */
    public LogDtos.OperationLogOut getOperation(Long logId, Long tenantId) {
        OperationLog e = operationLogMapper.selectById(logId);
        if (e == null || (tenantId != null && !tenantId.equals(e.getTenantId()))) {
            throw BizException.notFound("日志不存在");
        }
        return toOpOut(e);
    }

    public void deleteLogin(Long logId, Long tenantId) {
        LoginLog e = loginLogMapper.selectById(logId);
        if (e == null || (tenantId != null && !tenantId.equals(e.getTenantId()))) {
            throw BizException.notFound("日志不存在");
        }
        loginLogMapper.deleteById(logId);
    }

    public void deleteOperation(Long logId, Long tenantId) {
        OperationLog e = operationLogMapper.selectById(logId);
        if (e == null || (tenantId != null && !tenantId.equals(e.getTenantId()))) {
            throw BizException.notFound("日志不存在");
        }
        operationLogMapper.deleteById(logId);
    }

    public LogDtos.LoginLogOut toLoginOut(LoginLog e) {
        LogDtos.LoginLogOut o = new LogDtos.LoginLogOut();
        o.setId(e.getId());
        o.setTenantId(e.getTenantId());
        o.setUserId(e.getUserId());
        o.setUsername(e.getUsername());
        o.setLoginType(e.getLoginType());
        o.setStatus(e.getStatus());
        o.setFailReason(e.getFailReason());
        o.setIp(e.getIp());
        o.setIpRegion(e.getIpRegion());
        o.setOs(e.getOs());
        o.setBrowser(e.getBrowser());
        o.setDevice(e.getDevice());
        o.setUserAgent(e.getUserAgent());
        o.setLoginAt(e.getLoginAt());
        return o;
    }

    public LogDtos.OperationLogOut toOpOut(OperationLog e) {
        LogDtos.OperationLogOut o = new LogDtos.OperationLogOut();
        o.setId(e.getId());
        o.setTenantId(e.getTenantId());
        o.setUserId(e.getUserId());
        o.setUsername(e.getUsername());
        o.setModule(e.getModule());
        o.setAction(e.getAction());
        o.setActionLabel(e.getActionLabel());
        o.setMethod(e.getMethod());
        o.setPath(e.getPath());
        o.setQuery(e.getQuery());
        o.setTarget(e.getTarget());
        o.setParams(e.getParams());
        o.setStatusCode(e.getStatusCode());
        o.setSuccess(e.getSuccess());
        o.setErrorMsg(e.getErrorMsg());
        o.setDurationMs(e.getDurationMs());
        o.setIp(e.getIp());
        o.setIpRegion(e.getIpRegion());
        o.setOs(e.getOs());
        o.setBrowser(e.getBrowser());
        o.setDevice(e.getDevice());
        o.setUserAgent(e.getUserAgent());
        o.setCreatedAt(e.getCreatedAt());
        return o;
    }
}
