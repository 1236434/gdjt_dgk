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

    /**
     * 第几次修读同一课程编号（按学期先后编号，从 1 开始）。
     *
     * <p>教务端成绩列表不填（{@code null}）：那里是「一条成绩一条记录」的视角，
     * 算修读次数需要对每个学生每门课全表聚合，代价高而用处小；学生成绩单才需要。
     */
    private Integer attemptNo;

    /** 是否重修（第 2 次及以后修读），由 {@link #attemptNo} 推导，前端不必自己判断 */
    public boolean isRetake() {
        return attemptNo != null && attemptNo > 1;
    }
}
