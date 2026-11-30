package com.example.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.course.dto.CoursePrerequisiteRow;
import com.example.course.entity.CoursePrerequisite;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

public interface CoursePrerequisiteMapper extends BaseMapper<CoursePrerequisite> {

    /**
     * 批量取多门课程的先修课（一次查询，供列表装配使用，避免每门课查一次）。
     */
    @Select("<script>"
            + "SELECT p.course_id AS courseId, c.id AS prerequisiteId, c.course_code AS courseCode, c.name AS name "
            + "FROM course_prerequisite p "
            + "JOIN course c ON c.id = p.prerequisite_course_id AND c.deleted = 0 "
            + "WHERE p.course_id IN "
            + "<foreach collection='courseIds' item='id' open='(' separator=',' close=')'>#{id}</foreach> "
            + "ORDER BY p.course_id, c.id"
            + "</script>")
    List<CoursePrerequisiteRow> selectRowsByCourseIds(@Param("courseIds") Collection<Long> courseIds);
}
