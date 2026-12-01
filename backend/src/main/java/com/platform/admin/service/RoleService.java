package com.platform.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.admin.common.BizException;
import com.platform.admin.dto.RoleDtos;
import com.platform.admin.entity.Menu;
import com.platform.admin.entity.Permission;
import com.platform.admin.entity.Role;
import com.platform.admin.mapper.MenuMapper;
import com.platform.admin.mapper.PermissionMapper;
import com.platform.admin.mapper.RoleMapper;
import com.platform.admin.security.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 角色管理与授权：
 * 权限点与菜单双向推导、缺父节点自动补祖先、全量权限短路。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoleService {

    private static final Set<Integer> SCOPES = Set.of(1, 2, 3, 4, 5);

    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;
    private final MenuMapper menuMapper;
    private final MenuService menuService;
    private final PermissionService permissionService;
    private final ObjectMapper objectMapper;

    public List<RoleDtos.RoleOut> list(LoginUser current) {
        List<RoleDtos.RoleOut> out = new ArrayList<>();
        for (Role r : roleMapper.selectList(new QueryWrapper<Role>()
                .eq("tenant_id", current.getTenantId())
                .orderByAsc("sort").orderByAsc("id"))) {
            out.add(toOut(r));
        }
        return out;
    }

    public RoleDtos.RoleOut create(RoleDtos.RoleCreate in, LoginUser current) {
        if (!SCOPES.contains(in.getDataScope())) {
            throw BizException.badRequest("数据范围取值必须为 1-5");
        }
        if (roleMapper.selectCount(new QueryWrapper<Role>()
                .eq("tenant_id", current.getTenantId()).eq("code", in.getCode())) > 0) {
            throw BizException.badRequest("角色标识已存在");
        }
        Role role = new Role();
        role.setTenantId(current.getTenantId());
        role.setCode(in.getCode());
        role.setName(in.getName());
        role.setDataScope(in.getDataScope());
        role.setCustomDeptIds(writeDeptIds(in.getCustomDeptIds()));
        role.setStatus(in.getStatus() == null ? 1 : in.getStatus());
        role.setIsSystem(Boolean.FALSE);
        role.setIsAllPerm(Boolean.TRUE.equals(in.getIsAllPerm()));
        role.setSort(in.getSort() == null ? 0 : in.getSort());
        role.setRemark(in.getRemark());
        roleMapper.insert(role);
        permissionService.evictTenant(current.getTenantId());
        return toOut(role);
    }

    public RoleDtos.RoleOut update(Long roleId, RoleDtos.RoleUpdate in, LoginUser current) {
        Role role = require(roleId, current.getTenantId());
        if (Boolean.TRUE.equals(role.getIsSystem()) && in.getStatus() != null && in.getStatus() == 0) {
            throw BizException.badRequest("内置角色不可停用");
        }
        UpdateWrapper<Role> w = new UpdateWrapper<Role>().eq("id", role.getId());
        boolean touched = false;
        if (in.getName() != null) { w.set("name", in.getName()); touched = true; }
        if (in.getDataScope() != null) { w.set("data_scope", in.getDataScope()); touched = true; }
        if (in.getCustomDeptIds() != null) { w.set("custom_dept_ids", writeDeptIds(in.getCustomDeptIds())); touched = true; }
        if (in.getStatus() != null) { w.set("status", in.getStatus()); touched = true; }
        if (in.getIsAllPerm() != null) { w.set("is_all_perm", in.getIsAllPerm()); touched = true; }
        if (in.getSort() != null) { w.set("sort", in.getSort()); touched = true; }
        if (in.getRemark() != null) { w.set("remark", in.getRemark()); touched = true; }
        if (touched) {
            roleMapper.update(null, w);
        }
        permissionService.evictTenant(current.getTenantId());
        return toOut(require(roleId, current.getTenantId()));
    }

    public void delete(Long roleId, LoginUser current) {
        Role role = require(roleId, current.getTenantId());
        if (Boolean.TRUE.equals(role.getIsSystem())) {
            throw BizException.badRequest("内置角色不可删除");
        }
        long users = roleMapper.countUsers(roleId);
        if (users > 0) {
            throw BizException.badRequest("该角色下仍有 " + users + " 个用户，请先解绑");
        }
        roleMapper.deleteRolePermissions(roleId);
        roleMapper.deleteRoleMenus(roleId);
        roleMapper.deleteById(roleId);
        permissionService.evictTenant(current.getTenantId());
    }

    public Map<String, Object> grants(Long roleId, LoginUser current) {
        Role role = require(roleId, current.getTenantId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("permission_ids", roleMapper.selectPermissionIds(roleId));
        data.put("menu_ids", roleMapper.selectMenuIds(roleId));
        data.put("data_scope", role.getDataScope());
        data.put("custom_dept_ids", readDeptIds(role.getCustomDeptIds()));
        data.put("is_all_perm", Boolean.TRUE.equals(role.getIsAllPerm()));
        return data;
    }

    public String grant(Long roleId, RoleDtos.RoleGrantIn in, LoginUser current) {
        Role role = require(roleId, current.getTenantId());

        if (Boolean.TRUE.equals(in.getIsAllPerm())) {
            roleMapper.update(null, new UpdateWrapper<Role>().eq("id", roleId)
                    .set("is_all_perm", Boolean.TRUE)
                    .set("data_scope", 1));
            roleMapper.deleteRolePermissions(roleId);
            roleMapper.deleteRoleMenus(roleId);
            permissionService.evictTenant(current.getTenantId());
            return "已授予全量权限，即刻生效";
        }

        if (in.getDataScope() != null && !SCOPES.contains(in.getDataScope())) {
            throw BizException.badRequest("数据范围取值必须为 1-5");
        }

        List<Long> permIds = in.getPermissionIds() == null ? List.of() : in.getPermissionIds();
        List<Long> menuIds = in.getMenuIds() == null ? List.of() : in.getMenuIds();
        List<Permission> perms = permIds.isEmpty() ? new ArrayList<>() : permissionMapper.selectList(
                new QueryWrapper<Permission>().in("id", permIds));
        List<Menu> menus = menuIds.isEmpty() ? new ArrayList<>() : menuMapper.selectList(
                new QueryWrapper<Menu>().in("id", menuIds));
        if (perms.size() != new LinkedHashSet<>(permIds).size()) {
            throw BizException.badRequest("包含无效权限点");
        }
        if (menus.size() != new LinkedHashSet<>(menuIds).size()) {
            throw BizException.badRequest("包含无效菜单");
        }

        // 权限点与菜单双向推导：给了权限点就补上对应菜单，反之补上权限点，杜绝"有权限却看不到入口"
        List<Menu> allMenus = menuService.listEnabled();
        List<Permission> allPerms = permissionMapper.selectList(null);
        Map<String, Menu> menuByCode = new HashMap<>();
        for (Menu m : allMenus) {
            if (m.getPermCode() != null && !m.getPermCode().isEmpty()) {
                menuByCode.putIfAbsent(m.getPermCode(), m);
            }
        }
        Map<String, Permission> permByCode = new HashMap<>();
        for (Permission p : allPerms) {
            if (p.getCode() != null) {
                permByCode.putIfAbsent(p.getCode(), p);
            }
        }
        Set<String> havePerm = new LinkedHashSet<>();
        for (Permission p : perms) {
            if (p.getCode() != null) {
                havePerm.add(p.getCode());
            }
        }
        Set<String> haveMenu = new LinkedHashSet<>();
        for (Menu m : menus) {
            if (m.getPermCode() != null && !m.getPermCode().isEmpty()) {
                haveMenu.add(m.getPermCode());
            }
        }
        Set<String> onlyPerm = new TreeSet<>(havePerm);
        onlyPerm.removeAll(haveMenu);
        for (String code : onlyPerm) {
            Menu extra = menuByCode.get(code);
            if (extra != null) {
                menus.add(extra);
            }
        }
        Set<String> onlyMenu = new TreeSet<>(haveMenu);
        onlyMenu.removeAll(havePerm);
        for (String code : onlyMenu) {
            Permission extra = permByCode.get(code);
            if (extra != null) {
                perms.add(extra);
            }
        }

        Map<Long, Permission> uniqPerms = new LinkedHashMap<>();
        for (Permission p : perms) {
            uniqPerms.put(p.getId(), p);
        }
        Map<Long, Menu> uniqMenus = new LinkedHashMap<>();
        for (Menu m : menus) {
            uniqMenus.put(m.getId(), m);
        }
        List<Menu> withAncestors = withAncestors(new ArrayList<>(uniqMenus.values()), allMenus);

        roleMapper.deleteRolePermissions(roleId);
        roleMapper.deleteRoleMenus(roleId);
        for (Long pid : uniqPerms.keySet()) {
            roleMapper.insertRolePermission(roleId, pid);
        }
        for (Menu m : withAncestors) {
            roleMapper.insertRoleMenu(roleId, m.getId());
        }
        UpdateWrapper<Role> w = new UpdateWrapper<Role>().eq("id", roleId).set("is_all_perm", Boolean.FALSE);
        if (in.getDataScope() != null) {
            w.set("data_scope", in.getDataScope());
        }
        roleMapper.update(null, w);
        permissionService.evictTenant(current.getTenantId());
        return "授权已生效";
    }

    /** 补齐上级目录：只授子菜单时若缺父节点，侧边栏不会渲染该分支 */
    private List<Menu> withAncestors(List<Menu> menus, List<Menu> allMenus) {
        Map<Long, Menu> byId = new HashMap<>();
        for (Menu m : allMenus) {
            byId.put(m.getId(), m);
        }
        Map<Long, Menu> keep = new LinkedHashMap<>();
        for (Menu m : menus) {
            keep.put(m.getId(), m);
        }
        for (Menu m : menus) {
            Long parent = m.getParentId();
            while (parent != null && parent != 0L && byId.containsKey(parent) && !keep.containsKey(parent)) {
                Menu p = byId.get(parent);
                keep.put(parent, p);
                parent = p.getParentId();
            }
        }
        List<Menu> out = new ArrayList<>(keep.values());
        out.sort(Comparator.comparing((Menu m) -> m.getSort() == null ? 0 : m.getSort())
                .thenComparing(m -> m.getId() == null ? 0L : m.getId()));
        return out;
    }

    public Role require(Long roleId, Long tenantId) {
        Role role = roleMapper.selectById(roleId);
        if (role == null || !tenantId.equals(role.getTenantId())) {
            throw BizException.notFound("角色不存在或不属于当前租户");
        }
        return role;
    }

    public RoleDtos.RoleOut toOut(Role r) {
        RoleDtos.RoleOut o = new RoleDtos.RoleOut();
        o.setId(r.getId());
        o.setTenantId(r.getTenantId());
        o.setCode(r.getCode());
        o.setName(r.getName());
        o.setDataScope(r.getDataScope() == null ? 1 : r.getDataScope());
        o.setCustomDeptIds(readDeptIds(r.getCustomDeptIds()));
        o.setStatus(r.getStatus() == null ? 1 : r.getStatus());
        o.setIsSystem(Boolean.TRUE.equals(r.getIsSystem()));
        o.setIsAllPerm(Boolean.TRUE.equals(r.getIsAllPerm()));
        o.setSort(r.getSort() == null ? 0 : r.getSort());
        o.setRemark(r.getRemark());
        return o;
    }

    private String writeDeptIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return "[]";
        }
        try {
            return objectMapper.writeValueAsString(ids);
        } catch (Exception e) {
            return "[]";
        }
    }

    public List<Long> readDeptIds(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            List<Long> ids = objectMapper.readValue(json, new TypeReference<List<Long>>() {});
            return ids == null ? new ArrayList<>() : ids;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }
}
