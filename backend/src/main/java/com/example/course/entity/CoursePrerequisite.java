package com.example.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 课程先修关系：courseId 这门课要求先修 prerequisiteCourseId。
 */
@Data
@TableName("course_prerequisite")
public class CoursePrerequisite implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long courseId;

    private Long prerequisiteCourseId;
}
