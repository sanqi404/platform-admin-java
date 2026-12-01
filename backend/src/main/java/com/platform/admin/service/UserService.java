package com.platform.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.platform.admin.common.BizException;
import com.platform.admin.common.PageQuery;
import com.platform.admin.common.PageResult;
import com.platform.admin.dto.UserDtos;
import com.platform.admin.entity.Role;
import com.platform.admin.entity.User;
import com.platform.admin.mapper.RoleMapper;
import com.platform.admin.mapper.UserMapper;
import com.platform.admin.security.LoginUser;
import com.platform.admin.security.PasswordService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 用户管理：数据范围过滤 + 角色绑定。
 * 用户管理。
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final PasswordService passwordService;
    private final PermissionService permissionService;

    public PageResult<UserDtos.UserOut> page(PageQuery q, LoginUser current, Integer status) {
        PermissionService.Payload payload = permissionService.get(current.getTenantId(), current.getUserId());
        User self = current.getUser();
        List<Long> deptIds = permissionService.resolveDeptIds(self, payload);
        int scope = payload.getDataScope() == null ? 1 : payload.getDataScope();

        QueryWrapper<User> w = new QueryWrapper<User>().eq("tenant_id", current.getTenantId());
        if (deptIds != null) {
            if (scope == 4) {
                w.eq("id", current.getUserId());
            } else {
                if (deptIds.isEmpty()) {
                    return PageResult.of(0L, new ArrayList<>());
                }
                w.in("dept_id", deptIds);
            }
        }
        String keyword = q.getKeyword();
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim() + "%";
            w.and(x -> x.like("username", like).or().like("nickname", like).or().like("phone", like));
        }
        if (status != null) {
            w.eq("status", status);
        }

        long total = userMapper.selectCount(w);
        w.orderByDesc("id").last("LIMIT " + q.limit() + " OFFSET " + q.offset());
        List<User> rows = userMapper.selectList(w);
        List<UserDtos.UserOut> items = new ArrayList<>();
        for (User u : rows) {
            items.add(toOut(u));
        }
        return PageResult.of(total, items);
    }

    public UserDtos.UserOut create(UserDtos.UserCreate in, LoginUser current) {
        if (userMapper.selectCount(new QueryWrapper<User>()
                .eq("tenant_id", current.getTenantId()).eq("username", in.getUsername())) > 0) {
            throw BizException.badRequest("该租户下用户名已存在");
        }
        String err = passwordService.validateStrength(in.getPassword());
        if (err != null) {
            throw BizException.badRequest(err);
        }

        User user = new User();
        user.setTenantId(current.getTenantId());
        user.setUsername(in.getUsername());
        user.setNickname((in.getNickname() == null || in.getNickname().isBlank())
                ? in.getUsername() : in.getNickname());
        user.setPasswordHash(passwordService.hash(in.getPassword()));
        user.setEmail(in.getEmail());
        user.setPhone(in.getPhone());
        user.setDeptId(in.getDeptId());
        user.setStatus(in.getStatus() == null ? 1 : in.getStatus());
        user.setIsSuperuser(Boolean.FALSE);
        user.setLoginFailCount(0);
        userMapper.insert(user);
        bindRoles(user.getId(), in.getRoleIds(), current.getTenantId());
        return toOut(user);
    }

    public UserDtos.UserOut update(Long userId, UserDtos.UserUpdate in, LoginUser current) {
        User target = requireInTenant(userId, current.getTenantId());
        if (Boolean.TRUE.equals(target.getIsSuperuser()) && !current.isSuperuser()) {
            throw BizException.forbidden("无权修改超级管理员");
        }

        UpdateWrapper<User> w = new UpdateWrapper<User>().eq("id", target.getId());
        boolean touched = false;
        if (in.getNickname() != null) { w.set("nickname", in.getNickname()); touched = true; }
        if (in.getPhone() != null) { w.set("phone", in.getPhone()); touched = true; }
        if (in.getDeptId() != null) { w.set("dept_id", in.getDeptId()); touched = true; }
        if (in.getStatus() != null) { w.set("status", in.getStatus()); touched = true; }
        if (in.getEmail() != null) { w.set("email", in.getEmail()); touched = true; }
        if (touched) {
            userMapper.update(null, w);
        }
        if (in.getRoleIds() != null) {
            bindRoles(target.getId(), in.getRoleIds(), current.getTenantId());
        }
        permissionService.evictUser(target.getId());
        User fresh = userMapper.selectById(target.getId());
        return toOut(fresh == null ? target : fresh);
    }

    public void delete(Long userId, LoginUser current) {
        if (userId.equals(current.getUserId())) {
            throw BizException.badRequest("不能删除当前登录账号");
        }
        User target = requireInTenant(userId, current.getTenantId());
        if (Boolean.TRUE.equals(target.getIsSuperuser())) {
            throw BizException.forbidden("超级管理员不可删除");
        }
        userMapper.deleteUserRoles(userId);
        userMapper.deleteById(userId);
        permissionService.evictUser(userId);
    }

    public void resetPassword(Long userId, UserDtos.PasswordResetIn in, LoginUser current) {
        User target = requireInTenant(userId, current.getTenantId());
        String err = passwordService.validateStrength(in.getNewPassword());
        if (err != null) {
            throw BizException.badRequest(err);
        }
        userMapper.update(null, new UpdateWrapper<User>().eq("id", target.getId())
                .set("password_hash", passwordService.hash(in.getNewPassword()))
                .set("login_fail_count", 0)
                .set("locked_until", null));
        permissionService.evictUser(target.getId());
    }

    public User requireInTenant(Long userId, Long tenantId) {
        User user = userMapper.selectById(userId);
        if (user == null || !tenantId.equals(user.getTenantId())) {
            throw BizException.notFound("用户不存在或不属于当前租户");
        }
        return user;
    }

    private void bindRoles(Long userId, List<Long> roleIds, Long tenantId) {
        userMapper.deleteUserRoles(userId);
        if (roleIds == null || roleIds.isEmpty()) {
            return;
        }
        List<Long> wanted = new ArrayList<>(new java.util.LinkedHashSet<>(roleIds));
        List<Role> roles = roleMapper.selectList(new QueryWrapper<Role>()
                .in("id", wanted).eq("tenant_id", tenantId));
        if (roles.size() != wanted.size()) {
            throw BizException.badRequest("包含无效角色或跨租户角色");
        }
        for (Long roleId : wanted) {
            userMapper.insertUserRole(userId, roleId);
        }
    }

    public UserDtos.UserOut toOut(User user) {
        UserDtos.UserOut o = new UserDtos.UserOut();
        o.setId(user.getId());
        o.setTenantId(user.getTenantId());
        o.setDeptId(user.getDeptId());
        o.setUsername(user.getUsername());
        o.setNickname(user.getNickname() == null ? "" : user.getNickname());
        o.setEmail(user.getEmail());
        o.setPhone(user.getPhone());
        o.setAvatar(user.getAvatar());
        o.setStatus(user.getStatus() == null ? 1 : user.getStatus());
        o.setIsSuperuser(Boolean.TRUE.equals(user.getIsSuperuser()));
        o.setLastLoginAt(user.getLastLoginAt());
        List<UserDtos.RoleBrief> briefs = new ArrayList<>();
        List<Role> roles = roleMapper.selectList(new QueryWrapper<Role>()
                .inSql("id", "SELECT role_id FROM sys_user_role WHERE user_id = " + user.getId())
                .orderByAsc("sort").orderByAsc("id"));
        for (Role r : roles) {
            UserDtos.RoleBrief b = new UserDtos.RoleBrief();
            b.setId(r.getId());
            b.setCode(r.getCode());
            b.setName(r.getName());
            briefs.add(b);
        }
        o.setRoles(briefs);
        return o;
    }
}
