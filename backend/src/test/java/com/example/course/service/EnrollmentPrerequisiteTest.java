package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.ScheduleForm;
import com.example.course.entity.CourseGrade;
import com.example.course.entity.User;
import com.example.course.mapper.CourseGradeMapper;
import com.example.course.mapper.UserMapper;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 先修课程规则测试。
 *
 * <p>覆盖四件事：没有成绩不能选（选过课也不算）、成绩不及格不能选、及格后可以选、
 * 先修关系不能成环。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "course.selection.max-credits=100"
})
@ActiveProfiles("test")
class EnrollmentPrerequisiteTest {

    @Autowired
    private AdminCourseService adminCourseService;

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private CourseGradeMapper courseGradeMapper;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void enrollShouldBeRejectedWhenPrerequisiteGradeMissingOrFailed() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User student = student("prereq_" + suffix);

        Long basicId = adminCourseService.create(form("PRE_B_" + suffix, "先修基础课", 1));
        Long advancedId = adminCourseService.create(form("PRE_A_" + suffix, "进阶课程", 2, basicId));

        try {
            // 1. 只是选上了先修课、还没有成绩：不算已修，必须拒绝
            enrollmentService.enroll(student.getId(), basicId);
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> enrollmentService.enroll(student.getId(), advancedId));
            assertEquals(409, ex.getCode());
            assertTrue(ex.getMessage().contains("先修基础课"),
                    "提示应包含缺失的先修课程名，实际为：" + ex.getMessage());
            assertTrue(ex.getMessage().contains("未修"),
                    "没有成绩时应提示未修，实际为：" + ex.getMessage());

            // 2. 录入不及格成绩：仍然拒绝，并把最高分告诉学生
            insertGrade(student.getId(), basicId, "2025-2026-1", new BigDecimal("58"));
            ex = assertThrows(BusinessException.class,
                    () -> enrollmentService.enroll(student.getId(), advancedId));
            assertEquals(409, ex.getCode());
            assertTrue(ex.getMessage().contains("58"),
                    "不及格时应提示已有最高分，实际为：" + ex.getMessage());

            // 3. 下学期重修及格：判定取最高分，进阶课可以选了
            insertGrade(student.getId(), basicId, "2025-2026-2", new BigDecimal("75"));
            enrollmentService.enroll(student.getId(), advancedId);

            assertEquals(2, enrollmentService.getMyCourses(student.getId(), null).size(),
                    "先修课成绩及格后两门课都应出现在已选列表");
        } finally {
            testDatabaseSupport.purgeCourses(basicId, advancedId);
            testDatabaseSupport.purgeUsers(student.getId());
        }
    }

    @Test
    void prerequisiteShouldPassExactlyAtPassingScore() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User student = student("boundary_" + suffix);

        Long basicId = adminCourseService.create(form("BND_B_" + suffix, "及格线基础课", 3));
        Long advancedId = adminCourseService.create(form("BND_A_" + suffix, "及格线进阶课", 4, basicId));

        try {
            // 及格线是「≥ 60」，正好 60 分应当通过
            insertGrade(student.getId(), basicId, "2025-2026-1", new BigDecimal("60"));
            enrollmentService.enroll(student.getId(), advancedId);

            assertEquals(1, enrollmentService.getMyCourses(student.getId(), null).size());
        } finally {
            testDatabaseSupport.purgeCourses(basicId, advancedId);
            testDatabaseSupport.purgeUsers(student.getId());
        }
    }

    @Test
    void prerequisiteCycleShouldBeRejected() {
        String suffix = String.valueOf(System.currentTimeMillis());
        Long courseA = adminCourseService.create(form("CYC_A_" + suffix, "环路课程A", 1));
        Long courseB = adminCourseService.create(form("CYC_B_" + suffix, "环路课程B", 2));

        try {
            // A 要求先修 B
            adminCourseService.update(courseA, form("CYC_A_" + suffix, "环路课程A", 1, courseB));

            // 再让 B 要求先修 A 就形成闭环，必须拒绝
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> adminCourseService.update(courseB, form("CYC_B_" + suffix, "环路课程B", 2, courseA)));
            assertEquals(400, ex.getCode());
            assertTrue(ex.getMessage().contains("环路"), "应提示先修关系成环，实际为：" + ex.getMessage());
        } finally {
            testDatabaseSupport.purgeCourses(courseA, courseB);
        }
    }

    @Test
    void courseCannotRequireItself() {
        String suffix = String.valueOf(System.currentTimeMillis());
        Long courseId = adminCourseService.create(form("SELF_" + suffix, "自引用课程", 1));

        try {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> adminCourseService.update(courseId, form("SELF_" + suffix, "自引用课程", 1, courseId)));
            assertEquals(400, ex.getCode());
            assertTrue(ex.getMessage().contains("自己"), "应提示不能以自己为先修课，实际为：" + ex.getMessage());
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
        }
    }

    private void insertGrade(Long studentId, Long courseId, String term, BigDecimal score) {
        CourseGrade grade = new CourseGrade();
        grade.setStudentId(studentId);
        grade.setCourseId(courseId);
        grade.setTerm(term);
        grade.setScore(score);
        courseGradeMapper.insert(grade);
    }

    private User student(String username) {
        User user = new User();
        user.setUsername(username);
        user.setPassword("test-only");
        user.setName("先修测试学生");
        user.setRole("student");
        user.setDepartment("测试院系");
        userMapper.insert(user);
        return user;
    }

    /**
     * 构造课程表单，时间安排在指定星期，便于让两门课互不冲突。
     */
    private CourseFormRequest form(String code, String name, int dayOfWeek, Long... prerequisiteIds) {
        CourseFormRequest request = new CourseFormRequest();
        request.setCourseCode(code);
        request.setName(name);
        request.setTeacher("测试教师");
        request.setDepartment("测试院系");
        request.setCredit(BigDecimal.ONE);
        request.setCapacity(10);
        request.setStatus(1);
        request.setPrerequisiteIds(new ArrayList<>(List.of(prerequisiteIds)));

        ScheduleForm schedule = new ScheduleForm();
        schedule.setDayOfWeek(dayOfWeek);
        schedule.setStartSection(1);
        schedule.setEndSection(2);
        schedule.setStartWeek(1);
        schedule.setEndWeek(16);
        schedule.setLocation("测试教室");
        request.setSchedules(List.of(schedule));
        return request;
    }
}
