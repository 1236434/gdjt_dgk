package com.example.course.dto;

import lombok.Data;

import java.util.List;

/**
 * 数据看板：管理员看全局，教师只看自己授课课程的数据。
 */
@Data
public class StatsOverview {

    /** 统计口径所属学期 */
    private String term;

    private long courseCount;

    private long openCourseCount;

    /** 学生总数；教师视角下前端展示 enrolledStudentCount 更直观，这里仍返回全局值 */
    private long studentCount;

    private long teacherCount;

    /** 有效选课人次 */
    private long enrollmentCount;

    /** 有效选课覆盖的学生人数（去重） */
    private long enrolledStudentCount;

    /** 范围内课程的总容量与已用容量 */
    private long totalCapacity;

    private long usedCapacity;

    private long gradeCount;

    private long passedGradeCount;

    /** 容量利用率百分比，保留一位小数 */
    private double capacityUtilization;

    /** 成绩及格率百分比，保留一位小数 */
    private double gradePassRate;

    private List<DepartmentStat> departments;

    private List<CourseStat> topCourses;
}
