package com.example.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.course.entity.Course;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface CourseMapper extends BaseMapper<Course> {

    /**
     * 系统里出现过的学期列表（含已软删除的课程），倒序返回最新学期在前，供前端学期下拉使用。
     *
     * <p>用 distinct 而不是单独的学期表：学期就是课程的一个维度，
     * 建一张只有学期的表反而要处理「课程先建、学期后补」的同步问题。
     */
    @Select("SELECT DISTINCT term FROM course WHERE term <> '' ORDER BY term DESC")
    List<String> selectTerms();
}
