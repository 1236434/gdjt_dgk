package com.example.course.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 教务端新增 / 编辑课程的请求体。
 */
@Data
public class CourseFormRequest {

    @NotBlank(message = "课程编号不能为空")
    @Size(max = 32, message = "课程编号不能超过 32 个字符")
    private String courseCode;

    /**
     * 开课学期，如 2025-2026-1。留空表示当前学期（由 course.selection.current-term 决定）。
     */
    @Size(max = 20, message = "学期不能超过 20 个字符")
    private String term;

    @NotBlank(message = "课程名称不能为空")
    @Size(max = 100, message = "课程名称不能超过 100 个字符")
    private String name;

    @NotBlank(message = "授课教师不能为空")
    @Size(max = 64, message = "授课教师不能超过 64 个字符")
    private String teacher;

    /**
     * 绑定的授课教师账号 ID，可为空（教师尚未开通系统账号时只填姓名）。
     * 传了该字段时，以账号里的姓名为准，避免 teacher 与 teacher_id 对不上。
     */
    @Positive(message = "授课教师ID必须为正数")
    private Long teacherId;

    @NotBlank(message = "开课院系不能为空")
    @Size(max = 100, message = "开课院系不能超过 100 个字符")
    private String department;

    @NotNull(message = "学分不能为空")
    @DecimalMin(value = "0.5", message = "学分不能小于 0.5")
    @DecimalMax(value = "20.0", message = "学分不能大于 20")
    private BigDecimal credit;

    @NotNull(message = "课程容量不能为空")
    @Min(value = 1, message = "课程容量不能小于 1")
    @Max(value = 10000, message = "课程容量不能大于 10000")
    private Integer capacity;

    @NotNull(message = "选课状态不能为空")
    @Min(value = 0, message = "选课状态只能是 0 或 1")
    @Max(value = 1, message = "选课状态只能是 0 或 1")
    private Integer status;

    @Valid
    @NotEmpty(message = "至少需要一条上课时间安排")
    @Size(max = 10, message = "上课时间安排最多 10 条")
    private List<ScheduleForm> schedules;

    /** 先修课程 ID 列表，可为空表示没有先修要求 */
    @Size(max = 20, message = "先修课程最多 20 门")
    private List<@Positive(message = "先修课程ID必须为正数") Long> prerequisiteIds;
}
