package com.example.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 学期字典。
 *
 * <p>这张表不参与业务计算，只解决两个问题：
 * <ol>
 *   <li>教务在课程表单里手打学期会打出 {@code 2025-2026-01}、{@code 2025-2026第一学期} 这类幽灵学期，
 *       列表排序错乱、按学期筛不到课；</li>
 *   <li>「当前学期」如果只能靠环境变量改，换学期就要改配置并重启，教务自己动不了。</li>
 * </ol>
 *
 * <p>主键直接用学期字符串（{@code 2025-2026-1}）而不是自增 id：课程 / 成绩表里存的都是这个字符串，
 * 用业务码做主键省掉一层无意义的映射，也天然保证学期唯一。
 */
@Data
@TableName("semester")
public class Semester implements Serializable {

    @TableId(type = IdType.INPUT)
    private String term;

    /** 展示用名称，留空时由服务层按 term 生成「2025-2026 学年第 1 学期」 */
    private String name;

    /** 学期开始日期，仅用于展示与排课参考，不参与选课窗口计算 */
    private LocalDate startDate;

    /** 学期结束日期 */
    private LocalDate endDate;

    /**
     * 是否为当前学期。全表最多一行为 1，由服务层在切换时用一条 UPDATE 重置，
     * 不在数据库上加唯一约束（MySQL 不支持「条件唯一」这种索引）。
     */
    private Boolean isCurrent;

    private LocalDateTime createdAt;
}
