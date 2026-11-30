package com.example.course.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 教务端查看某门课程选课名单时返回的一条记录。
 */
@Data
public class StudentEnrollmentItem {

    private Long studentId;

    private String username;

    private String name;

    private String department;

    /** 选课时间 */
    private LocalDateTime createdAt;
}
