package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 教务端「授课教师」下拉选项，来源于 user 表中 role = teacher 的账号。
 */
@Data
@AllArgsConstructor
public class TeacherOption {

    private Long id;

    private String username;

    private String name;

    private String department;
}
