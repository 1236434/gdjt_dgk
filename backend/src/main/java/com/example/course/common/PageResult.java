package com.example.course.common;

import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.Getter;

import java.util.List;

/**
 * 分页返回体：{@code { records, total, pageNum, pageSize, pages }}。
 *
 * <p>刻意不直接返回 MyBatis-Plus 的 {@link IPage}，避免把 ORM 类型写进接口契约，
 * 后续换持久层框架或加字段时不会破坏前端。
 */
@Getter
public class PageResult<T> {

    /** 当前页数据 */
    private final List<T> records;

    /** 总记录数 */
    private final long total;

    /** 当前页码，从 1 开始 */
    private final long pageNum;

    /** 每页条数 */
    private final long pageSize;

    /** 总页数 */
    private final long pages;

    private PageResult(List<T> records, long total, long pageNum, long pageSize, long pages) {
        this.records = records;
        this.total = total;
        this.pageNum = pageNum;
        this.pageSize = pageSize;
        this.pages = pages;
    }

    public static <T> PageResult<T> of(IPage<T> page) {
        return new PageResult<>(page.getRecords(), page.getTotal(),
                page.getCurrent(), page.getSize(), page.getPages());
    }

    /**
     * 记录类型与查询结果类型不一致时使用（例如把实体列表装配成视图列表后再分页返回）。
     */
    public static <T> PageResult<T> of(IPage<?> page, List<T> records) {
        return new PageResult<>(records, page.getTotal(),
                page.getCurrent(), page.getSize(), page.getPages());
    }
}
