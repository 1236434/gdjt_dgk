package com.example.course.service;

import com.example.course.common.PageResult;
import com.example.course.dto.CourseView;

import java.util.List;

public interface CourseService {

    /**
     * 分页查询课程列表（含上课时间安排），固定按学期过滤。
     *
     * @param keyword    课程名称 / 课程编号 / 教师，模糊匹配，可为空
     * @param department 开课院系，精确匹配，可为空
     * @param term       学期，为空表示当前学期
     * @param pageNum    页码，从 1 开始
     * @param pageSize   每页条数
     */
    PageResult<CourseView> list(String keyword, String department, String term, int pageNum, int pageSize);

    /**
     * 可供筛选的学期列表，当前学期一定在第一位。
     */
    List<String> listTerms();
}
