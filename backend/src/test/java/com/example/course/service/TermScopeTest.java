package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.common.PageResult;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.CourseView;
import com.example.course.dto.GradeFormRequest;
import com.example.course.dto.ScheduleForm;
import com.example.course.dto.UserFormRequest;
import com.example.course.mapper.CourseGradeMapper;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学期维度：课程按学期开设、选课只能选当前学期、同一编号可跨学期重复开设、学分按学期统计。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class TermScopeTest {

    /** 与 application.yml 的 course.selection.current-term 一致 */
    private static final String CURRENT_TERM = "2025-2026-1";

    private static final String NEXT_TERM = "2026-2027-1";

    @Autowired
    private CourseService courseService;

    @Autowired
    private AdminCourseService adminCourseService;

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private TimetableService timetableService;

    @Autowired
    private GradeService gradeService;

    @Autowired
    private UserAdminService userAdminService;

    @Autowired
    private CourseGradeMapper courseGradeMapper;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void courseListShouldBeScopedToTerm() {
        String suffix = String.valueOf(System.currentTimeMillis());
        String code = "TERM_" + suffix;
        Long currentCourseId = adminCourseService.create(course(code, "本学期课", null, CURRENT_TERM));
        Long nextCourseId = adminCourseService.create(course(code, "下学期课", null, NEXT_TERM));

        try {
            // 不传学期 = 当前学期
            PageResult<CourseView> currentPage = courseService.list(code, null, null, 1, 10);
            assertEquals(1, currentPage.getTotal(), "默认只返回当前学期的课程");
            assertEquals(currentCourseId, currentPage.getRecords().get(0).getId());
            assertEquals(CURRENT_TERM, currentPage.getRecords().get(0).getTerm());

            PageResult<CourseView> nextPage = courseService.list(code, null, NEXT_TERM, 1, 10);
            assertEquals(1, nextPage.getTotal(), "指定学期应只返回该学期的课程");
            assertEquals(nextCourseId, nextPage.getRecords().get(0).getId());
        } finally {
            testDatabaseSupport.purgeCourses(currentCourseId, nextCourseId);
        }
    }

    @Test
    void sameCourseCodeIsOnlyUniqueWithinOneTerm() {
        String suffix = String.valueOf(System.currentTimeMillis());
        String code = "DUP_" + suffix;
        Long currentCourseId = adminCourseService.create(course(code, "本学期课", null, CURRENT_TERM));

        try {
            // 不同学期：允许
            Long nextCourseId = adminCourseService.create(course(code, "下学期课", null, NEXT_TERM));
            try {
                // 同学期重复：应拒绝，并且提示里带学期
                BusinessException ex = assertThrows(BusinessException.class,
                        () -> adminCourseService.create(course(code, "重复课", null, CURRENT_TERM)));
                assertEquals(409, ex.getCode());
                assertTrue(ex.getMessage().contains(CURRENT_TERM), ex.getMessage());
            } finally {
                testDatabaseSupport.purgeCourses(nextCourseId);
            }
        } finally {
            testDatabaseSupport.purgeCourses(currentCourseId);
        }
    }

    @Test
    void enrollShouldRejectCourseFromAnotherTerm() {
        String suffix = String.valueOf(System.currentTimeMillis());
        Long studentId = userAdminService.create(user("term_student_" + suffix, "student"));
        Long nextCourseId = adminCourseService.create(course("NEXT_" + suffix, "下学期课", null, NEXT_TERM));

        try {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> enrollmentService.enroll(studentId, nextCourseId));
            assertEquals(409, ex.getCode());
            assertTrue(ex.getMessage().contains(NEXT_TERM), ex.getMessage());
            assertTrue(ex.getMessage().contains(CURRENT_TERM), ex.getMessage());
        } finally {
            testDatabaseSupport.purgeCourses(nextCourseId);
            testDatabaseSupport.purgeUsers(studentId);
        }
    }

    @Test
    void creditsAndTimetableShouldFollowTerm() {
        String suffix = String.valueOf(System.currentTimeMillis());
        Long studentId = userAdminService.create(user("term_credit_" + suffix, "student"));
        Long courseId = adminCourseService.create(course("CRED_" + suffix, "学分测试课", null, CURRENT_TERM));

        try {
            enrollmentService.enroll(studentId, courseId);
            BigDecimal current = timetableService.getMyCredits(studentId, null);
            assertEquals(0, new BigDecimal("3").compareTo(current), "本学期应有 3 学分");
            assertEquals(1, timetableService.getMyTimetable(studentId, null).size(), "本学期课表应有 1 条");

            // 切到下学期：同一批选课记录不应被算进来
            assertEquals(0, BigDecimal.ZERO.compareTo(timetableService.getMyCredits(studentId, NEXT_TERM)));
            assertEquals(0, timetableService.getMyTimetable(studentId, NEXT_TERM).size());
            assertEquals(0, enrollmentService.getMyCourses(studentId, NEXT_TERM).size());
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(studentId);
        }
    }

    /**
     * 先修课按「课程编号」匹配历史成绩：先修课在新学期重开一条记录后，
     * 学生拿往年的成绩依然算已修，不需要重新选一遍。
     */
    @Test
    void prerequisiteShouldMatchGradeByCourseCodeAcrossTerms() {
        String suffix = String.valueOf(System.currentTimeMillis());
        String prereqCode = "PRE_" + suffix;
        Long studentId = userAdminService.create(user("term_pre_" + suffix, "student"));
        Long prereqId = adminCourseService.create(course(prereqCode, "先修课（下学期开）", null, NEXT_TERM));
        CourseFormRequest target = course("POST_" + suffix, "后续课", null, CURRENT_TERM);
        target.setPrerequisiteIds(List.of(prereqId));
        Long targetId = adminCourseService.create(target);

        try {
            // 先修课没成绩：应判定为缺失
            assertEquals(1, courseGradeMapper.selectMissingPrerequisites(studentId, targetId,
                    new BigDecimal("60")).size());

            // 在更早的学期修过同一编号的课并及格
            GradeFormRequest grade = new GradeFormRequest();
            grade.setStudentId(studentId);
            grade.setCourseId(prereqId);
            grade.setTerm("2024-2025-2");
            grade.setScore(new BigDecimal("85"));
            gradeService.create(grade, "admin", 1L);

            assertTrue(courseGradeMapper.selectMissingPrerequisites(studentId, targetId,
                    new BigDecimal("60")).isEmpty(), "按课程编号匹配历史成绩，先修要求应已满足");
        } finally {
            testDatabaseSupport.purgeCourses(targetId, prereqId);
            testDatabaseSupport.purgeUsers(studentId);
        }
    }

    private CourseFormRequest course(String code, String name, Long teacherId, String term) {
        CourseFormRequest request = new CourseFormRequest();
        request.setCourseCode(code);
        request.setTerm(term);
        request.setName(name);
        request.setTeacher("张老师");
        request.setTeacherId(teacherId);
        request.setDepartment("测试院系");
        request.setCredit(new BigDecimal("3"));
        request.setCapacity(20);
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

    private UserFormRequest user(String username, String role) {
        UserFormRequest request = new UserFormRequest();
        request.setUsername(username);
        request.setName("学期测试用户");
        request.setRole(role);
        request.setDepartment("测试院系");
        request.setPassword("Test1234");
        return request;
    }
}
