package com.example.course.service;

import com.example.course.common.BusinessException;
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
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 教务端课程管理测试：新增、编号唯一性、教师数据可见范围。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class AdminCourseServiceTest {

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Autowired
    private AdminCourseService adminCourseService;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private UserMapper userMapper;

    @Test
    void createShouldPersistCourseWithAllSchedules() {
        String code = "ADM_" + System.currentTimeMillis();
        Long courseId = adminCourseService.create(form(code, "管理员测试课程", "测试教师A", 2, 30));

        try {
            List<CourseView> matched = listByKeyword(code, "admin", 1L);
            assertEquals(1, matched.size(), "应能按课程编号查到刚新增的课程");
            CourseView view = matched.get(0);
            assertEquals(courseId, view.getId());
            assertEquals(2, view.getSchedules().size(), "两条时间安排都应落库并返回");
            assertEquals(0, view.getSelectedCount(), "新增课程已选人数应为 0");
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
        }
    }

    @Test
    void createShouldRejectDuplicateCourseCode() {
        String code = "DUP_" + System.currentTimeMillis();
        Long courseId = adminCourseService.create(form(code, "编号冲突课程", "测试教师A", 1, 10));

        try {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> adminCourseService.create(form(code, "另一个课程", "测试教师B", 1, 10)));
            assertEquals(409, ex.getCode(), "重复课程编号应返回 409 冲突");
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
        }
    }

    @Test
    void teacherShouldOnlySeeOwnCourses() {
        String suffix = String.valueOf(System.currentTimeMillis());
        User teacher = new User();
        teacher.setUsername("admin_test_teacher_" + suffix);
        teacher.setPassword("test-only");
        teacher.setName("教务测试教师_" + suffix);
        teacher.setRole("teacher");
        teacher.setDepartment("测试院系");
        userMapper.insert(teacher);

        String prefix = "SCOPE_" + suffix;
        Long ownCourseId = adminCourseService.create(
                form(prefix + "_A", "自己的课程", teacher.getName(), 1, 10));
        Long otherCourseId = adminCourseService.create(
                form(prefix + "_B", "别人的课程", "其他教师", 1, 10));

        try {
            List<CourseView> teacherView = adminCourseService.list(null, null, null, "teacher", teacher.getId(), 1, 100)
                    .getRecords()
                    .stream()
                    .filter(view -> view.getCourseCode().startsWith(prefix))
                    .toList();
            assertEquals(1, teacherView.size(), "教师只应看到自己授课的课程");
            assertEquals(ownCourseId, teacherView.get(0).getId());

            List<CourseView> adminView = adminCourseService.list(null, null, null, "admin", 1L, 1, 100)
                    .getRecords()
                    .stream()
                    .filter(view -> view.getCourseCode().startsWith(prefix))
                    .toList();
            assertEquals(2, adminView.size(), "管理员应看到全部课程");

            assertTrue(assertThrows(BusinessException.class,
                    () -> adminCourseService.listEnrollments(otherCourseId, "teacher", teacher.getId()))
                    .getCode() == 403, "教师查看他人课程名单应被拒绝");
        } finally {
            testDatabaseSupport.purgeCourses(ownCourseId);
            testDatabaseSupport.purgeCourses(otherCourseId);
            testDatabaseSupport.purgeUsers(teacher.getId());
        }
    }

    private List<CourseView> listByKeyword(String keyword, String role, Long userId) {
        return adminCourseService.list(keyword, null, null, role, userId, 1, 100).getRecords();
    }

    private CourseFormRequest form(String code, String name, String teacher, int scheduleCount, int capacity) {
        CourseFormRequest request = new CourseFormRequest();
        request.setCourseCode(code);
        request.setName(name);
        request.setTeacher(teacher);
        request.setDepartment("测试院系");
        request.setCredit(BigDecimal.ONE);
        request.setCapacity(capacity);
        request.setStatus(1);

        List<ScheduleForm> schedules = new ArrayList<>();
        for (int i = 0; i < scheduleCount; i++) {
            ScheduleForm schedule = new ScheduleForm();
            schedule.setDayOfWeek((i % 7) + 1);
            schedule.setStartSection(1);
            schedule.setEndSection(2);
            schedule.setStartWeek(1);
            schedule.setEndWeek(16);
            schedule.setLocation("测试教室" + (i + 1));
            schedules.add(schedule);
        }
        request.setSchedules(schedules);
        return request;
    }
}
