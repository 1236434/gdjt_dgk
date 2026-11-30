package com.example.course.mapper;

import com.example.course.dto.DepartmentStat;
import com.example.course.dto.StatsSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;

/**
 * 看板聚合查询。所有查询都接受两个范围条件：
 *
 * <ul>
 *   <li>teacherId：为空看全局，非空只看该教师授课课程</li>
 *   <li>terms：学期列表，为空表示不限；当前学期会包含空学期（老数据兼容）</li>
 * </ul>
 */
@Mapper
public interface StatsMapper {

    /** 课程范围条件，供各查询复用 */
    String COURSE_SCOPE = " c.deleted = 0 "
            + "<if test='terms != null and terms.size() > 0'>"
            + "  AND c.term IN <foreach collection='terms' item='t' open='(' separator=',' close=')'>#{t}</foreach> "
            + "</if>"
            + "<if test='teacherId != null'> AND c.teacher_id = #{teacherId} </if>";

    @Select("<script>"
            + "SELECT "
            + " (SELECT COUNT(*) FROM course c WHERE" + COURSE_SCOPE + ") AS courseCount, "
            + " (SELECT COUNT(*) FROM course c WHERE c.status = 1 AND" + COURSE_SCOPE + ") AS openCourseCount, "
            + " (SELECT COUNT(*) FROM `user` WHERE role = 'student') AS studentCount, "
            + " (SELECT COUNT(*) FROM `user` WHERE role = 'teacher') AS teacherCount, "
            + " (SELECT COUNT(*) FROM enrollment e JOIN course c ON c.id = e.course_id "
            + "    WHERE e.status = 1 AND" + COURSE_SCOPE + ") AS enrollmentCount, "
            + " (SELECT COUNT(*) FROM (SELECT DISTINCT e.student_id FROM enrollment e "
            + "    JOIN course c ON c.id = e.course_id WHERE e.status = 1 AND" + COURSE_SCOPE + ") t) "
            + "    AS enrolledStudentCount, "
            + " (SELECT COALESCE(SUM(c.capacity), 0) FROM course c WHERE" + COURSE_SCOPE + ") AS totalCapacity, "
            + " (SELECT COALESCE(SUM(c.selected_count), 0) FROM course c WHERE" + COURSE_SCOPE + ") AS usedCapacity, "
            + " (SELECT COUNT(*) FROM course_grade g JOIN course c ON c.id = g.course_id "
            + "    WHERE" + COURSE_SCOPE + ") AS gradeCount, "
            + " (SELECT COUNT(*) FROM course_grade g JOIN course c ON c.id = g.course_id "
            + "    WHERE g.score >= #{passingScore} AND" + COURSE_SCOPE + ") AS passedGradeCount"
            + "</script>")
    StatsSummaryRow selectSummary(@Param("teacherId") Long teacherId,
                                  @Param("terms") List<String> terms,
                                  @Param("passingScore") BigDecimal passingScore);

    @Select("<script>"
            + "SELECT c.department AS department, COUNT(*) AS courseCount, "
            + "       COALESCE(SUM(c.selected_count), 0) AS enrollmentCount, "
            + "       COALESCE(SUM(c.capacity), 0) AS capacity "
            + "FROM course c WHERE" + COURSE_SCOPE
            + " GROUP BY c.department ORDER BY courseCount DESC, c.department ASC"
            + "</script>")
    List<DepartmentStat> selectDepartmentStats(@Param("teacherId") Long teacherId,
                                               @Param("terms") List<String> terms);

    @Select("<script>"
            + "SELECT c.id AS courseId, c.course_code AS courseCode, c.name AS name, c.teacher AS teacher, "
            + "       c.credit AS credit, c.capacity AS capacity, c.selected_count AS selectedCount, 0 AS utilization "
            + "FROM course c WHERE" + COURSE_SCOPE
            + " ORDER BY c.selected_count DESC, c.id ASC LIMIT #{limit}"
            + "</script>")
    List<com.example.course.dto.CourseStat> selectTopCourses(@Param("teacherId") Long teacherId,
                                                             @Param("terms") List<String> terms,
                                                             @Param("limit") int limit);
}
