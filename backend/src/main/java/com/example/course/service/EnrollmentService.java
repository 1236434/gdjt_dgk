package com.example.course.service;

import com.example.course.dto.CourseView;
import com.example.course.dto.EnrollmentPolicy;

import java.util.List;

/**
 * 选课业务接口。
 */
public interface EnrollmentService {

    /**
     * 学生选课。
     */
    void enroll(Long studentId, Long courseId);

    /**
     * 学生退课。
     */
    void cancel(Long studentId, Long courseId);

    /**
     * 查询学生已选课程（含上课时间安排、先修课程）。
     *
     * @param term 学期，为空表示当前学期；传历史学期可回看往期选课
     */
    List<CourseView> getMyCourses(Long studentId, String term);

    /**
     * 当前选课 / 退课规则，供前端提前提示。
     */
    EnrollmentPolicy getPolicy();
}
