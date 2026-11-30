package com.example.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 课程成绩：同一学生同一门课每个学期一条，重修可以有多条，先修课判定取最高分。
 */
@Data
@TableName("course_grade")
public class CourseGrade implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long studentId;

    private Long courseId;

    /** 学期，如 2025-2026-1；空串表示未标注 */
    private String term;

    /** 百分制成绩 */
    private BigDecimal score;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
