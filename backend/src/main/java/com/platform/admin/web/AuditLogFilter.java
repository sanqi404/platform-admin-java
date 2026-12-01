package com.platform.admin.web;

import com.platform.admin.common.AuditUtil;
import com.platform.admin.common.RequestUtil;
import com.platform.admin.config.AppProperties;
import com.platform.admin.security.AuthInterceptor;
import com.platform.admin.security.LoginUser;
import com.platform.admin.service.LogService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.io.IOException;
import java.util.Set;

/**
 * 请求审计：记录写操作（POST/PUT/PATCH/DELETE）与含 export 的 GET。
 * 登录、刷新、登出三个接口的登录日志由 AuthService 写入，过滤器不重复记录。
 */
@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 100)
@RequiredArgsConstructor
public class AuditLogFilter extends OncePerRequestFilter {

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final LogService logService;
    private final AppProperties props;

    private String skip(String tail) {
        String prefix = props.getApiPrefix() == null ? "/api/v1" : props.getApiPrefix();
        return prefix + tail;
    }

    private boolean shouldLog(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path == null) {
            return false;
        }
        if (path.equals(skip("/auth/login")) || path.equals(skip("/auth/logout"))
                || path.equals(skip("/auth/refresh"))) {
            return false;
        }
        if (path.startsWith("/health")) {
            return false;
        }
        String method = request.getMethod() == null ? "" : request.getMethod().toUpperCase();
        if (WRITE_METHODS.contains(method)) {
            return true;
        }
        return "GET".equals(method) && path.toLowerCase().contains("export");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!shouldLog(request)) {
            chain.doFilter(request, response);
            return;
        }
        long started = System.currentTimeMillis();
        ContentCachingRequestWrapper wrapped = new ContentCachingRequestWrapper(request, 8192);
        Throwable error = null;
        try {
            chain.doFilter(wrapped, response);
        } catch (ServletException | IOException | RuntimeException e) {
            error = e;
            throw e;
        } finally {
            try {
                record(wrapped, response, System.currentTimeMillis() - started, error);
            } catch (Exception e) {
                log.debug("操作日志写入失败: {}", e.getMessage());
            }
        }
    }

    private void record(ContentCachingRequestWrapper request, HttpServletResponse response,
                        long durationMs, Throwable error) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        String query = request.getQueryString();
        String body = new String(request.getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8);

        LoginUser current = (LoginUser) request.getAttribute(AuthInterceptor.CURRENT_USER_ATTR);
        if (current == null) {
            return;
        }
        String module = AuditUtil.resolveModule(path);
        String[] action = AuditUtil.resolveAction(method, path);
        String label = AuditUtil.composeActionLabel(module, action[1]);
        String target = AuditUtil.resolveTarget(path);
        int status = response.getStatus();
        String errorMsg = error == null ? null : String.valueOf(error.getMessage());

        logService.recordOperation(current.getTenantId(), current.getUserId(), current.getUsername(),
                module, action[0], label, method, path, query, target,
                AuditUtil.maskParams(body), status, status < 400, errorMsg, durationMs,
                RequestUtil.parse(request));
    }
}
