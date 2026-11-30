package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.GradeFormRequest;
import com.example.course.dto.ScheduleForm;
import com.example.course.dto.UpdateProfileRequest;
import com.example.course.dto.UserFormRequest;
import com.example.course.entity.User;
import com.example.course.mapper.CourseMapper;
import com.example.course.mapper.UserMapper;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 用户管理：新增账号、重置密码、禁用保护、有业务数据时禁止改角色。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class UserAdminServiceTest {

    @Autowired
    private UserAdminService userAdminService;

    @Autowired
    private AuthService authService;

    @Autowired
    private GradeService gradeService;

    @Autowired
    private AdminCourseService adminCourseService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void createShouldRejectDuplicateUsernameAndResetPasswordShouldWork() {
        String username = "user_" + System.currentTimeMillis();
        UserFormRequest request = form(username, "student", "Test1234");

        Long id = userAdminService.create(request);
        try {
            BusinessException duplicate = assertThrows(BusinessException.class,
                    () -> userAdminService.create(form(username, "teacher", "Test1234")));
            assertEquals(409, duplicate.getCode());

            userAdminService.resetPassword(id, passwordRequest("Abcdef12"));
            assertNotNull(authService.login(login(username, "Abcdef12")).getToken());
        } finally {
            testDatabaseSupport.purgeUsers(id);
        }
    }

    @Test
    void adminCannotDisableSelfOrLastEnabledAdmin() {
        User admin = userMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                .eq(User::getUsername, "admin"));
        assertNotNull(admin, "演示数据里应有 admin 账号");

        BusinessException self = assertThrows(BusinessException.class,
                () -> userAdminService.updateStatus(admin.getId(), 0, admin.getId()));
        assertEquals(400, self.getCode());
        assertTrue(self.getMessage().contains("当前登录账号"), self.getMessage());

        Long enabledAdmins = userMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                        .eq(User::getRole, "admin")
                        .eq(User::getStatus, 1));
        // 只有系统里确实只剩一个管理员时，这条保护才会触发；否则跳过，避免依赖具体数据量
        Assumptions.assumeTrue(enabledAdmins != null && enabledAdmins == 1);
        BusinessException last = assertThrows(BusinessException.class,
                () -> userAdminService.updateStatus(admin.getId(), 0, admin.getId() + 1));
        assertEquals(409, last.getCode());
        assertTrue(last.getMessage().contains("管理员"), last.getMessage());
    }

    @Test
    void roleChangeShouldBeRejectedWhenUserHasBusinessData() {
        String suffix = String.valueOf(System.currentTimeMillis());
        String username = "role_" + suffix;
        Long userId = userAdminService.create(form(username, "student", "Test1234"));
        Long courseId = adminCourseService.create(course("ROLE_" + suffix, "角色测试课"));

        try {
            GradeFormRequest grade = new GradeFormRequest();
            grade.setStudentId(userId);
            grade.setCourseId(courseId);
            grade.setTerm("2025-2026-1");
            grade.setScore(new BigDecimal("75"));
            gradeService.create(grade, "admin", 1L);

            UserFormRequest promote = form(username, "teacher", "Test1234");
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> userAdminService.update(userId, promote));
            assertEquals(409, ex.getCode());
            assertTrue(ex.getMessage().contains("不能修改角色"), ex.getMessage());
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(userId);
        }
    }

    @Test
    void teacherRenameShouldSyncCourseTeacherName() {
        String suffix = String.valueOf(System.currentTimeMillis());
        String username = "rename_" + suffix;
        Long teacherId = userAdminService.create(form(username, "teacher", "Test1234"));

        CourseFormRequest courseRequest = course("RENAME_" + suffix, "改名同步测试课");
        courseRequest.setTeacherId(teacherId);
        Long courseId = adminCourseService.create(courseRequest);

        try {
            // 课程列表展示的是 course.teacher 这个姓名副本，管理员改名后必须跟着变
            UserFormRequest renamed = form(username, "teacher", "Test1234");
            renamed.setName("改名后的教师");
            userAdminService.update(teacherId, renamed);
            assertEquals("改名后的教师", courseMapper.selectById(courseId).getTeacher());

            // 教师自己在个人中心改名，同样要同步
            UpdateProfileRequest profile = new UpdateProfileRequest();
            profile.setName("教师自己改的名字");
            profile.setDepartment("计算机学院");
            authService.updateProfile(teacherId, profile);
            assertEquals("教师自己改的名字", courseMapper.selectById(courseId).getTeacher());
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(teacherId);
        }
    }

    @Test
    void weakPasswordShouldBeRejected() {
        String username = "weak_" + System.currentTimeMillis();

        // 纯数字（学号、生日这类）直接拒绝
        BusinessException digitsOnly = assertThrows(BusinessException.class,
                () -> userAdminService.create(form(username, "student", "12345678")));
        assertEquals(400, digitsOnly.getCode());
        assertTrue(digitsOnly.getMessage().contains("字母和数字"), digitsOnly.getMessage());

        Long id = userAdminService.create(form(username, "student", "Test1234"));
        try {
            BusinessException tooShort = assertThrows(BusinessException.class,
                    () -> userAdminService.resetPassword(id, passwordRequest("Ab1")));
            assertEquals(400, tooShort.getCode());
        } finally {
            testDatabaseSupport.purgeUsers(id);
        }
    }

    private com.example.course.dto.PasswordResetRequest passwordRequest(String password) {
        com.example.course.dto.PasswordResetRequest request = new com.example.course.dto.PasswordResetRequest();
        request.setNewPassword(password);
        return request;
    }

    private com.example.course.dto.LoginRequest login(String username, String password) {
        com.example.course.dto.LoginRequest request = new com.example.course.dto.LoginRequest();
        request.setUsername(username);
        request.setPassword(password);
        return request;
    }

    private UserFormRequest form(String username, String role, String password) {
        UserFormRequest request = new UserFormRequest();
        request.setUsername(username);
        request.setName("用户管理测试");
        request.setRole(role);
        request.setDepartment("测试院系");
        request.setPassword(password);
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
        schedule.setDayOfWeek(6);
        schedule.setStartSection(1);
        schedule.setEndSection(2);
        schedule.setStartWeek(1);
        schedule.setEndWeek(16);
        schedule.setLocation("测试教室");
        request.setSchedules(List.of(schedule));
        return request;
    }
}
