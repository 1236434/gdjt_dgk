package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 课程时间安排（对外展示用），与实体解耦，避免把数据库主键、courseId 等内部字段暴露出去。
 */
@Data
@AllArgsConstructor
public class ScheduleView {

    /** 星期：1-周一 ... 7-周日 */
    private Integer dayOfWeek;

    private Integer startSection;

    private Integer endSection;

    private Integer startWeek;

    private Integer endWeek;

    private String location;
}
