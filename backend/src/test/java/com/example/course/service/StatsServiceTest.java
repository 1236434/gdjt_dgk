package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.StatsOverview;
import com.example.course.entity.User;
import com.example.course.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 数据看板：管理员全局统计、教师按课程隔离、学生无权访问。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class StatsServiceTest {

    @Autowired
    private StatsService statsService;

    @Autowired
    private UserMapper userMapper;

    @Test
    void adminOverviewShouldReturnGlobalNumbers() {
        StatsOverview overview = statsService.getOverview("admin", 1L, null);

        assertTrue(overview.getCourseCount() > 0, "演示数据里至少有课程");
        assertTrue(overview.getStudentCount() > 0);
        assertFalse(overview.getDepartments().isEmpty());
        assertTrue(overview.getCapacityUtilization() >= 0 && overview.getCapacityUtilization() <= 100);
        assertTrue(overview.getGradePassRate() >= 0 && overview.getGradePassRate() <= 100);
        assertTrue(overview.getTopCourses().size() <= 8);
    }

    @Test
    void teacherOverviewShouldBeScopedToOwnCourses() {
        User teacher = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                        .eq(User::getUsername, "teacher1"));
        assertNotNull(teacher);

        StatsOverview adminView = statsService.getOverview("admin", 1L, null);
        StatsOverview teacherView = statsService.getOverview("teacher", teacher.getId(), null);

        assertTrue(teacherView.getCourseCount() <= adminView.getCourseCount());
        assertTrue(teacherView.getEnrollmentCount() <= adminView.getEnrollmentCount());
        assertTrue(teacherView.getTotalCapacity() <= adminView.getTotalCapacity());
    }

    @Test
    void studentShouldNotAccessOverview() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> statsService.getOverview("student", 1L, null));
        assertEquals(403, ex.getCode());
    }
}
