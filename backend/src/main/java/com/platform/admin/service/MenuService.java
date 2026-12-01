package com.platform.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.platform.admin.common.BizException;
import com.platform.admin.dto.MenuDtos;
import com.platform.admin.entity.Menu;
import com.platform.admin.mapper.MenuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 菜单字典与侧边栏树。
 * 构建菜单树：
 *   只从 parent_id=0 起挂，父级缺失（或父级被停用）的分支不渲染；
 *   非管理端视图跳过 button 与 status=0。
 */
@Service
@RequiredArgsConstructor
public class MenuService {

    private static final String TYPE_BUTTON = "button";
    private static final Comparator<Menu> BY_SORT = Comparator
            .comparing((Menu m) -> m.getSort() == null ? 0 : m.getSort())
            .thenComparing(m -> m.getId() == null ? 0L : m.getId());

    private final MenuMapper menuMapper;

    public List<Menu> listAll() {
        return menuMapper.selectList(new QueryWrapper<Menu>().orderByAsc("sort").orderByAsc("id"));
    }

    public List<Menu> listEnabled() {
        return menuMapper.selectList(new QueryWrapper<Menu>()
                .eq("status", 1).orderByAsc("sort").orderByAsc("id"));
    }

    public List<Menu> listByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return new ArrayList<>();
        }
        return menuMapper.selectBatchIds(ids);
    }

    public List<MenuDtos.MenuOut> flat() {
        List<MenuDtos.MenuOut> out = new ArrayList<>();
        for (Menu m : listAll()) {
            out.add(toOut(m));
        }
        return out;
    }

    public MenuDtos.MenuOut toOut(Menu m) {
        MenuDtos.MenuOut o = new MenuDtos.MenuOut();
        o.setId(m.getId());
        o.setParentId(m.getParentId() == null ? 0L : m.getParentId());
        o.setTitle(m.getTitle());
        o.setName(m.getName());
        o.setPath(m.getPath());
        o.setComponent(m.getComponent());
        o.setIcon(m.getIcon());
        o.setType(m.getType());
        o.setPermCode(m.getPermCode());
        o.setSort(m.getSort() == null ? 0 : m.getSort());
        o.setVisible(m.getVisible() == null ? Boolean.TRUE : m.getVisible());
        o.setKeepAlive(m.getKeepAlive() == null ? Boolean.FALSE : m.getKeepAlive());
        o.setIsExt(m.getIsExt() == null ? Boolean.FALSE : m.getIsExt());
        o.setChildren(new ArrayList<>());
        return o;
    }

    /** 管理端扁平列表：额外带 status */
    public List<Map<String, Object>> flatWithStatus() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Menu m : listAll()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", m.getId());
            row.put("parent_id", m.getParentId() == null ? 0L : m.getParentId());
            row.put("title", m.getTitle());
            row.put("name", m.getName());
            row.put("path", m.getPath());
            row.put("component", m.getComponent());
            row.put("icon", m.getIcon());
            row.put("type", m.getType());
            row.put("perm_code", m.getPermCode());
            row.put("sort", m.getSort() == null ? 0 : m.getSort());
            row.put("visible", m.getVisible() == null ? Boolean.TRUE : m.getVisible());
            row.put("keep_alive", m.getKeepAlive() == null ? Boolean.FALSE : m.getKeepAlive());
            row.put("is_ext", m.getIsExt() == null ? Boolean.FALSE : m.getIsExt());
            row.put("status", m.getStatus());
            out.add(row);
        }
        return out;
    }

    /** 侧边栏 / 路由树 */
    public List<MenuDtos.MenuOut> buildTree(Collection<Menu> menus, boolean onlyVisible) {
        Map<Long, List<Menu>> byParent = new HashMap<>();
        Set<Long> usable = new HashSet<>();
        for (Menu m : menus) {
            if (m == null || m.getId() == null) {
                continue;
            }
            if (m.getStatus() != null && m.getStatus() == 0) {
                continue;
            }
            usable.add(m.getId());
        }
        List<Menu> ordered = new ArrayList<>();
        for (Menu m : menus) {
            if (m != null && usable.contains(m.getId())) {
                ordered.add(m);
            }
        }
        ordered.sort(BY_SORT);
        for (Menu m : ordered) {
            Long pid = m.getParentId() == null ? 0L : m.getParentId();
            byParent.computeIfAbsent(pid, k -> new ArrayList<>()).add(m);
        }
        List<MenuDtos.MenuOut> roots = new ArrayList<>();
        for (Menu m : byParent.getOrDefault(0L, List.of())) {
            roots.add(walk(m, byParent, onlyVisible));
        }
        return roots;
    }

    private MenuDtos.MenuOut walk(Menu node, Map<Long, List<Menu>> byParent, boolean onlyVisible) {
        MenuDtos.MenuOut out = toOut(node);
        if (TYPE_BUTTON.equals(node.getType())) {
            return out;
        }
        List<Menu> children = byParent.get(node.getId());
        if (children == null) {
            return out;
        }
        for (Menu child : children) {
            if (TYPE_BUTTON.equals(child.getType())) {
                continue;
            }
            if (onlyVisible && Boolean.FALSE.equals(child.getVisible())) {
                continue;
            }
            out.getChildren().add(walk(child, byParent, onlyVisible));
        }
        return out;
    }

    /** 管理端完整树：页面节点后面挂自己的按钮权限 */
    public List<MenuDtos.MenuOut> buildAdminTree() {
        List<Menu> all = listAll();
        List<MenuDtos.MenuOut> tree = buildTree(all, false);
        Map<Long, List<MenuDtos.MenuOut>> buttons = new HashMap<>();
        for (Menu m : all) {
            if (TYPE_BUTTON.equals(m.getType())) {
                Long pid = m.getParentId() == null ? 0L : m.getParentId();
                buttons.computeIfAbsent(pid, k -> new ArrayList<>()).add(toOut(m));
            }
        }
        attachButtons(tree, buttons);
        return tree;
    }

    private void attachButtons(List<MenuDtos.MenuOut> nodes, Map<Long, List<MenuDtos.MenuOut>> buttons) {
        for (MenuDtos.MenuOut node : nodes) {
            List<MenuDtos.MenuOut> extra = buttons.get(node.getId());
            if (extra != null) {
                node.getChildren().addAll(extra);
            }
            attachButtons(node.getChildren(), buttons);
        }
    }

    // ---------------- CRUD ----------------

    public Menu require(Long menuId) {
        Menu menu = menuMapper.selectById(menuId);
        if (menu == null) {
            throw BizException.notFound("菜单不存在");
        }
        return menu;
    }

    public Long create(MenuDtos.MenuCreate in) {
        if (menuMapper.selectCount(new QueryWrapper<Menu>().eq("name", in.getName())) > 0) {
            throw BizException.badRequest("路由 name 已存在");
        }
        String type = in.getType() == null ? "menu" : in.getType();
        if (!Set.of("dir", "menu", "button").contains(type)) {
            throw BizException.badRequest("菜单类型仅支持 dir / menu / button");
        }
        Menu menu = new Menu();
        apply(menu, in);
        menuMapper.insert(menu);
        return menu.getId();
    }

    public void update(Long menuId, MenuDtos.MenuCreate in) {
        Menu menu = require(menuId);
        apply(menu, in);
        menuMapper.updateById(menu);
    }

    public void delete(Long menuId) {
        Menu menu = require(menuId);
        if (menuMapper.selectCount(new QueryWrapper<Menu>().eq("parent_id", menuId)) > 0) {
            throw BizException.badRequest("请先删除子节点");
        }
        menuMapper.deleteMenuRoles(menuId);
        menuMapper.deleteById(menu.getId());
    }

    private void apply(Menu menu, MenuDtos.MenuCreate in) {
        menu.setParentId(in.getParentId() == null ? 0L : in.getParentId());
        menu.setTitle(in.getTitle());
        menu.setName(in.getName());
        menu.setPath(in.getPath() == null ? "" : in.getPath());
        menu.setComponent(in.getComponent() == null ? "" : in.getComponent());
        menu.setIcon(in.getIcon());
        menu.setType(in.getType() == null ? "menu" : in.getType());
        menu.setPermCode(in.getPermCode());
        menu.setSort(in.getSort() == null ? 0 : in.getSort());
        menu.setVisible(in.getVisible() == null ? Boolean.TRUE : in.getVisible());
        menu.setKeepAlive(in.getKeepAlive() == null ? Boolean.FALSE : in.getKeepAlive());
        menu.setIsExt(in.getIsExt() == null ? Boolean.FALSE : in.getIsExt());
        menu.setStatus(in.getStatus() == null ? 1 : in.getStatus());
    }
}
