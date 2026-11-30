package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 看板「热门课程」行。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CourseStat {

    private Long courseId;

    private String courseCode;

    private String name;

    private String teacher;

    private BigDecimal credit;

    private int capacity;

    private int selectedCount;

    /** 容量利用率百分比，保留一位小数 */
    private double utilization;
}
