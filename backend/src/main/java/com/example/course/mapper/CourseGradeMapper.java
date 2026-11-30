package com.example.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.course.dto.GradeAttempt;
import com.example.course.dto.GradeRow;
import com.example.course.dto.MissingPrerequisiteRow;
import com.example.course.entity.CourseGrade;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;

public interface CourseGradeMapper extends BaseMapper<CourseGrade> {

    /**
     * 成绩联表查询的公共列。课程不追加 deleted = 0：课程软删除后成绩仍要能查到，否则历史记录会「消失」。
     */
    String GRADE_COLUMNS = "SELECT g.id AS id, g.student_id AS studentId, u.username AS studentUsername, "
            + "u.name AS studentName, g.course_id AS courseId, c.course_code AS courseCode, "
            + "c.name AS courseName, c.credit AS credit, g.term AS term, g.score AS score, "
            + "g.created_at AS createdAt "
            + "FROM course_grade g "
            + "JOIN `user` u ON u.id = g.student_id "
            + "JOIN course c ON c.id = g.course_id ";

    /**
     * 公共筛选条件。teacherId 非空时只返回该教师授课课程的成绩（教师端数据隔离）。
     */
    String GRADE_FILTERS = "<where>"
            + "<if test='studentKeyword != null and studentKeyword != \"\"'>"
            + "  AND (u.username LIKE CONCAT('%', #{studentKeyword}, '%') "
            + "       OR u.name LIKE CONCAT('%', #{studentKeyword}, '%')) "
            + "</if>"
            + "<if test='courseKeyword != null and courseKeyword != \"\"'>"
            + "  AND (c.name LIKE CONCAT('%', #{courseKeyword}, '%') "
            + "       OR c.course_code LIKE CONCAT('%', #{courseKeyword}, '%')) "
            + "</if>"
            + "<if test='term != null and term != \"\"'> AND g.term = #{term} </if>"
            + "<if test='teacherId != null'> AND c.teacher_id = #{teacherId} </if>"
            + "</where>";

    /**
     * 某学生在某个课程编号上的修读历史（跨学期合并）：成绩条数与历史最高分。
     *
     * <p>按 course_code 关联而不是 course_id：同一门课每学期是一条新的 course 记录，
     * 按 id 统计会把「跨学期重修」误判成首次修读。
     *
     * <p>不过滤 {@code c.deleted = 0}：旧学期的开课记录被软删除后，成绩依然证明这门课修过，
     * 否则重修判定会突然倒退回「首次修读」。
     */
    @Select("SELECT COUNT(*) AS attemptCount, MAX(g.score) AS bestScore "
            + "FROM course_grade g JOIN course c ON c.id = g.course_id "
            + "WHERE g.student_id = #{studentId} AND c.course_code = #{courseCode}")
    GradeAttempt selectAttemptHistory(@Param("studentId") Long studentId,
                                      @Param("courseCode") String courseCode);

    /**
     * 该学生修读过的全部课程编号（有任何成绩记录即算），用于「我的已选课程」打重修标记。
     */
    @Select("SELECT DISTINCT c.course_code "
            + "FROM course_grade g JOIN course c ON c.id = g.course_id "
            + "WHERE g.student_id = #{studentId}")
    List<String> selectAttemptedCourseCodes(@Param("studentId") Long studentId);

    /**
     * 该学生缺少的先修课：先修课成绩的最高分低于及格线（或完全没有成绩）。
     *
     * <p>用 LEFT JOIN + MAX(score) 一次拿到「最高分」和「是否缺项」，比 EXISTS 子查询多一个字段，
     * 但错误提示可以说清是「未修」还是「修了但没及格」，学生知道下一步该做什么。
     */
    @Select("SELECT c.name AS name, MAX(t.bestScore) AS bestScore "
            + "FROM course_prerequisite p "
            + "JOIN course c ON c.id = p.prerequisite_course_id AND c.deleted = 0 "
            + "LEFT JOIN ("
            + "  SELECT c2.course_code AS courseCode, MAX(g.score) AS bestScore "
            + "  FROM course_grade g JOIN course c2 ON c2.id = g.course_id "
            + "  WHERE g.student_id = #{studentId} "
            + "  GROUP BY c2.course_code"
            + ") t ON t.courseCode = c.course_code "
            + "WHERE p.course_id = #{courseId} "
            + "GROUP BY c.id, c.name, c.course_code "
            + "HAVING MAX(t.bestScore) IS NULL OR MAX(t.bestScore) < #{passScore} "
            + "ORDER BY c.id")
    List<MissingPrerequisiteRow> selectMissingPrerequisites(@Param("studentId") Long studentId,
                                                            @Param("courseId") Long courseId,
                                                            @Param("passScore") BigDecimal passScore);

    /**
     * 教务端成绩列表：按学生、课程关键字筛选，分页由 MyBatis-Plus 分页插件生成。
     */
    @Select("<script>" + GRADE_COLUMNS + GRADE_FILTERS + "ORDER BY g.id DESC</script>")
    IPage<GradeRow> selectGradePage(Page<GradeRow> page,
                                    @Param("studentKeyword") String studentKeyword,
                                    @Param("courseKeyword") String courseKeyword,
                                    @Param("term") String term,
                                    @Param("teacherId") Long teacherId);

    /**
     * 导出用：与列表同样的筛选条件，但不分页。
     */
    @Select("<script>" + GRADE_COLUMNS + GRADE_FILTERS + "ORDER BY g.id DESC</script>")
    List<GradeRow> selectRowsForExport(@Param("studentKeyword") String studentKeyword,
                                       @Param("courseKeyword") String courseKeyword,
                                       @Param("term") String term,
                                       @Param("teacherId") Long teacherId);

    /**
     * 学生自己的成绩，按录入顺序倒序。
     */
    @Select("<script>"
            + "SELECT g.id AS id, g.student_id AS studentId, u.username AS studentUsername, u.name AS studentName, "
            + "g.course_id AS courseId, c.course_code AS courseCode, c.name AS courseName, c.credit AS credit, "
            + "g.term AS term, g.score AS score, g.created_at AS createdAt "
            + "FROM course_grade g "
            + "JOIN `user` u ON u.id = g.student_id "
            + "JOIN course c ON c.id = g.course_id "
            + "WHERE g.student_id = #{studentId} "
            + "<if test=\"term != null and term != ''\"> AND g.term = #{term} </if>"
            + "ORDER BY g.id DESC</script>")
    List<GradeRow> selectRowsByStudent(@Param("studentId") Long studentId,
                                       @Param("term") String term);
}
