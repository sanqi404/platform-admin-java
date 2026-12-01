package com.platform.admin.controller;

import com.platform.admin.common.ApiResponse;
import com.platform.admin.common.RequirePerm;
import com.platform.admin.dto.RoleDtos;
import com.platform.admin.security.LoginContext;
import com.platform.admin.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 角色与授权。 */
@RestController
@RequestMapping("${app.api-prefix}/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @GetMapping("")
    @RequirePerm("system:role:list")
    public ApiResponse<List<RoleDtos.RoleOut>> list() {
        return ApiResponse.ok(roleService.list(LoginContext.require()));
    }

    @PostMapping("")
    @RequirePerm("system:role:create")
    public ApiResponse<RoleDtos.RoleOut> create(@RequestBody RoleDtos.RoleCreate in) {
        return ApiResponse.ok(roleService.create(in, LoginContext.require()));
    }

    @PutMapping("/{role_id}")
    @RequirePerm("system:role:update")
    public ApiResponse<RoleDtos.RoleOut> update(@PathVariable("role_id") Long roleId,
                                                @RequestBody RoleDtos.RoleUpdate in) {
        return ApiResponse.ok(roleService.update(roleId, in, LoginContext.require()));
    }

    @DeleteMapping("/{role_id}")
    @RequirePerm("system:role:delete")
    public ApiResponse<Void> delete(@PathVariable("role_id") Long roleId) {
        roleService.delete(roleId, LoginContext.require());
        return ApiResponse.okMsg("已删除");
    }

    @GetMapping("/{role_id}/grants")
    @RequirePerm({"system:role:list", "system:role:grant"})
    public ApiResponse<Map<String, Object>> grants(@PathVariable("role_id") Long roleId) {
        return ApiResponse.ok(roleService.grants(roleId, LoginContext.require()));
    }

    @PutMapping("/{role_id}/grants")
    @RequirePerm("system:role:grant")
    public ApiResponse<Void> grant(@PathVariable("role_id") Long roleId,
                                   @RequestBody RoleDtos.RoleGrantIn in) {
        String msg = roleService.grant(roleId, in, LoginContext.require());
        return ApiResponse.okMsg(msg);
    }
}
