package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 选课 / 退课规则，供前端提前提示，避免用户点了按钮才知道被拒。
 */
@Data
@AllArgsConstructor
public class EnrollmentPolicy {

    /** 当前学期，本轮选课只针对该学期的课程 */
    private String currentTerm;

    /** 单学期可选学分上限 */
    private BigDecimal maxCredits;

    /** 先修课成绩及格线，成绩达到该值才算已修 */
    private BigDecimal passingScore;

    /** 选课开始时间，null 表示不限制 */
    private LocalDateTime enrollStart;

    /** 选课截止时间，null 表示不限制 */
    private LocalDateTime enrollEnd;

    /** 当前是否处于选课开放窗口内 */
    private boolean enrollOpen;

    /** 退课截止时间，null 表示不限制 */
    private LocalDateTime cancelDeadline;

    /** 当前是否还能退课 */
    private boolean cancelAllowed;
}
