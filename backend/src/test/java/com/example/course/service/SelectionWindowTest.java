package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.EnrollmentPolicy;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 选课窗口：把 enroll-end 配成过去时间，验证选课被拒绝且 policy 同步为关闭。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "course.selection.enroll-end=2020-01-01T00:00:00",
        "course.selection.rate-limit.enabled=false"
})
@ActiveProfiles("test")
class SelectionWindowTest {

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private AdminCourseService adminCourseService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void enrollShouldBeRejectedWhenWindowClosed() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User student = new User();
        student.setUsername("window_" + suffix);
        student.setPassword("test-only");
        student.setName("窗口测试学生");
        student.setRole("student");
        student.setDepartment("测试院系");
        userMapper.insert(student);

        Long courseId = adminCourseService.create(course("WIN_" + suffix, "窗口测试课"));
        try {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> enrollmentService.enroll(student.getId(), courseId));
            assertEquals(409, ex.getCode());
            assertTrue(ex.getMessage().contains("选课已结束"), ex.getMessage());

            EnrollmentPolicy policy = enrollmentService.getPolicy();
            assertFalse(policy.isEnrollOpen());
            assertNotNull(policy.getEnrollEnd());
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(student.getId());
        }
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
        schedule.setDayOfWeek(2);
        schedule.setStartSection(1);
        schedule.setEndSection(2);
        schedule.setStartWeek(1);
        schedule.setEndWeek(16);
        schedule.setLocation("测试教室");
        request.setSchedules(List.of(schedule));
        return request;
    }
}
