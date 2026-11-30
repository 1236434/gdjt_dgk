package com.example.course.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 教务端维护课程时提交的单条上课时间安排。
 */
@Data
public class ScheduleForm {

    @NotNull(message = "星期不能为空")
    @Min(value = 1, message = "星期必须在 1-7 之间")
    @Max(value = 7, message = "星期必须在 1-7 之间")
    private Integer dayOfWeek;

    @NotNull(message = "开始节次不能为空")
    @Min(value = 1, message = "开始节次不能小于 1")
    @Max(value = 20, message = "开始节次不能大于 20")
    private Integer startSection;

    @NotNull(message = "结束节次不能为空")
    @Min(value = 1, message = "结束节次不能小于 1")
    @Max(value = 20, message = "结束节次不能大于 20")
    private Integer endSection;

    @NotNull(message = "开始周次不能为空")
    @Min(value = 1, message = "开始周次不能小于 1")
    @Max(value = 30, message = "开始周次不能大于 30")
    private Integer startWeek;

    @NotNull(message = "结束周次不能为空")
    @Min(value = 1, message = "结束周次不能小于 1")
    @Max(value = 30, message = "结束周次不能大于 30")
    private Integer endWeek;

    @NotBlank(message = "上课地点不能为空")
    @Size(max = 100, message = "上课地点不能超过 100 个字符")
    private String location;
}
