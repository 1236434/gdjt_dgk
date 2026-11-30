package com.example.course.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 学生缺少的先修课：courseId 要求的先修课中，成绩未达到及格线的那些。
 *
 * <p>{@code bestScore} 为 null 表示完全没有修读记录，否则为该学生这门课的最高分。
 */
@Data
public class MissingPrerequisiteRow {

    private String name;

    private BigDecimal bestScore;
}
