package com.platform.admin.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 分页返回：{total, items}。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> {

    private long total = 0L;
    private List<T> items = new ArrayList<>();

    public static <T> PageResult<T> of(long total, List<T> items) {
        return new PageResult<>(total, items == null ? new ArrayList<>() : items);
    }
}
