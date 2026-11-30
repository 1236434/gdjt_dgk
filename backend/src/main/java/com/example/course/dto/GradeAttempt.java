package com.example.course.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 某个学生在某个课程编号上的修读历史，用于判定重修与刷分。
 *
 * <p>按课程编号而不是 course_id 统计：同一门课每学期是一条新的 course 记录，
 * 按 id 统计会把「跨学期重修」当成第一次修读。
 */
@Data
public class GradeAttempt {

    /** 已有成绩记录条数，0 表示从未修读 */
    private Integer attemptCount;

    /** 历史最高分，可能为 null（从未修读时） */
    private BigDecimal bestScore;
}
