package com.platform.admin.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("sys_role")
public class Role {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String code;
    private String name;
    /** 1 全部 2 本部门 3 本部门及以下 4 仅本人 5 自定义 */
    private Integer dataScope;
    /** JSON 数组字符串，如 "[1,2,3]" */
    private String customDeptIds;
    private Integer status;
    private Boolean isSystem;
    private Boolean isAllPerm;
    private Integer sort;
    private String remark;
}
