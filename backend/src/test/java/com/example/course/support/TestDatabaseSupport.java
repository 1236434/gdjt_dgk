package com.example.course.support;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 测试辅助：物理删除测试数据。
 *
 * <p>业务代码里的删除是软删除（{@code deleted = id}），测试如果沿用会把垃圾数据一直留在库里，
 * 所以清理走原生 SQL。课程的时间安排、选课记录、先修关系由外键 ON DELETE CASCADE 一并清掉。
 */
@Component
@RequiredArgsConstructor
public class TestDatabaseSupport {

    private final JdbcTemplate jdbcTemplate;

    public void purgeCourses(Long... courseIds) {
        for (Long courseId : courseIds) {
            if (courseId != null) {
                jdbcTemplate.update("DELETE FROM course WHERE id = ?", courseId);
            }
        }
    }

    /**
     * 按院系批量清理，用于分页测试里「批量造 25 条数据」后的统一回收。
     */
    public int purgeCoursesByDepartment(String department) {
        return jdbcTemplate.update("DELETE FROM course WHERE department = ?", department);
    }

    public void purgeUsers(Long... userIds) {
        for (Long userId : userIds) {
            if (userId != null) {
                // enrollment 有 ON DELETE CASCADE，course.teacher_id 是 ON DELETE SET NULL
                jdbcTemplate.update("DELETE FROM `user` WHERE id = ?", userId);
            }
        }
    }
}
