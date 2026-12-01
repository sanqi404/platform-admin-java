package com.platform.admin.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.platform.admin.common.ApiResponse;
import com.platform.admin.common.RequirePerm;
import com.platform.admin.dto.MenuDtos;
import com.platform.admin.entity.Permission;
import com.platform.admin.mapper.PermissionMapper;
import com.platform.admin.security.LoginContext;
import com.platform.admin.service.MenuService;
import com.platform.admin.service.PermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 菜单与权限点。 */
@RestController
@RequestMapping("${app.api-prefix}")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;
    private final PermissionService permissionService;
    private final PermissionMapper permissionMapper;

    @GetMapping("/permissions")
    @RequirePerm({"system:role:list", "system:role:grant"})
    public ApiResponse<List<MenuDtos.PermissionOut>> permissions() {
        List<Permission> rows = permissionMapper.selectList(new QueryWrapper<Permission>()
                .orderByAsc("sort").orderByAsc("id"));
        List<MenuDtos.PermissionOut> out = new ArrayList<>();
        for (Permission p : rows) {
            MenuDtos.PermissionOut o = new MenuDtos.PermissionOut();
            o.setId(p.getId());
            o.setCode(p.getCode());
            o.setName(p.getName());
            o.setModule(p.getModule());
            o.setGroup(p.getGroup());
            o.setSort(p.getSort() == null ? 0 : p.getSort());
            out.add(o);
        }
        return ApiResponse.ok(out);
    }

    @GetMapping("/menus/tree")
    @RequirePerm({"system:menu:list", "system:role:grant"})
    public ApiResponse<List<MenuDtos.MenuOut>> tree() {
        return ApiResponse.ok(menuService.buildAdminTree());
    }

    @GetMapping("/menus")
    @RequirePerm({"system:menu:list", "system:role:grant"})
    public ApiResponse<List<Map<String, Object>>> flat() {
        return ApiResponse.ok(menuService.flatWithStatus());
    }

    @PostMapping("/menus")
    @RequirePerm("system:menu:create")
    public ApiResponse<Map<String, Object>> create(@RequestBody MenuDtos.MenuCreate in) {
        Long id = menuService.create(in);
        permissionService.evictTenant(LoginContext.require().getTenantId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", id);
        return ApiResponse.ok(data);
    }

    @PutMapping("/menus/{menu_id}")
    @RequirePerm("system:menu:update")
    public ApiResponse<Void> update(@PathVariable("menu_id") Long menuId,
                                    @RequestBody MenuDtos.MenuCreate in) {
        menuService.update(menuId, in);
        permissionService.evictTenant(LoginContext.require().getTenantId());
        return ApiResponse.okMsg("已保存");
    }

    @DeleteMapping("/menus/{menu_id}")
    @RequirePerm("system:menu:delete")
    public ApiResponse<Void> delete(@PathVariable("menu_id") Long menuId) {
        menuService.delete(menuId);
        permissionService.evictTenant(LoginContext.require().getTenantId());
        return ApiResponse.okMsg("已删除");
    }
}
