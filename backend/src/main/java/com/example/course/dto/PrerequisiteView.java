package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 课程先修关系对外展示：只暴露课程标识与名称，不暴露关系表主键。
 */
@Data
@AllArgsConstructor
public class PrerequisiteView {

    private Long id;

    private String courseCode;

    private String name;
}
