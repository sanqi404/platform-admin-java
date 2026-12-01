package com.platform.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.platform.admin.common.BizException;
import com.platform.admin.common.RequestUtil;
import com.platform.admin.config.AppProperties;
import com.platform.admin.dto.AuthDtos;
import com.platform.admin.dto.MenuDtos;
import com.platform.admin.entity.Tenant;
import com.platform.admin.entity.User;
import com.platform.admin.mapper.TenantMapper;
import com.platform.admin.mapper.UserMapper;
import com.platform.admin.security.JwtService;
import com.platform.admin.security.LoginUser;
import com.platform.admin.security.PasswordService;
import com.platform.admin.security.TokenStore;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 认证：登录 / 刷新 / 登出 / 当前用户档案 / 改密。
 * 登录、刷新、登出与修改密码，含状态码（400/401/403/423）与提示文案。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final TenantMapper tenantMapper;
    private final UserMapper userMapper;
    private final PasswordService passwordService;
    private final JwtService jwtService;
    private final TokenStore tokenStore;
    private final PermissionService permissionService;
    private final MenuService menuService;
    private final LogService logService;
    private final UserService userService;
    private final AppProperties props;

    // ---------------- 登录 ----------------

    public AuthDtos.TokenOut login(AuthDtos.LoginIn in, RequestUtil.ClientInfo info) {
        String tenantCode = in.getTenantCode() == null ? props.getInitTenantCode() : in.getTenantCode();

        Tenant tenant = tenantMapper.selectOne(new QueryWrapper<Tenant>()
                .eq("code", tenantCode).last("LIMIT 1"));
        if (tenant == null || tenant.getStatus() == null || tenant.getStatus() != 1) {
            logService.recordLogin(0L, null, in.getUsername(), "login", 0, "租户不存在或已停用", info);
            throw BizException.badRequest("租户不存在或已停用");
        }
        if (tenant.getExpireAt() != null && tenant.getExpireAt().isBefore(LocalDateTime.now())) {
            logService.recordLogin(tenant.getId(), null, in.getUsername(), "login", 0, "租户已到期", info);
            throw BizException.badRequest("租户已到期，请联系平台管理员续期");
        }

        User user = userMapper.selectOne(new QueryWrapper<User>()
                .eq("tenant_id", tenant.getId()).eq("username", in.getUsername()).last("LIMIT 1"));
        if (user == null) {
            logService.recordLogin(tenant.getId(), null, in.getUsername(), "login", 0, "用户名不存在", info);
            throw BizException.badRequest("用户名或密码错误");
        }

        LocalDateTime now = LocalDateTime.now();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            long left = (java.time.Duration.between(now, user.getLockedUntil()).getSeconds() / 60) + 1;
            logService.recordLogin(tenant.getId(), user.getId(), user.getUsername(), "login", 0,
                    "账号锁定中，剩余 " + left + " 分钟", info);
            throw BizException.locked("账号已锁定，请 " + left + " 分钟后重试");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            logService.recordLogin(tenant.getId(), user.getId(), user.getUsername(), "login", 0, "账号已停用", info);
            throw BizException.forbidden("账号已停用，请联系管理员");
        }

        if (!passwordService.verify(in.getPassword(), user.getPasswordHash())) {
            int fails = (user.getLoginFailCount() == null ? 0 : user.getLoginFailCount()) + 1;
            if (fails >= props.getLoginMaxFail()) {
                userMapper.update(null, new UpdateWrapper<User>().eq("id", user.getId())
                        .set("login_fail_count", 0)
                        .set("locked_until", now.plusMinutes(props.getLoginLockMinutes())));
                logService.recordLogin(tenant.getId(), user.getId(), user.getUsername(), "login", 0,
                        "密码错误次数过多，锁定 " + props.getLoginLockMinutes() + " 分钟", info);
                throw BizException.locked("密码错误次数过多，账号锁定 " + props.getLoginLockMinutes() + " 分钟");
            }
            userMapper.update(null, new UpdateWrapper<User>().eq("id", user.getId())
                    .set("login_fail_count", fails));
            int remain = props.getLoginMaxFail() - fails;
            logService.recordLogin(tenant.getId(), user.getId(), user.getUsername(), "login", 0,
                    "密码错误，还可尝试 " + remain + " 次", info);
            throw BizException.badRequest("用户名或密码错误，还可尝试 " + remain + " 次");
        }

        // 登录成功：清零计数、解除锁定、记录来源
        userMapper.update(null, new UpdateWrapper<User>().eq("id", user.getId())
                .set("login_fail_count", 0)
                .set("locked_until", null)
                .set("last_login_at", now)
                .set("last_login_ip", info == null ? null : info.getIp()));

        logService.recordLogin(tenant.getId(), user.getId(), user.getUsername(), "login", 1, null, info);

        // sid 标识一次登录会话：登出/改密时按 sid 一次性废掉该会话的 access + refresh
        String sid = UUID.randomUUID().toString().replace("-", "");
        AuthDtos.TokenOut out = new AuthDtos.TokenOut();
        out.setAccessToken(jwtService.createAccessToken(String.valueOf(user.getId()), tenant.getId(), sid));
        out.setRefreshToken(jwtService.createRefreshToken(String.valueOf(user.getId()), tenant.getId(), sid));
        out.setTokenType("Bearer");
        out.setExpiresIn(props.getAccessTokenExpireMinutes() * 60);
        return out;
    }

    // ---------------- 刷新 ----------------

    public AuthDtos.TokenOut refresh(AuthDtos.RefreshIn in) {
        Claims claims;
        try {
            claims = jwtService.decode(in.getRefreshToken(), JwtService.TYPE_REFRESH);
        } catch (Exception e) {
            throw BizException.unauthorized("刷新令牌无效或已过期");
        }
        String sid = jwtService.sidOf(claims);
        if (tokenStore.isSessionRevoked(sid)) {
            throw BizException.unauthorized("会话已失效，请重新登录");
        }
        String jti = jwtService.jtiOf(claims);
        if (tokenStore.isRevoked(jti)) {
            throw BizException.unauthorized("刷新令牌已使用或已失效，请重新登录");
        }

        long userId = jwtService.userIdOf(claims);
        long tenantId = jwtService.tenantIdOf(claims);
        User user = userMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1
                || user.getTenantId() == null || user.getTenantId() != tenantId) {
            throw BizException.unauthorized("账号状态异常，请重新登录");
        }

        // 轮换：旧 refresh token 立即作废，防止被重放
        tokenStore.revokeToken(jti, jwtService.remainingSeconds(claims));
        String newSid = (sid == null || sid.isEmpty())
                ? UUID.randomUUID().toString().replace("-", "") : sid;

        AuthDtos.TokenOut out = new AuthDtos.TokenOut();
        out.setAccessToken(jwtService.createAccessToken(String.valueOf(userId), tenantId, newSid));
        out.setRefreshToken(jwtService.createRefreshToken(String.valueOf(userId), tenantId, newSid));
        out.setTokenType("Bearer");
        out.setExpiresIn(props.getAccessTokenExpireMinutes() * 60);
        return out;
    }

    // ---------------- 登出 ----------------

    public void logout(LoginUser current, String rawToken, RequestUtil.ClientInfo info) {
        permissionService.evictUser(current.getUserId());
        if (rawToken != null && !rawToken.isBlank()) {
            try {
                Claims claims = jwtService.decode(rawToken, JwtService.TYPE_ACCESS);
                tokenStore.revokeToken(jwtService.jtiOf(claims), jwtService.remainingSeconds(claims));
                tokenStore.revokeSession(jwtService.sidOf(claims));
            } catch (Exception ignored) {
                // 已过期/非法 token 不用处理
            }
        }
        logService.recordLogin(current.getTenantId(), current.getUserId(), current.getUsername(),
                "logout", 1, null, info);
    }

    // ---------------- 当前用户档案 ----------------

    public AuthDtos.ProfileOut profile(LoginUser current) {
        User user = userMapper.selectById(current.getUserId());
        if (user == null) {
            throw BizException.unauthorized("用户不存在");
        }
        PermissionService.Payload payload = permissionService.get(user.getTenantId(), user.getId());

        AuthDtos.ProfileOut out = new AuthDtos.ProfileOut();
        out.setUser(userService.toOut(user));
        Tenant tenant = tenantMapper.selectById(user.getTenantId());
        if (tenant != null) {
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("id", tenant.getId());
            t.put("code", tenant.getCode());
            t.put("name", tenant.getName());
            out.setTenant(t);
        }
        out.setRoles(payload.getRoles());
        out.setPermissions(new ArrayList<>(payload.getPermissions()));
        List<MenuDtos.MenuOut> tree = menuService.buildTree(payload.getMenus(), true);
        out.setMenus(tree);
        out.setDataScope(payload.getDataScope());
        return out;
    }

    // ---------------- 修改本人密码 ----------------

    public void changePassword(LoginUser current, AuthDtos.ChangePasswordIn in, String rawToken) {
        User user = userMapper.selectById(current.getUserId());
        if (user == null) {
            throw BizException.unauthorized("用户不存在");
        }
        if (!passwordService.verify(in.getOldPassword(), user.getPasswordHash())) {
            throw BizException.badRequest("原密码不正确");
        }
        String err = passwordService.validateStrength(in.getNewPassword());
        if (err != null) {
            throw BizException.badRequest(err);
        }
        if (in.getOldPassword() != null && in.getOldPassword().equals(in.getNewPassword())) {
            throw BizException.badRequest("新密码不能与原密码相同");
        }
        User upd = new User();
        upd.setId(user.getId());
        upd.setPasswordHash(passwordService.hash(in.getNewPassword()));
        userMapper.updateById(upd);
        permissionService.evictUser(user.getId());
        revokeSessionOf(rawToken);
    }

    private void revokeSessionOf(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        try {
            Claims claims = jwtService.decode(rawToken, JwtService.TYPE_ACCESS);
            tokenStore.revokeToken(jwtService.jtiOf(claims), jwtService.remainingSeconds(claims));
            tokenStore.revokeSession(jwtService.sidOf(claims));
        } catch (Exception ignored) {
            // 已过期则不用撤销
        }
    }
}
