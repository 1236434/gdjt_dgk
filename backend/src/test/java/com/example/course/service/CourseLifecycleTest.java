package com.example.course.service;

import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.CourseView;
import com.example.course.dto.ScheduleForm;
import com.example.course.entity.User;
import com.example.course.mapper.CourseMapper;
import com.example.course.mapper.UserMapper;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 课程生命周期测试：软删除保留历史、课程编号可复用、授课教师绑定。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "course.selection.max-credits=100"
})
@ActiveProfiles("test")
class CourseLifecycleTest {

    @Autowired
    private AdminCourseService adminCourseService;

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private CourseService courseService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void softDeleteShouldHideCourseButKeepEnrollmentHistory() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User student = student("del_" + suffix);
        String code = "DEL_" + suffix;
        Long courseId = adminCourseService.create(form(code, "待删除课程", null));

        try {
            enrollmentService.enroll(student.getId(), courseId);

            adminCourseService.delete(courseId);

            // 课程对业务查询不可见
            assertNull(courseMapper.selectById(courseId), "软删除后按主键应查不到课程");
            assertEquals(0, courseService.list(code, null, null, 1, 10).getTotal(), "学生端课程列表不应再出现该课程");
            assertEquals(0, enrollmentService.getMyCourses(student.getId(), null).size(), "已选列表不应再出现该课程");

            // 但选课记录仍在，状态变为已退选，可作为历史追溯
            Map<String, Object> row = jdbcTemplate.queryForMap(
                    "SELECT status, cancelled_at, active_key FROM enrollment WHERE course_id = ? AND student_id = ?",
                    courseId, student.getId());
            assertEquals(0, ((Number) row.get("status")).intValue(), "删除课程应把有效选课改为已退选");
            assertNotNull(row.get("cancelled_at"), "应记录退选时间");
            assertNull(row.get("active_key"), "退选后 active_key 应置空，否则该学生无法再选同名课程");
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(student.getId());
        }
    }

    @Test
    void courseCodeShouldBeReusableAfterDelete() {
        String suffix = String.valueOf(System.currentTimeMillis());
        String code = "REUSE_" + suffix;
        Long first = adminCourseService.create(form(code, "第一版课程", null));

        try {
            adminCourseService.delete(first);

            // 唯一键是 (course_code, deleted)，删除后同一编号应能重新使用
            Long second = adminCourseService.create(form(code, "第二版课程", null));
            assertNotNull(second, "删除后应能用同一课程编号重新建课");

            testDatabaseSupport.purgeCourses(second);
        } finally {
            testDatabaseSupport.purgeCourses(first);
        }
    }

    @Test
    void teacherBindingShouldFollowAccountNotName() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User owner = teacher("owner_" + suffix, "绑定教师_" + suffix);
        User other = teacher("other_" + suffix, "无关教师_" + suffix);

        // 表单里故意填一个和账号姓名不同的名字，验证落库时以账号为准
        Long courseId = adminCourseService.create(form("BIND_" + suffix, "绑定归属课程", owner.getId()));

        try {
            CourseView view = adminCourseService.list("BIND_" + suffix, null, null, "admin", 1L, 1, 10)
                    .getRecords().get(0);
            assertEquals(owner.getId(), view.getTeacherId(), "应写入授课教师账号 ID");
            assertEquals(owner.getName(), view.getTeacher(), "授课教师姓名应以账号姓名为准");

            List<CourseView> ownerCourses = adminCourseService.list("BIND_" + suffix, null, null, "teacher",
                    owner.getId(), 1, 10).getRecords();
            assertEquals(1, ownerCourses.size(), "绑定的教师应能查到自己的课");

            List<CourseView> otherCourses = adminCourseService.list("BIND_" + suffix, null, null, "teacher",
                    other.getId(), 1, 10).getRecords();
            assertTrue(otherCourses.isEmpty(), "其他教师不应看到这门课");
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(owner.getId(), other.getId());
        }
    }

    @Test
    void updatingWithoutTeacherIdShouldUnbindAccount() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User owner = teacher("unbind_" + suffix, "解绑教师_" + suffix);
        String code = "UNBIND_" + suffix;
        Long courseId = adminCourseService.create(form(code, "解绑测试课程", owner.getId()));

        try {
            // 不传 teacherId，等于解绑账号，只保留姓名
            adminCourseService.update(courseId, form(code, "解绑测试课程", null));

            Map<String, Object> row = jdbcTemplate.queryForMap(
                    "SELECT teacher, teacher_id FROM course WHERE id = ?", courseId);
            assertNull(row.get("teacher_id"), "传空 teacherId 应把账号解绑");
            assertEquals("测试教师", row.get("teacher"), "解绑后保留表单里填写的姓名");
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(owner.getId());
        }
    }

    private User student(String username) {
        return user(username, "软删除测试学生", "student");
    }

    private User teacher(String username, String name) {
        return user(username, name, "teacher");
    }

    private User user(String username, String name, String role) {
        User user = new User();
        user.setUsername(username);
        user.setPassword("test-only");
        user.setName(name);
        user.setRole(role);
        user.setDepartment("测试院系");
        userMapper.insert(user);
        return user;
    }

    private CourseFormRequest form(String code, String name, Long teacherId) {
        CourseFormRequest request = new CourseFormRequest();
        request.setCourseCode(code);
        request.setName(name);
        request.setTeacherId(teacherId);
        request.setTeacher(teacherId == null ? "测试教师" : "表单里随便写的名字");
        request.setDepartment("测试院系");
        request.setCredit(BigDecimal.ONE);
        request.setCapacity(10);
        request.setStatus(1);

        ScheduleForm schedule = new ScheduleForm();
        schedule.setDayOfWeek(4);
        schedule.setStartSection(1);
        schedule.setEndSection(2);
        schedule.setStartWeek(1);
        schedule.setEndWeek(16);
        schedule.setLocation("测试教室");
        request.setSchedules(List.of(schedule));
        return request;
    }
}
