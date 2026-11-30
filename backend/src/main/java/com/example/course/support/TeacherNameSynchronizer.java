package com.example.course.support;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.course.entity.Course;
import com.example.course.mapper.CourseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 同步课程上的教师姓名冗余列。
 *
 * <p>{@code course.teacher} 是给列表和看板直接展示用的姓名副本（不 JOIN {@code user}，
 * 避免每次列表查询都关联用户表）。教师改名后必须回写这个副本，否则课程列表会一直显示旧姓名。
 *
 * <p>按 {@code teacher_id} 匹配，用户不是教师（没有授课课程）时是一条空更新，不会产生副作用。
 */
@Component
@RequiredArgsConstructor
public class TeacherNameSynchronizer {

    private final CourseMapper courseMapper;

    /**
     * 把该用户名下全部课程的 {@code teacher} 列改成新姓名。
     *
     * @param teacherId 教师账号 id（对应 {@code course.teacher_id}）
     * @param newName   新姓名
     */
    public void sync(Long teacherId, String newName) {
        if (teacherId == null || newName == null || newName.isBlank()) {
            return;
        }
        courseMapper.update(null, new LambdaUpdateWrapper<Course>()
                .eq(Course::getTeacherId, teacherId)
                .set(Course::getTeacher, newName.trim()));
    }
}
