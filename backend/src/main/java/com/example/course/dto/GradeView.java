package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 成绩对外视图：教务端成绩列表与学生「我的成绩」共用。
 *
 * <p>{@code passed} 由后端按当前及格线计算，前端不重复判断，改及格线后无需改前端。
 */
@Data
@AllArgsConstructor
public class GradeView {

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

    /** 是否达到及格线（先修课判定依据） */
    private boolean passed;

    private LocalDateTime createdAt;
}
