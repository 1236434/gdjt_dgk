package com.example.course.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 编辑学期：学期编码不可改（它是课程 / 成绩表里的外键值），只能改名称与起止日期。
 */
@Data
public class SemesterUpdateRequest {

    @Size(max = 64, message = "学期名称不能超过 64 个字符")
    private String name;

    private LocalDate startDate;

    private LocalDate endDate;
}
