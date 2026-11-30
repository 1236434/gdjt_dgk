package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.config.CourseSelectionProperties;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.CourseView;
import com.example.course.dto.GradeFormRequest;
import com.example.course.dto.GradeSummary;
import com.example.course.dto.GradeView;
import com.example.course.dto.ScheduleForm;
import com.example.course.dto.UserFormRequest;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 重修：挂科后可跨学期重修、已及格是否允许刷分、学分按课程编号去重。
 *
 * <p>这几条必须一起测：重修能不能选是产品问题，学分算不算重是数据正确性问题，
 * 只测前者会出现「能重修，但修完成绩单学分翻倍」这种更糟的结果。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class RetakeTest {

    /** 与 application.yml 的 course.selection.current-term 一致 */
    private static final String CURRENT_TERM = "2025-2026-1";

    /** 往期学期：用来制造「以前修过」的历史成绩 */
    private static final String PAST_TERM = "2024-2025-1";

    @Autowired
    private AdminCourseService adminCourseService;

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private GradeService gradeService;

    @Autowired
    private UserAdminService userAdminService;

    @Autowired
    private CourseSelectionProperties selectionProperties;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    /** 本用例创建过的课程 / 用户，结束后按 id 精确清理 */
    private final List<Long> courseIds = new ArrayList<>();

    private final List<Long> userIds = new ArrayList<>();

    private boolean originalAllowRetakeAfterPass;

    @BeforeEach
    void rememberPolicy() {
        // 每个用例都从配置里的默认值出发，避免上一个用例改过开关影响下一个
        originalAllowRetakeAfterPass = selectionProperties.isAllowRetakeAfterPass();
    }

    @AfterEach
    void cleanup() {
        // 刷分开关可能被单个用例改过，无论成功失败都要还原，否则会污染后面的用例
        selectionProperties.setAllowRetakeAfterPass(originalAllowRetakeAfterPass);
        testDatabaseSupport.purgeCourses(courseIds.toArray(new Long[0]));
        testDatabaseSupport.purgeUsers(userIds.toArray(new Long[0]));
        courseIds.clear();
        userIds.clear();
    }

    /**
     * 挂科后重修：可以选，且选课记录与「我的已选」都标成重修。
     */
    @Test
    void failedCourseCanBeRetakenInAnotherTerm() {
        String code = "RT_FAIL_" + suffix();
        Long studentId = student("retake_fail_");
        // 往期开课 + 50 分成绩 = 挂科
        Long pastCourseId = course(code, PAST_TERM);
        createGrade(studentId, pastCourseId, PAST_TERM, "50");
        // 本学期同一编号重开
        Long currentCourseId = course(code, CURRENT_TERM);

        enrollmentService.enroll(studentId, currentCourseId);

        List<CourseView> mine = enrollmentService.getMyCourses(studentId, CURRENT_TERM);
        assertEquals(1, mine.size());
        assertEquals(Boolean.TRUE, mine.get(0).getRetake(), "本课程此前有成绩，应标记为重修");
    }

    /**
     * 同一学期内重复选同一门课仍然要被拒绝 —— 重修是「下学期再来一次」，不是「同期占两个名额」。
     */
    @Test
    void retakeDoesNotAllowDuplicateEnrollmentInSameTerm() {
        String code = "RT_DUP_" + suffix();
        Long studentId = student("retake_dup_");
        Long pastCourseId = course(code, PAST_TERM);
        createGrade(studentId, pastCourseId, PAST_TERM, "40");
        Long currentCourseId = course(code, CURRENT_TERM);

        enrollmentService.enroll(studentId, currentCourseId);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> enrollmentService.enroll(studentId, currentCourseId));
        assertEquals(409, ex.getCode());
        assertTrue(ex.getMessage().contains("不能重复"), ex.getMessage());
    }

    /**
     * 已及格后刷分：默认允许（各校政策不同，默认取宽松的一侧，关掉即可禁止）。
     */
    @Test
    void passedCourseCanBeRetakenWhenPolicyAllows() {
        String code = "RT_PASS_" + suffix();
        Long studentId = student("retake_pass_");
        Long pastCourseId = course(code, PAST_TERM);
        createGrade(studentId, pastCourseId, PAST_TERM, "85");
        Long currentCourseId = course(code, CURRENT_TERM);

        enrollmentService.enroll(studentId, currentCourseId);

        assertEquals(Boolean.TRUE,
                enrollmentService.getMyCourses(studentId, CURRENT_TERM).get(0).getRetake());
    }

    /**
     * 关闭刷分开关后：已及格的再选被拒，但提示要说清「已及格」，否则学生会误以为是系统故障。
     */
    @Test
    void passedCourseIsRejectedWhenPolicyForbids() {
        selectionProperties.setAllowRetakeAfterPass(false);

        String code = "RT_NO_" + suffix();
        Long studentId = student("retake_no_");
        Long pastCourseId = course(code, PAST_TERM);
        createGrade(studentId, pastCourseId, PAST_TERM, "88");
        Long currentCourseId = course(code, CURRENT_TERM);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> enrollmentService.enroll(studentId, currentCourseId));
        assertEquals(409, ex.getCode());
        assertTrue(ex.getMessage().contains("已及格"), ex.getMessage());
        assertTrue(ex.getMessage().contains("88"), ex.getMessage());
        assertTrue(enrollmentService.getMyCourses(studentId, CURRENT_TERM).isEmpty(),
                "被拒绝后不应留下选课记录");
    }

    /**
     * 关闭刷分开关不影响挂科重修 —— 否则「配错一个开关」会让学生毕不了业。
     */
    @Test
    void failedCourseIsStillAllowedWhenRetakeAfterPassDisabled() {
        selectionProperties.setAllowRetakeAfterPass(false);

        String code = "RT_NOFAIL_" + suffix();
        Long studentId = student("retake_nofail_");
        Long pastCourseId = course(code, PAST_TERM);
        createGrade(studentId, pastCourseId, PAST_TERM, "35");
        Long currentCourseId = course(code, CURRENT_TERM);

        enrollmentService.enroll(studentId, currentCourseId);

        assertEquals(1, enrollmentService.getMyCourses(studentId, CURRENT_TERM).size());
    }

    /**
     * 按学期筛选后，修读次数不能因为「历史记录被筛掉」而退回第 1 次 ——
     * 否则学生在本学期看自己的重修课，会显示成第一次修读。
     */
    @Test
    void attemptNumberSurvivesTermFilter() {
        String code = "RT_FLT_" + suffix();
        Long studentId = student("retake_flt_");
        Long pastCourseId = course(code, PAST_TERM);
        createGrade(studentId, pastCourseId, PAST_TERM, "50");
        Long currentCourseId = course(code, CURRENT_TERM);
        createGrade(studentId, currentCourseId, CURRENT_TERM, "90");

        List<GradeView> onlyCurrent = gradeService.listByStudent(studentId, CURRENT_TERM);

        assertEquals(1, onlyCurrent.size());
        assertEquals(2, onlyCurrent.get(0).getAttemptNo(), "筛选学期后仍应是第 2 次修读");
        assertTrue(onlyCurrent.get(0).isRetake());
    }

    /**
     * 统计口径：同一门课修两次只算一门、学分只算一次（取最高分），但记录条数与重修门数如实反映。
     */
    @Test
    void summaryDeduplicatesCreditsAcrossAttempts() {
        String code = "RT_SUM_" + suffix();
        Long studentId = student("retake_sum_");
        Long pastCourseId = course(code, PAST_TERM);
        createGrade(studentId, pastCourseId, PAST_TERM, "50");
        Long currentCourseId = course(code, CURRENT_TERM);
        createGrade(studentId, currentCourseId, CURRENT_TERM, "90");

        GradeSummary summary = gradeService.getStudentSummary(studentId, null);

        assertEquals(1, summary.getCourseCount(), "同一课程编号只算一门");
        assertEquals(1, summary.getPassedCourses());
        assertEquals(0, new BigDecimal("3").compareTo(summary.getEarnedCredits()),
                "重修不应把 3 学分算成 6 学分");
        assertEquals(2, summary.getAttempts(), "记录条数保留每次考试");
        assertEquals(1, summary.getRetakeCourses());
        assertEquals(0, new BigDecimal("90.0").compareTo(summary.getWeightedAverage()),
                "加权平均取通过的最高分，不应被挂科的 50 分拉低");
    }

    /**
     * 成绩明细上要能看出「第几次修读」，否则学生看到两条 50 / 90 会以为录错了。
     */
    @Test
    void gradeListMarksAttemptNumber() {
        String code = "RT_ATT_" + suffix();
        Long studentId = student("retake_att_");
        Long pastCourseId = course(code, PAST_TERM);
        createGrade(studentId, pastCourseId, PAST_TERM, "50");
        Long currentCourseId = course(code, CURRENT_TERM);
        createGrade(studentId, currentCourseId, CURRENT_TERM, "90");

        List<GradeView> views = gradeService.listByStudent(studentId, null);

        assertEquals(2, views.size());
        // 列表按 id 倒序返回，所以先拿到的是本学期那条
        GradeView latest = views.get(0);
        GradeView earliest = views.get(1);
        assertEquals(2, latest.getAttemptNo());
        assertTrue(latest.isRetake());
        assertEquals(1, earliest.getAttemptNo());
        assertFalse(earliest.isRetake());
    }

    /**
     * 成绩单 CSV：明细带修读次数，汇总按课程编号去重，并明确写出统计口径。
     */
    @Test
    void transcriptCsvMarksRetakeAndDeduplicates() {
        String code = "RT_CSV_" + suffix();
        Long studentId = student("retake_csv_");
        Long pastCourseId = course(code, PAST_TERM);
        createGrade(studentId, pastCourseId, PAST_TERM, "50");
        Long currentCourseId = course(code, CURRENT_TERM);
        createGrade(studentId, currentCourseId, CURRENT_TERM, "90");

        String csv = gradeService.exportStudentCsv(studentId);

        assertTrue(csv.contains("修读次数"), "表头应有修读次数列");
        assertTrue(csv.contains("第 2 次（重修）"), csv);
        assertTrue(csv.contains("重修门数"), "汇总区应给出重修门数");
        assertTrue(csv.contains("按课程编号去重"), "统计口径要写在成绩单里");
        // 课程数 1、记录数 2：两者不同正是重修带来的差异（导出单元格统一带引号）
        assertTrue(csv.contains("\"成绩单统计\",\"课程数\",\"1\""), csv);
        assertTrue(csv.contains("\"记录条数\",\"2\""), csv);
        assertTrue(csv.contains("\"重修门数\",\"1\""), csv);
    }

    // ---- 辅助方法 ----------------------------------------------------------

    private String suffix() {
        return String.valueOf(System.nanoTime());
    }

    private Long student(String prefix) {
        Long id = userAdminService.create(user(prefix + suffix()));
        userIds.add(id);
        return id;
    }

    private Long course(String code, String term) {
        CourseFormRequest request = new CourseFormRequest();
        request.setCourseCode(code);
        request.setTerm(term);
        request.setName("重修测试课");
        request.setTeacher("张老师");
        request.setDepartment("测试院系");
        request.setCredit(new BigDecimal("3"));
        request.setCapacity(20);
        request.setStatus(1);
        ScheduleForm schedule = new ScheduleForm();
        // 固定周六：避开其它用例占用的时段，避免被时间冲突校验拦下
        schedule.setDayOfWeek(6);
        schedule.setStartSection(1);
        schedule.setEndSection(2);
        schedule.setStartWeek(1);
        schedule.setEndWeek(16);
        schedule.setLocation("重修测试教室");
        request.setSchedules(List.of(schedule));
        Long id = adminCourseService.create(request);
        courseIds.add(id);
        return id;
    }

    private void createGrade(Long studentId, Long courseId, String term, String score) {
        GradeFormRequest request = new GradeFormRequest();
        request.setStudentId(studentId);
        request.setCourseId(courseId);
        request.setTerm(term);
        request.setScore(new BigDecimal(score));
        gradeService.create(request, "admin", 1L);
    }

    private UserFormRequest user(String username) {
        UserFormRequest request = new UserFormRequest();
        request.setUsername(username);
        request.setName("重修测试用户");
        request.setRole("student");
        request.setDepartment("测试院系");
        request.setPassword("Test1234");
        return request;
    }
}
