package com.platform.admin.common;

import lombok.Data;

/**
 * 通用分页查询参数：page 从 1 开始，page_size 上限 200。
 */
@Data
public class PageQuery {

    private int page = 1;
    private int pageSize = 20;
    private String keyword;

    public int offset() {
        int p = Math.max(page, 1);
        return (p - 1) * limit();
    }

    public int limit() {
        int ps = pageSize <= 0 ? 20 : pageSize;
        return Math.min(ps, 200);
    }
}
