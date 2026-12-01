package com.platform.admin.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("sys_menu")
public class Menu {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long parentId;
    private String title;
    private String name;
    private String path;
    private String component;
    private String icon;
    /** menu / dir / button */
    private String type;
    private String permCode;
    private Integer sort;
    private Boolean visible;
    private Boolean keepAlive;
    private Boolean isExt;
    private Integer status;
}
