package com.example.course.dto;

import lombok.Data;

/**
 * 先修关系的平铺查询结果，仅供 {@code CourseViewAssembler} 按 courseId 分组，不直接对外输出。
 */
@Data
public class CoursePrerequisiteRow {

    private Long courseId;

    private Long prerequisiteId;

    private String courseCode;

    private String name;
}
