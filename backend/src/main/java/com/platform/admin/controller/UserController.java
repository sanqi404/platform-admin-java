package com.platform.admin.controller;

import com.platform.admin.common.ApiResponse;
import com.platform.admin.common.PageQuery;
import com.platform.admin.common.PageResult;
import com.platform.admin.common.RequirePerm;
import com.platform.admin.dto.UserDtos;
import com.platform.admin.security.LoginContext;
import com.platform.admin.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 用户管理。 */
@RestController
@RequestMapping("${app.api-prefix}/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("")
    @RequirePerm("system:user:list")
    public ApiResponse<PageResult<UserDtos.UserOut>> list(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "page_size", defaultValue = "20") int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) Integer status) {
        PageQuery q = new PageQuery();
        q.setPage(page);
        q.setPageSize(pageSize);
        q.setKeyword(keyword);
        return ApiResponse.ok(userService.page(q, LoginContext.require(), status));
    }

    @PostMapping("")
    @RequirePerm("system:user:create")
    public ApiResponse<UserDtos.UserOut> create(@RequestBody UserDtos.UserCreate in) {
        return ApiResponse.ok(userService.create(in, LoginContext.require()));
    }

    @PutMapping("/{user_id}")
    @RequirePerm("system:user:update")
    public ApiResponse<UserDtos.UserOut> update(@PathVariable("user_id") Long userId,
                                                @RequestBody UserDtos.UserUpdate in) {
        return ApiResponse.ok(userService.update(userId, in, LoginContext.require()));
    }

    @DeleteMapping("/{user_id}")
    @RequirePerm("system:user:delete")
    public ApiResponse<Void> delete(@PathVariable("user_id") Long userId) {
        userService.delete(userId, LoginContext.require());
        return ApiResponse.okMsg("已删除");
    }

    @PutMapping("/{user_id}/password")
    @RequirePerm("system:user:resetPwd")
    public ApiResponse<Void> resetPassword(@PathVariable("user_id") Long userId,
                                           @RequestBody UserDtos.PasswordResetIn in) {
        userService.resetPassword(userId, in, LoginContext.require());
        return ApiResponse.okMsg("密码已重置");
    }
}
