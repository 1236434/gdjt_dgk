package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class TimetableItem {

    private String courseName;

    private Integer dayOfWeek;

    private Integer startSection;

    private Integer endSection;

    private String location;

    private Integer startWeek;

    private Integer endWeek;
}
