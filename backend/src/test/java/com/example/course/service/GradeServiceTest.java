package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.GradeFormRequest;
import com.example.course.dto.GradeView;
import com.example.course.dto.ScheduleForm;
import com.example.course.entity.User;
import com.example.course.mapper.UserMapper;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 成绩维护规则测试：重复录入、账号角色、及格判定与删除。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class GradeServiceTest {

    @Autowired
    private GradeService gradeService;

    @Autowired
    private AdminCourseService adminCourseService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void duplicateGradeInSameTermShouldBeRejectedButNewTermAllowed() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User student = student("grade_dup_" + suffix);
        Long courseId = adminCourseService.create(course("GRD_" + suffix, "成绩测试课"));

        try {
            Long gradeId = gradeService.create(form(student.getId(), courseId, "2025-2026-1", "75"), "admin", 1L);

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> gradeService.create(form(student.getId(), courseId, "2025-2026-1", "90"), "admin", 1L));
            assertEquals(409, ex.getCode(), "同一学期重复录入应报冲突");

            // 换学期补考 / 重修允许再录一条
            Long retakeId = gradeService.create(form(student.getId(), courseId, "2025-2026-2", "82"), "admin", 1L);
            assertEquals(2, gradeService.listByStudent(student.getId(), null).size());

            // 修改成绩时不能和自己撞唯一键
            gradeService.update(gradeId, form(student.getId(), courseId, "2025-2026-1", "80"), "admin", 1L);
            gradeService.delete(retakeId, "admin", 1L);
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(student.getId());
        }
    }

    @Test
    void gradeShouldOnlyBeAllowedForStudentsAndExistingCourses() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User teacher = user("grade_t_" + suffix, "teacher", "张老师");
        Long courseId = adminCourseService.create(course("GRD_C_" + suffix, "成绩角色测试课"));

        try {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> gradeService.create(form(teacher.getId(), courseId, "", "80"), "admin", 1L));
            assertEquals(400, ex.getCode());
            assertTrue(ex.getMessage().contains("学生"), ex.getMessage());

            User student = user("grade_s_" + suffix, "student", "李同学");
            try {
                BusinessException missingCourse = assertThrows(BusinessException.class,
                        () -> gradeService.create(form(student.getId(), courseId + 999999, "", "80"), "admin", 1L));
                assertEquals(400, missingCourse.getCode());
                assertTrue(missingCourse.getMessage().contains("课程"), missingCourse.getMessage());
            } finally {
                testDatabaseSupport.purgeUsers(student.getId());
            }
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(teacher.getId());
        }
    }

    @Test
    void updateShouldRefreshPassedFlagAndDeleteShouldRemoveGrade() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User student = student("grade_upd_" + suffix);
        Long courseId = adminCourseService.create(course("GRD_U_" + suffix, "成绩修改测试课"));

        try {
            Long gradeId = gradeService.create(form(student.getId(), courseId, "", "59"), "admin", 1L);
            GradeView created = gradeService.listByStudent(student.getId(), null).get(0);
            assertFalse(created.isPassed(), "59 分不应算及格");

            gradeService.update(gradeId, form(student.getId(), courseId, "", "61"), "admin", 1L);
            GradeView updated = gradeService.listByStudent(student.getId(), null).get(0);
            assertTrue(updated.isPassed(), "改到 61 分后应算及格");

            gradeService.delete(gradeId, "admin", 1L);
            assertTrue(gradeService.listByStudent(student.getId(), null).isEmpty());

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> gradeService.delete(gradeId, "admin", 1L));
            assertEquals(404, ex.getCode());
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(student.getId());
        }
    }

    @Test
    void searchStudentsShouldMatchUsernameOrName() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User student = user("grade_search_" + suffix, "student", "搜索测试同学");

        try {
            List<?> byUsername = gradeService.searchStudents("grade_search_" + suffix);
            assertEquals(1, byUsername.size());

            List<?> byName = gradeService.searchStudents("搜索测试同学");
            assertFalse(byName.isEmpty());
        } finally {
            testDatabaseSupport.purgeUsers(student.getId());
        }
    }

    private GradeFormRequest form(Long studentId, Long courseId, String term, String score) {
        GradeFormRequest request = new GradeFormRequest();
        request.setStudentId(studentId);
        request.setCourseId(courseId);
        request.setTerm(term);
        request.setScore(new BigDecimal(score));
        return request;
    }

    private CourseFormRequest course(String code, String name) {
        CourseFormRequest request = new CourseFormRequest();
        request.setCourseCode(code);
        request.setName(name);
        request.setTeacher("测试教师");
        request.setDepartment("测试院系");
        request.setCredit(BigDecimal.ONE);
        request.setCapacity(10);
        request.setStatus(1);

        ScheduleForm schedule = new ScheduleForm();
        schedule.setDayOfWeek(5);
        schedule.setStartSection(1);
        schedule.setEndSection(2);
        schedule.setStartWeek(1);
        schedule.setEndWeek(16);
        schedule.setLocation("测试教室");
        request.setSchedules(List.of(schedule));
        return request;
    }

    private User student(String username) {
        return user(username, "student", "成绩测试学生");
    }

    private User user(String username, String role, String name) {
        User user = new User();
        user.setUsername(username);
        user.setPassword("test-only");
        user.setName(name);
        user.setRole(role);
        user.setDepartment("测试院系");
        userMapper.insert(user);
        return user;
    }
}
