package com.example.course.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 教务端录入 / 修改成绩的请求体。
 */
@Data
public class GradeFormRequest {

    @NotNull(message = "学生不能为空")
    @Positive(message = "学生ID必须为正数")
    private Long studentId;

    @NotNull(message = "课程不能为空")
    @Positive(message = "课程ID必须为正数")
    private Long courseId;

    @Size(max = 32, message = "学期长度不能超过 32 个字符")
    private String term;

    @NotNull(message = "成绩不能为空")
    @DecimalMin(value = "0", message = "成绩不能小于 0")
    @DecimalMax(value = "100", message = "成绩不能大于 100")
    private BigDecimal score;
}
