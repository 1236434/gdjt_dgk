package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.entity.Course;
import com.example.course.entity.User;
import com.example.course.enums.CourseStatus;
import com.example.course.mapper.CourseMapper;
import com.example.course.mapper.UserMapper;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 选课业务规则测试：学分上限。
 *
 * <p>通过把 course.selection.max-credits 调成 10 来构造超限场景，
 * 验证上限是配置驱动且真正生效的。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "course.selection.max-credits=10"
})
@ActiveProfiles("test")
class EnrollmentRuleTest {

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Test
    void shouldRejectEnrollWhenExceedingMaxCredits() {
        String suffix = String.valueOf(System.currentTimeMillis());

        User student = new User();
        student.setUsername("credit_" + suffix);
        student.setPassword("test-only");
        student.setName("学分上限测试学生");
        student.setRole("student");
        userMapper.insert(student);

        Course eightCredits = course("CR8_" + suffix, "八学分课程", new BigDecimal("8.0"));
        Course fiveCredits = course("CR5_" + suffix, "五学分课程", new BigDecimal("5.0"));
        courseMapper.insert(eightCredits);
        courseMapper.insert(fiveCredits);

        try {
            // 8 分 ≤ 上限 10 分，应当成功
            enrollmentService.enroll(student.getId(), eightCredits.getId());

            // 8 + 5 = 13 > 10，应当被学分上限拦下
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> enrollmentService.enroll(student.getId(), fiveCredits.getId()));
            assertEquals(409, ex.getCode());
            assertTrue(ex.getMessage().contains("学分上限"), "提示信息应说明是学分上限：" + ex.getMessage());

            // 被拒绝的课程不应留下选课记录，已选人数也不应变化
            assertEquals(0, courseMapper.selectById(fiveCredits.getId()).getSelectedCount());
        } finally {
            testDatabaseSupport.purgeCourses(eightCredits.getId());
            testDatabaseSupport.purgeCourses(fiveCredits.getId());
            testDatabaseSupport.purgeUsers(student.getId());
        }
    }

    private Course course(String code, String name, BigDecimal credit) {
        Course course = new Course();
        course.setCourseCode(code);
        course.setName(name);
        course.setTeacher("测试教师");
        course.setDepartment("测试院系");
        course.setCredit(credit);
        course.setCapacity(10);
        course.setSelectedCount(0);
        course.setStatus(CourseStatus.OPEN.getValue());
        return course;
    }
}
