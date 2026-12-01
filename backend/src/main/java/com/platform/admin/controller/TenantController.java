package com.platform.admin.controller;

import com.platform.admin.common.ApiResponse;
import com.platform.admin.common.PageQuery;
import com.platform.admin.common.PageResult;
import com.platform.admin.common.PlatformAdmin;
import com.platform.admin.common.RequirePerm;
import com.platform.admin.dto.TenantDtos;
import com.platform.admin.service.TenantService;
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

/** 租户管理，仅平台超级管理员可见。 */
@RestController
@RequestMapping("${app.api-prefix}/tenants")
@PlatformAdmin
@RequiredArgsConstructor
public class TenantController {

    private final TenantService tenantService;

    @GetMapping("")
    @RequirePerm("system:tenant:list")
    public ApiResponse<PageResult<TenantDtos.TenantOut>> list(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "page_size", defaultValue = "20") int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword) {
        PageQuery q = new PageQuery();
        q.setPage(page);
        q.setPageSize(pageSize);
        q.setKeyword(keyword);
        return ApiResponse.ok(tenantService.page(q));
    }

    @PostMapping("")
    @RequirePerm("system:tenant:create")
    public ApiResponse<TenantDtos.TenantOut> create(@RequestBody TenantDtos.TenantCreate in) {
        return ApiResponse.ok(tenantService.create(in));
    }

    @PutMapping("/{tenant_id}")
    @RequirePerm("system:tenant:update")
    public ApiResponse<TenantDtos.TenantOut> update(@PathVariable("tenant_id") Long tenantId,
                                                    @RequestBody TenantDtos.TenantUpdate in) {
        return ApiResponse.ok(tenantService.update(tenantId, in));
    }

    @DeleteMapping("/{tenant_id}")
    @RequirePerm("system:tenant:delete")
    public ApiResponse<Void> delete(@PathVariable("tenant_id") Long tenantId) {
        tenantService.delete(tenantId);
        return ApiResponse.okMsg("已删除");
    }
}
