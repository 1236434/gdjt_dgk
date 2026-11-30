package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 按院系汇总的课程数 / 选课人次 / 容量利用率。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DepartmentStat {

    private String department;

    private long courseCount;

    private long enrollmentCount;

    private long capacity;

    /** 容量利用率百分比，保留一位小数 */
    private double utilization;
}
