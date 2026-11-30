package com.example.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.course.entity.CourseSchedule;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface CourseScheduleMapper extends BaseMapper<CourseSchedule> {

    /**
     * 查询目标课程与该学生已选课程的上课时间冲突，返回冲突课程的课程名；没有冲突返回 null。
     *
     * <p>替代原先「查目标课表 → 查已选课程 → 查已选课表 → 双重循环比较」的三次查询，
     * 由数据库一次连接完成区间重叠判定（星期相同 + 节次区间相交 + 周次区间相交）。
     */
    @Select("SELECT c.name "
            + "FROM course_schedule t "
            + "JOIN course_schedule e ON e.course_id <> t.course_id "
            + "  AND e.day_of_week = t.day_of_week "
            + "  AND t.start_section <= e.end_section AND e.start_section <= t.end_section "
            + "  AND t.start_week <= e.end_week AND e.start_week <= t.end_week "
            + "JOIN enrollment en ON en.course_id = e.course_id "
            + "  AND en.student_id = #{studentId} AND en.status = 1 "
            + "JOIN course c ON c.id = e.course_id "
            + "WHERE t.course_id = #{courseId} AND c.deleted = 0 "
            + "LIMIT 1")
    String findConflictCourseName(@Param("studentId") Long studentId, @Param("courseId") Long courseId);
}
