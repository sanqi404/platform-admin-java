package com.platform.admin.security;

import com.platform.admin.common.BizException;
import com.platform.admin.common.PlatformAdmin;
import com.platform.admin.common.RequirePerm;
import com.platform.admin.entity.User;
import com.platform.admin.mapper.UserMapper;
import com.platform.admin.service.PermissionService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.LinkedHashSet;

/**
 * 认证与授权拦截器：校验 token（401）→ 功能权限（403）→ 平台管理员（403）。
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    public static final String CURRENT_USER_ATTR = "currentUser";
    public static final String RAW_TOKEN_ATTR = "rawToken";

    private final JwtService jwtService;
    private final TokenStore tokenStore;
    private final UserMapper userMapper;
    private final PermissionService permissionService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        String token = extractToken(request);
        request.setAttribute(RAW_TOKEN_ATTR, token);

        Claims claims;
        try {
            claims = jwtService.decode(token, JwtService.TYPE_ACCESS);
        } catch (Exception e) {
            throw BizException.unauthorized("登录状态已过期，请重新登录");
        }
        if (tokenStore.isRevoked(jwtService.jtiOf(claims))) {
            throw BizException.unauthorized("登录状态已失效，请重新登录");
        }
        String sid = jwtService.sidOf(claims);
        if (tokenStore.isSessionRevoked(sid)) {
            throw BizException.unauthorized("会话已失效，请重新登录");
        }

        long userId = jwtService.userIdOf(claims);
        long tenantId = jwtService.tenantIdOf(claims);
        User user = userMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1
                || user.getTenantId() == null || user.getTenantId() != tenantId) {
            throw BizException.unauthorized("登录状态异常，请重新登录");
        }

        PermissionService.Payload payload = permissionService.get(tenantId, userId);
        LoginUser current = new LoginUser();
        current.setUserId(userId);
        current.setTenantId(tenantId);
        current.setUsername(user.getUsername());
        current.setSid(sid);
        current.setUser(user);
        current.setPermissions(new LinkedHashSet<>(payload.getPermissions()));
        current.setRoles(payload.getRoles());
        current.setDataScope(payload.getDataScope());
        LoginContext.set(current);
        request.setAttribute(CURRENT_USER_ATTR, current);

        RequirePerm requirePerm = method.getMethodAnnotation(RequirePerm.class);
        if (requirePerm == null) {
            requirePerm = method.getBeanType().getAnnotation(RequirePerm.class);
        }
        if (requirePerm != null) {
            if (!permissionService.hasPermission(payload.getPermissions(), Arrays.asList(requirePerm.value()))) {
                throw BizException.forbidden("无操作权限，需要：" + String.join(" 或 ", requirePerm.value()));
            }
        }
        if (method.hasMethodAnnotation(PlatformAdmin.class)
                || method.getBeanType().isAnnotationPresent(PlatformAdmin.class)) {
            if (!payload.getPermissions().contains(PermissionService.SUPER_PERM)) {
                throw BizException.forbidden("仅平台超级管理员可执行该操作");
            }
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        LoginContext.clear();
    }

    private String extractToken(HttpServletRequest request) {
        String raw = request.getHeader("authorization");
        if (raw == null) {
            raw = request.getHeader("Authorization");
        }
        raw = raw == null ? "" : raw.trim();
        if (raw.isEmpty()) {
            throw BizException.unauthorized("缺少认证信息");
        }
        String token = raw.toLowerCase().startsWith("bearer ") ? raw.substring(7).trim() : raw;
        if (token.isEmpty()) {
            throw BizException.unauthorized("缺少认证信息");
        }
        return token;
    }
}
