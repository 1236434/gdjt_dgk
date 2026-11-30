package com.example.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.course.dto.StudentEnrollmentItem;
import com.example.course.entity.Enrollment;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;

public interface EnrollmentMapper extends BaseMapper<Enrollment> {

    /**
     * 统计某学生当前有效选课的总学分，用于选课时校验学分上限。
     * 直接交给数据库聚合，不把课程实体查回内存再累加。
     */
    @Select("<script>"
            + "SELECT COALESCE(SUM(c.credit), 0) "
            + "FROM enrollment e JOIN course c ON c.id = e.course_id AND c.deleted = 0 "
            + "WHERE e.student_id = #{studentId} AND e.status = 1 "
            + "<if test='terms != null and terms.size() > 0'>"
            + " AND c.term IN <foreach collection='terms' item='t' open='(' separator=',' close=')'>#{t}</foreach>"
            + "</if>"
            + "</script>")
    BigDecimal sumActiveCredits(@Param("studentId") Long studentId, @Param("terms") List<String> terms);

    /**
     * 某门课程的有效选课名单（教务端 / 教师端查看）。
     */
    @Select("SELECT u.id AS studentId, u.username, u.name, u.department, e.created_at AS createdAt "
            + "FROM enrollment e JOIN `user` u ON u.id = e.student_id "
            + "WHERE e.course_id = #{courseId} AND e.status = 1 "
            + "ORDER BY e.created_at ASC, e.id ASC")
    List<StudentEnrollmentItem> selectActiveStudents(@Param("courseId") Long courseId);
}
