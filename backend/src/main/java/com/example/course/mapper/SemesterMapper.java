package com.example.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.course.entity.Semester;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface SemesterMapper extends BaseMapper<Semester> {

    /**
     * 该学期下有多少门课程。
     *
     * <p>必须手写 SQL：{@code course} 上有逻辑删除，MyBatis-Plus 会自动追加 {@code deleted = 0}，
     * 但「学期还能不能删」的判定要把已软删除的课程也算进去 —— 那些课的成绩还挂在这个学期上。
     */
    @Select("SELECT COUNT(*) FROM course WHERE term = #{term}")
    long countCoursesIncludingDeleted(@Param("term") String term);

    /**
     * 该学期下有多少条成绩记录。成绩的 term 是自由文本，可能早于学期字典就存在了。
     */
    @Select("SELECT COUNT(*) FROM course_grade WHERE term = #{term}")
    long countGrades(@Param("term") String term);
}
