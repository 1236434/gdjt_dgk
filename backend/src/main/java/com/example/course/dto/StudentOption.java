package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 教务端「学生」下拉选项，录入成绩时按学号 / 姓名远程搜索。
 */
@Data
@AllArgsConstructor
public class StudentOption {

    private Long id;

    private String username;

    private String name;

    private String department;
}
