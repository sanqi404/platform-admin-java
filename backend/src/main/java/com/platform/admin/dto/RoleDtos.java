package com.platform.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

public class RoleDtos {

    @Data
    public static class RoleOut {
        private Long id;
        private Long tenantId;
        private String code;
        private String name;
        private Integer dataScope = 1;
        private List<Long> customDeptIds = new ArrayList<>();
        private Integer status = 1;
        private Boolean isSystem = false;
        private Boolean isAllPerm = false;
        private Integer sort = 0;
        private String remark;
    }

    @Data
    public static class RoleCreate {
        @NotBlank(message = "角色编码不能为空")
        @Size(min = 2, max = 64, message = "长度需在 2-64 之间")
        private String code;

        @NotBlank(message = "角色名称不能为空")
        @Size(min = 1, max = 64, message = "长度需在 1-64 之间")
        private String name;

        private Integer dataScope = 1;
        private List<Long> customDeptIds = new ArrayList<>();
        private Integer status = 1;
        private Boolean isAllPerm = false;
        private Integer sort = 0;
        private String remark;
    }

    @Data
    public static class RoleUpdate {
        private String name;
        private Integer dataScope;
        private List<Long> customDeptIds;
        private Integer status;
        private Boolean isAllPerm;
        private Integer sort;
        private String remark;
    }

    @Data
    public static class RoleGrantIn {
        private List<Long> permissionIds = new ArrayList<>();
        private List<Long> menuIds = new ArrayList<>();
        private Integer dataScope;
        private Boolean isAllPerm;
    }
}
