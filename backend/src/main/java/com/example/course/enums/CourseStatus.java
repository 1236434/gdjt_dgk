package com.example.course.enums;

/**
 * 课程选课状态，与 course.status 字段对应。
 */
public enum CourseStatus {

    OPEN(1, "开放选课"),
    CLOSED(0, "关闭选课");

    private final int value;
    private final String description;

    CourseStatus(int value, String description) {
        this.value = value;
        this.description = description;
    }

    public int getValue() {
        return value;
    }

    public String getDescription() {
        return description;
    }
}
