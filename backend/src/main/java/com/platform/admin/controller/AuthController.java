package com.platform.admin.controller;

import com.platform.admin.common.ApiResponse;
import com.platform.admin.common.RequestUtil;
import com.platform.admin.dto.AuthDtos;
import com.platform.admin.security.AuthInterceptor;
import com.platform.admin.security.LoginContext;
import com.platform.admin.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 认证接口：登录、刷新、登出、当前用户、修改密码。 */
@RestController
@RequestMapping("${app.api-prefix}/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ApiResponse<AuthDtos.TokenOut> login(@RequestBody AuthDtos.LoginIn in, HttpServletRequest request) {
        return ApiResponse.ok(authService.login(in, RequestUtil.parse(request)));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthDtos.TokenOut> refresh(@RequestBody AuthDtos.RefreshIn in) {
        return ApiResponse.ok(authService.refresh(in));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request) {
        authService.logout(LoginContext.require(), rawToken(request), RequestUtil.parse(request));
        return ApiResponse.okMsg("已退出登录");
    }

    @GetMapping("/profile")
    public ApiResponse<AuthDtos.ProfileOut> profile() {
        return ApiResponse.ok(authService.profile(LoginContext.require()));
    }

    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@RequestBody AuthDtos.ChangePasswordIn in, HttpServletRequest request) {
        authService.changePassword(LoginContext.require(), in, rawToken(request));
        return ApiResponse.okMsg("密码已修改，请重新登录");
    }

    private String rawToken(HttpServletRequest request) {
        Object token = request.getAttribute(AuthInterceptor.RAW_TOKEN_ATTR);
        return token == null ? null : token.toString();
    }
}
