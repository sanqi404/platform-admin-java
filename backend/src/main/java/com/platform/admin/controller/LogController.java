package com.platform.admin.controller;

import com.platform.admin.common.ApiResponse;
import com.platform.admin.common.Dates;
import com.platform.admin.common.PageQuery;
import com.platform.admin.common.PageResult;
import com.platform.admin.common.RequirePerm;
import com.platform.admin.dto.LogDtos;
import com.platform.admin.security.LoginContext;
import com.platform.admin.security.LoginUser;
import com.platform.admin.service.LogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/** 日志审计，按当前租户隔离。 */
@RestController
@RequestMapping("${app.api-prefix}/logs")
@RequiredArgsConstructor
public class LogController {

    private final LogService logService;

    @GetMapping("/login")
    @RequirePerm("system:loginlog:list")
    public ApiResponse<PageResult<LogDtos.LoginLogOut>> loginLogs(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "page_size", defaultValue = "20") int pageSize,
            @RequestParam(value = "username", required = false) String username,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "login_type", required = false) String loginType,
            @RequestParam(value = "ip", required = false) String ip,
            @RequestParam(value = "start_at", required = false) String startAt,
            @RequestParam(value = "end_at", required = false) String endAt) {
        PageQuery q = pageQuery(page, pageSize);
        LoginUser current = LoginContext.require();
        return ApiResponse.ok(logService.pageLogin(q, current.getTenantId(), null, username, status,
                loginType, ip, Dates.parse(startAt), Dates.parse(endAt)));
    }

    @GetMapping("/operation")
    @RequirePerm("system:operlog:list")
    public ApiResponse<PageResult<LogDtos.OperationLogOut>> operationLogs(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "page_size", defaultValue = "20") int pageSize,
            @RequestParam(value = "username", required = false) String username,
            @RequestParam(value = "module", required = false) String module,
            @RequestParam(value = "action", required = false) String action,
            @RequestParam(value = "success", required = false) Boolean success,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "start_at", required = false) String startAt,
            @RequestParam(value = "end_at", required = false) String endAt) {
        PageQuery q = pageQuery(page, pageSize);
        LoginUser current = LoginContext.require();
        return ApiResponse.ok(logService.pageOperation(q, current.getTenantId(), null, username, module,
                action, success, keyword, Dates.parse(startAt), Dates.parse(endAt)));
    }

    @GetMapping("/operation/{log_id}")
    @RequirePerm("system:operlog:list")
    public ApiResponse<LogDtos.OperationLogOut> operationDetail(@PathVariable("log_id") Long logId) {
        LogDtos.OperationLogOut out = logService.getOperation(logId, LoginContext.require().getTenantId());
        return ApiResponse.ok(out);
    }

    @DeleteMapping("/login/{log_id}")
    @RequirePerm("system:loginlog:delete")
    public ApiResponse<Void> deleteLogin(@PathVariable("log_id") Long logId) {
        logService.deleteLogin(logId, LoginContext.require().getTenantId());
        return ApiResponse.okMsg("已删除");
    }

    @DeleteMapping("/operation/{log_id}")
    @RequirePerm("system:operlog:delete")
    public ApiResponse<Void> deleteOperation(@PathVariable("log_id") Long logId) {
        logService.deleteOperation(logId, LoginContext.require().getTenantId());
        return ApiResponse.okMsg("已删除");
    }

    @PostMapping("/login/clean")
    @RequirePerm("system:loginlog:delete")
    public ApiResponse<Map<String, Object>> cleanLogin(@RequestBody LogDtos.LogCleanIn in) {
        LocalDateTime before = in.getBefore();
        long deleted = logService.cleanLogin(LoginContext.require().getTenantId(), before);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deleted", deleted);
        return ApiResponse.okMsg("已清理 " + deleted + " 条登录日志");
    }

    @PostMapping("/operation/clean")
    @RequirePerm("system:operlog:delete")
    public ApiResponse<Map<String, Object>> cleanOperation(@RequestBody LogDtos.LogCleanIn in) {
        LocalDateTime before = in.getBefore();
        long deleted = logService.cleanOperation(LoginContext.require().getTenantId(), before);
        return ApiResponse.okMsg("已清理 " + deleted + " 条操作日志");
    }

    private PageQuery pageQuery(int page, int pageSize) {
        PageQuery q = new PageQuery();
        q.setPage(page);
        q.setPageSize(pageSize);
        return q;
    }
}
