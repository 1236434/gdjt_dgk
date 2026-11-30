package com.example.course.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 成绩联表查询结果（学生 + 课程 + 成绩），仅供服务层装配成 {@link GradeView}。
 */
@Data
public class GradeRow {

    private Long id;

    private Long studentId;

    private String studentUsername;

    private String studentName;

    private Long courseId;

    private String courseCode;

    private String courseName;

    private BigDecimal credit;

    private String term;

    private BigDecimal score;

    private LocalDateTime createdAt;
}
