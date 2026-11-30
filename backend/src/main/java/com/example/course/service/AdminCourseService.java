package com.example.course.service;

import com.example.course.common.PageResult;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.CourseView;
import com.example.course.dto.StudentEnrollmentItem;
import com.example.course.dto.TeacherOption;

import java.util.List;

/**
 * 教务端课程管理接口。
 */
public interface AdminCourseService {

    /**
     * 分页查询课程（含时间安排、先修课程）。
     *
     * @param term   学期，为空表示全部学期（教务端通常要跨学期查看）
     * @param role   当前用户角色：admin 看全部，teacher 只看自己授课的课程
     * @param userId 当前用户 ID，teacher 角色时用于解析授课教师
     */
    PageResult<CourseView> list(String keyword, String department, String term, String role, Long userId,
                                int pageNum, int pageSize);

    /**
     * 可选的授课教师账号列表（role = teacher），供教务端下拉选择。
     */
    List<TeacherOption> listTeachers();

    /**
     * 新增课程及其时间安排、先修课程，返回新课程 ID。
     */
    Long create(CourseFormRequest request);

    /**
     * 编辑课程及其时间安排、先修课程。
     */
    void update(Long courseId, CourseFormRequest request);

    /**
     * 开启 / 关闭选课。
     */
    void updateStatus(Long courseId, Integer status);

    /**
     * 删除课程：软删除课程本身并取消其全部有效选课，
     * 选课记录保留为「已退选」，历史可追溯。
     */
    void delete(Long courseId);

    /**
     * 查看某门课程的选课名单。管理员可看任意课程，教师只能看自己授课的课程。
     */
    List<StudentEnrollmentItem> listEnrollments(Long courseId, String role, Long userId);
}
