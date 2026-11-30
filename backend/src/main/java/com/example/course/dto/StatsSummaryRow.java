package com.example.course.dto;

import lombok.Data;

/**
 * 看板汇总行，九项统计一条 SQL 里用子查询一次取回，避免来回查库。
 */
@Data
public class StatsSummaryRow {

    private long courseCount;

    private long openCourseCount;

    private long studentCount;

    private long teacherCount;

    private long enrollmentCount;

    private long enrolledStudentCount;

    private long totalCapacity;

    private long usedCapacity;

    private long gradeCount;

    private long passedGradeCount;
}
