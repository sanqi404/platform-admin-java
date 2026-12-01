package com.platform.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.admin.common.CacheBackend;
import com.platform.admin.config.AppProperties;
import com.platform.admin.entity.Dept;
import com.platform.admin.entity.Menu;
import com.platform.admin.entity.Permission;
import com.platform.admin.entity.Role;
import com.platform.admin.entity.User;
import com.platform.admin.mapper.DeptMapper;
import com.platform.admin.mapper.RoleMapper;
import com.platform.admin.mapper.UserMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 权限聚合核心，构建登录用户的权限载荷：
 *   1) 多角色权限取并集
 *   2) 任一角色 is_all_perm → permissions = ["*:*:*"]，但仍保留真实角色 code 供审计
 *   3) data_scope 取最宽（数值最小）
 *   4) 菜单取角色菜单并集；超管/全权限者取全部启用菜单
 *   5) 缓存 180s，key 按 tenant 前缀组织以便按租户批量失效
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PermissionService {

    public static final String SUPER_PERM = "*:*:*";

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final DeptMapper deptMapper;
    private final MenuService menuService;
    private final AppProperties props;
    private final ObjectMapper objectMapper;

    private final CacheBackend cache;

    @Data
    public static class Payload {
        private List<String> roles = new ArrayList<>();
        private Set<String> permissions = new LinkedHashSet<>();
        private Integer dataScope = 1;
        private List<Menu> menus = new ArrayList<>();
        private Boolean isAllPerm = false;
        private Set<Long> customDeptIds = new LinkedHashSet<>();
    }

    private String key(Long tenantId, Long userId) {
        return "t" + tenantId + ":u" + userId;
    }

    /** 缓存里存 JSON，读写失败不抛出，最坏只是回源数据库。 */
    private Payload readCache(String key) {
        String json = cache.get(key);
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Payload.class);
        } catch (Exception e) {
            cache.evict(key);
            return null;
        }
    }

    private void writeCache(String key, Payload payload) {
        try {
            cache.put(key, objectMapper.writeValueAsString(payload), Math.max(props.getCacheTtl(), 1));
        } catch (Exception e) {
            cache.evict(key);
        }
    }

    public Payload get(Long tenantId, Long userId, boolean useCache) {
        String k = key(tenantId, userId);
        if (useCache) {
            Payload hit = readCache(k);
            if (hit != null) {
                return hit;
            }
        }
        Payload p = load(tenantId, userId);
        writeCache(k, p);
        return p;
    }

    public Payload get(Long tenantId, Long userId) {
        return get(tenantId, userId, true);
    }

    private Payload load(Long tenantId, Long userId) {
        // 超管直接放行，不做权限比对
        User user = userMapper.selectById(userId);
        if (user != null && Boolean.TRUE.equals(user.getIsSuperuser())) {
            Payload su = new Payload();
            su.setRoles(new ArrayList<>(List.of("super_admin")));
            su.setIsAllPerm(true);
            su.setPermissions(new LinkedHashSet<>(List.of(SUPER_PERM)));
            su.setDataScope(1);
            su.setCustomDeptIds(new LinkedHashSet<>());
            su.setMenus(menuService.listEnabled());
            return su;
        }

        Payload p = new Payload();
        List<Role> roles = userMapper.selectEnabledRoles(userId);
        if (roles == null || roles.isEmpty()) {
            p.setDataScope(4);
            return p;
        }

        Set<String> permCodes = new LinkedHashSet<>();
        Set<Long> menuIds = new LinkedHashSet<>();
        Set<Long> customDeptIds = new LinkedHashSet<>();
        List<String> roleCodes = new ArrayList<>();
        int widestScope = Integer.MAX_VALUE;
        boolean allPerm = false;

        for (Role r : roles) {
            roleCodes.add(r.getCode());
            if (Boolean.TRUE.equals(r.getIsAllPerm())) {
                allPerm = true;
            }
            if (r.getDataScope() != null) {
                widestScope = Math.min(widestScope, r.getDataScope());
            }
            if (r.getDataScope() != null && r.getDataScope() == 5) {
                customDeptIds.addAll(parseDeptIds(r.getCustomDeptIds()));
            }
            for (Permission perm : roleMapper.selectPermissions(r.getId())) {
                if (perm.getCode() != null) {
                    permCodes.add(perm.getCode());
                }
            }
            for (Menu m : roleMapper.selectMenus(r.getId())) {
                menuIds.add(m.getId());
            }
        }

        p.setRoles(roleCodes);
        p.setIsAllPerm(allPerm);
        if (allPerm) {
            permCodes.clear();
            permCodes.add(SUPER_PERM);
            p.setDataScope(1);
        } else {
            p.setDataScope(widestScope == Integer.MAX_VALUE ? 4 : widestScope);
        }
        p.setPermissions(permCodes);
        p.setCustomDeptIds(allPerm ? new LinkedHashSet<>() : customDeptIds);

        // 菜单：超管见全部启用菜单；普通角色取并集（含祖先，避免父目录缺失导致路由挂不上）
        List<Menu> finalMenus;
        if (allPerm) {
            finalMenus = menuService.listAll();
        } else {
            List<Menu> granted = menuService.listByIds(menuIds);
            finalMenus = withAncestors(granted);
        }
        p.setMenus(finalMenus);
        return p;
    }

    /** custom_dept_ids 是 JSON 数组字符串，容忍空值与脏数据 */
    private List<Long> parseDeptIds(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Long>>() {
            });
        } catch (Exception e) {
            log.warn("custom_dept_ids 解析失败，已忽略: {}", json);
            return List.of();
        }
    }

    /** 补齐祖先节点：前端按 parent_id 组树，缺父节点会丢菜单 */
    private List<Menu> withAncestors(List<Menu> granted) {
        List<Menu> all = menuService.listAll();
        java.util.Map<Long, Menu> byId = new java.util.HashMap<>();
        for (Menu m : all) {
            byId.put(m.getId(), m);
        }
        Set<Long> keep = new HashSet<>();
        for (Menu m : granted) {
            Menu cur = m;
            int guard = 0;
            while (cur != null && guard++ < 32) {
                if (!keep.add(cur.getId())) {
                    break;
                }
                Long pid = cur.getParentId();
                cur = (pid == null || pid == 0L) ? null : byId.get(pid);
            }
        }
        List<Menu> result = new ArrayList<>();
        for (Menu m : all) {
            if (keep.contains(m.getId())) {
                result.add(m);
            }
        }
        return result;
    }

    public void evictUser(Long tenantId, Long userId) {
        cache.evict(key(tenantId, userId));
    }

    /** 角色/权限/菜单变更后按租户整体失效，避免逐个反查受影响的用户 */
    public void evictTenant(Long tenantId) {
        if (tenantId == null || tenantId <= 0L) {
            // 菜单属于全局字典，变更后按 tenantId=0 全量失效
            cache.clear();
            return;
        }
        cache.evictPrefix("t" + tenantId + ":");
    }

    public void evictUser(Long userId) {
        cache.evictSuffix(":u" + userId);
    }

    /**
     * 权限判定：超管放行；required 为空放行；mode=all 需全部命中。
     */
    public boolean hasPermission(Collection<String> perms, Collection<String> required) {
        if (perms != null && perms.contains(SUPER_PERM)) {
            return true;
        }
        if (required == null || required.isEmpty()) {
            return true;
        }
        if (perms == null) {
            return false;
        }
        for (String r : required) {
            if (perms.contains(r)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 数据范围 → 部门 id 列表。
     * null 表示不限制；空列表表示「范围内无任何部门」（scope=4 仅本人或用户无部门）。
     * 解析数据范围内可见的部门 ID 集合。
     */
    public List<Long> resolveDeptIds(User user, Payload payload) {
        if (Boolean.TRUE.equals(user.getIsSuperuser()) || payload == null
                || Integer.valueOf(1).equals(payload.getDataScope())) {
            return null;
        }
        if (user.getDeptId() == null) {
            return new ArrayList<>();
        }
        int scope = payload.getDataScope() == null ? 1 : payload.getDataScope();
        if (scope == 4) {
            return new ArrayList<>();
        }
        if (scope == 2) {
            return new ArrayList<>(List.of(user.getDeptId()));
        }
        List<Dept> all = deptMapper.selectList(
                new QueryWrapper<Dept>().eq("tenant_id", user.getTenantId()));
        Map<Long, List<Dept>> byParent = new HashMap<>();
        for (Dept d : all) {
            Long pid = d.getParentId() == null ? 0L : d.getParentId();
            byParent.computeIfAbsent(pid, k -> new ArrayList<>()).add(d);
        }
        if (scope == 3) {
            Set<Long> out = new LinkedHashSet<>();
            collectDept(user.getDeptId(), byParent, out);
            return new ArrayList<>(out);
        }
        // scope == 5：取 data_scope=5 的角色自定义部门并集
        Set<Long> custom = new LinkedHashSet<>(payload.getCustomDeptIds() == null
                ? List.of() : payload.getCustomDeptIds());
        return new ArrayList<>(custom);
    }

    private void collectDept(Long root, Map<Long, List<Dept>> byParent, Set<Long> out) {
        if (root == null || !out.add(root)) {
            return;
        }
        for (Dept child : byParent.getOrDefault(root, List.of())) {
            collectDept(child.getId(), byParent, out);
        }
    }
}
