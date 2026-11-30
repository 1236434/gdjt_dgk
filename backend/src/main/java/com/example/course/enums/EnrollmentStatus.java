package com.example.course.enums;

/**
 * 选课记录状态，与 enrollment.status 字段对应。
 */
public enum EnrollmentStatus {

    ACTIVE(1, "已选"),
    CANCELLED(0, "已退选");

    private final int value;
    private final String description;

    EnrollmentStatus(int value, String description) {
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
