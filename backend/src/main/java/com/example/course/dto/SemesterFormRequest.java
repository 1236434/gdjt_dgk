package com.example.course.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 新增学期。
 *
 * <p>{@code term} 在这里才必填（由服务层校验非空），更新时学期是路径参数、不允许改，
 * 所以拆成两个 DTO 而不是一个「字段全都可选」的万能对象。
 */
@Data
public class SemesterFormRequest {

    @Pattern(regexp = "^\\d{4}-\\d{4}-[1-3]$", message = "学期格式不合法，应为 2025-2026-1")
    private String term;

    /** 自定义展示名，留空则按学期编码自动生成 */
    @Size(max = 64, message = "学期名称不能超过 64 个字符")
    private String name;

    private LocalDate startDate;

    private LocalDate endDate;
}
