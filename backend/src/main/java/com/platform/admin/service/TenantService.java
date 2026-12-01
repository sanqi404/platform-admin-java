package com.platform.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.platform.admin.common.BizException;
import com.platform.admin.common.PageQuery;
import com.platform.admin.common.PageResult;
import com.platform.admin.dto.TenantDtos;
import com.platform.admin.entity.Role;
import com.platform.admin.entity.Tenant;
import com.platform.admin.entity.User;
import com.platform.admin.mapper.RoleMapper;
import com.platform.admin.mapper.TenantMapper;
import com.platform.admin.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 租户管理：仅平台超级管理员可操作。
 */
@Service
@RequiredArgsConstructor
public class TenantService {

    private final TenantMapper tenantMapper;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final PermissionService permissionService;

    public PageResult<TenantDtos.TenantOut> page(PageQuery q) {
        QueryWrapper<Tenant> w = new QueryWrapper<>();
        String keyword = q.getKeyword();
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim() + "%";
            w.and(x -> x.like("name", like).or().like("code", like));
        }
        long total = tenantMapper.selectCount(w);
        w.orderByDesc("id").last("LIMIT " + q.limit() + " OFFSET " + q.offset());
        List<TenantDtos.TenantOut> items = new ArrayList<>();
        for (Tenant t : tenantMapper.selectList(w)) {
            items.add(toOut(t));
        }
        return PageResult.of(total, items);
    }

    public TenantDtos.TenantOut create(TenantDtos.TenantCreate in) {
        if (tenantMapper.selectCount(new QueryWrapper<Tenant>().eq("code", in.getCode())) > 0) {
            throw BizException.badRequest("租户编码已存在");
        }
        Tenant tenant = new Tenant();
        tenant.setCode(in.getCode());
        tenant.setName(in.getName());
        tenant.setContact(in.getContact());
        tenant.setPhone(in.getPhone());
        tenant.setStatus(1);
        tenant.setMaxUsers(in.getMaxUsers() == null ? 100 : in.getMaxUsers());
        tenant.setExpireAt(in.getExpireAt());
        tenant.setRemark(in.getRemark());
        tenantMapper.insert(tenant);

        // 为每个新租户自动创建内置管理员角色，避免新租户无角色可用
        Role role = new Role();
        role.setTenantId(tenant.getId());
        role.setCode("tenant_admin");
        role.setName("租户管理员");
        role.setDataScope(1);
        role.setCustomDeptIds("[]");
        role.setStatus(1);
        role.setIsSystem(Boolean.TRUE);
        role.setIsAllPerm(Boolean.FALSE);
        role.setSort(1);
        role.setRemark("内置角色，拥有本租户全部数据权限");
        roleMapper.insert(role);
        return toOut(tenant);
    }

    public TenantDtos.TenantOut update(Long tenantId, TenantDtos.TenantUpdate in) {
        Tenant tenant = require(tenantId);
        UpdateWrapper<Tenant> w = new UpdateWrapper<Tenant>().eq("id", tenantId);
        boolean touched = false;
        if (in.getName() != null) { w.set("name", in.getName()); touched = true; }
        if (in.getContact() != null) { w.set("contact", in.getContact()); touched = true; }
        if (in.getPhone() != null) { w.set("phone", in.getPhone()); touched = true; }
        if (in.getStatus() != null) { w.set("status", in.getStatus()); touched = true; }
        if (in.getMaxUsers() != null) { w.set("max_users", in.getMaxUsers()); touched = true; }
        if (in.getExpireAt() != null) { w.set("expire_at", in.getExpireAt()); touched = true; }
        if (in.getRemark() != null) { w.set("remark", in.getRemark()); touched = true; }
        if (touched) {
            tenantMapper.update(null, w);
        }
        return toOut(require(tenantId));
    }

    public void delete(Long tenantId) {
        Tenant tenant = require(tenantId);
        long userCount = userMapper.selectCount(new QueryWrapper<User>().eq("tenant_id", tenantId));
        if (userCount > 0) {
            throw BizException.badRequest("该租户下仍有 " + userCount + " 个用户，请先清理");
        }
        tenantMapper.deleteById(tenant.getId());
        permissionService.evictTenant(tenantId);
    }

    private Tenant require(Long tenantId) {
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw BizException.notFound("租户不存在");
        }
        return tenant;
    }

    public TenantDtos.TenantOut toOut(Tenant t) {
        TenantDtos.TenantOut o = new TenantDtos.TenantOut();
        o.setId(t.getId());
        o.setCode(t.getCode());
        o.setName(t.getName());
        o.setContact(t.getContact());
        o.setPhone(t.getPhone());
        o.setStatus(t.getStatus() == null ? 1 : t.getStatus());
        o.setMaxUsers(t.getMaxUsers() == null ? 100 : t.getMaxUsers());
        o.setExpireAt(t.getExpireAt());
        o.setRemark(t.getRemark());
        return o;
    }
}
