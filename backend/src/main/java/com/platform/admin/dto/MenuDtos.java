package com.platform.admin.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

public class MenuDtos {

    @Data
    public static class PermissionOut {
        private Long id;
        private String code;
        private String name;
        private String module;
        private String group;
        private Integer sort = 0;
    }

    /**
     * 菜单节点。component 必须原样透传（如 dashboard/index），
     * 前端据此解析动态路由组件，任何改写都会导致 404。
     */
    @Data
    public static class MenuOut {
        private Long id;
        private Long parentId;
        private String title;
        private String name;
        private String path;
        private String component = "";
        private String icon;
        private String type = "menu";
        private String permCode;
        private Integer sort = 0;
        private Boolean visible = true;
        private Boolean keepAlive = false;
        private Boolean isExt = false;
        private List<MenuOut> children = new ArrayList<>();
    }

    @Data
    public static class MenuCreate {
        private Long parentId = 0L;
        private String title;
        private String name;
        private String path;
        private String component = "";
        private String icon;
        private String type = "menu";
        private String permCode;
        private Integer sort = 0;
        private Boolean visible = true;
        private Boolean keepAlive = false;
        private Boolean isExt = false;
        private Integer status = 1;
    }
}
