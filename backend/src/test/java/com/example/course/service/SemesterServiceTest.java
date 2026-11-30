package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.ScheduleForm;
import com.example.course.dto.SemesterFormRequest;
import com.example.course.dto.SemesterUpdateRequest;
import com.example.course.dto.SemesterView;
import com.example.course.mapper.SemesterMapper;
import com.example.course.support.TermSupport;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学期字典：新增 / 重名 / 切换当前学期 / 删除保护 / 只存在于课程表中的学期可补登记。
 *
 * <p>这些用例会改动「当前学期」这个全局状态，所以每个用例前后都必须把学期与当前状态还原，
 * 否则同一个 Spring 上下文里的其它测试（例如 {@code TermScopeTest}）会跟着失败。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class SemesterServiceTest {

    /** 用远期学期做测试数据，避免和演示数据（2025-2026-1 / 2026-2027-1）撞车 */
    private static final String TERM_A = "2098-2099-1";

    private static final String TERM_B = "2098-2099-2";

    /** 只在课程表里出现、字典里不登记的学期 */
    private static final String TERM_C = "2099-2100-1";

    @Autowired
    private SemesterService semesterService;

    @Autowired
    private AdminCourseService adminCourseService;

    @Autowired
    private SemesterMapper semesterMapper;

    @Autowired
    private TermSupport termSupport;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String originalCurrentTerm;

    /** 本用例创建过的课程 id，用例结束后按 id 精确清理，不做「按院系批量删」那种会误伤其它用例的操作 */
    private final List<Long> createdCourseIds = new ArrayList<>();

    @BeforeEach
    void rememberCurrentTerm() {
        originalCurrentTerm = termSupport.current();
        purgeTestData();
    }

    @AfterEach
    void restore() {
        // 当前学期是全局状态：无论用例怎么失败，都要切回去，否则会污染其它测试
        semesterService.setCurrent(originalCurrentTerm);
        testDatabaseSupport.purgeCourses(createdCourseIds.toArray(new Long[0]));
        createdCourseIds.clear();
        purgeTestData();
    }

    @Test
    void createShouldRegisterSemesterWithGeneratedLabel() {
        SemesterView view = semesterService.create(form(TERM_A, null, null, null));

        assertEquals(TERM_A, view.getTerm());
        assertEquals("2098-2099 学年第 1 学期", view.getLabel(), "没填名称时按编码生成");
        assertFalse(view.isCurrent(), "新增学期不应自动变成当前学期");

        List<String> terms = semesterService.list().stream().map(SemesterView::getTerm).toList();
        assertTrue(terms.contains(TERM_A), "新增的学期应出现在列表里");
    }

    @Test
    void createShouldRejectDuplicateTerm() {
        semesterService.create(form(TERM_A, null, null, null));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> semesterService.create(form(TERM_A, null, null, null)));
        assertEquals(409, ex.getCode());
        assertTrue(ex.getMessage().contains(TERM_A), ex.getMessage());
    }

    @Test
    void createShouldRejectBadTermFormat() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> semesterService.create(form("2098-2099-9", null, null, null)));
        assertEquals(400, ex.getCode());
        assertTrue(ex.getMessage().contains("2098-2099-9"), ex.getMessage());
    }

    @Test
    void createShouldRejectEndDateBeforeStartDate() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> semesterService.create(form(TERM_A, "测试学期",
                        LocalDate.of(2099, 1, 10), LocalDate.of(2098, 9, 1))));
        assertEquals(400, ex.getCode());
        assertTrue(ex.getMessage().contains("开始日期"), ex.getMessage());
    }

    @Test
    void setCurrentShouldSwitchGloballyAndKeepOnlyOneCurrent() {
        semesterService.create(form(TERM_A, null, null, null));

        semesterService.setCurrent(TERM_A);
        assertEquals(TERM_A, termSupport.current(), "切换后当前学期应立即可见");
        assertEquals(TERM_A, semesterService.currentTerm());

        List<SemesterView> views = semesterService.list();
        long currentCount = views.stream().filter(SemesterView::isCurrent).count();
        assertEquals(1, currentCount, "全表只能有一个当前学期");
        assertTrue(views.get(0).isCurrent(), "当前学期固定排第一位");

        // 重复设置同一个学期是幂等的，不该报错
        assertEquals(TERM_A, semesterService.setCurrent(TERM_A).getTerm());
    }

    @Test
    void deleteShouldRejectCurrentTerm() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> semesterService.delete(termSupport.current()));
        assertEquals(409, ex.getCode());
        assertTrue(ex.getMessage().contains("当前学期"), ex.getMessage());
    }

    @Test
    void deleteShouldRejectTermThatStillHasCourses() {
        semesterService.create(form(TERM_B, null, null, null));
        createdCourseIds.add(adminCourseService.create(course(TERM_B)));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> semesterService.delete(TERM_B));
        assertEquals(409, ex.getCode());
        assertTrue(ex.getMessage().contains("课程"), ex.getMessage());
    }

    /**
     * 老库升级后，课程里可能已经存在字典里没登记的学期。
     * 学期管理页会把它列出来（来源是课程表），点「编辑」时应顺手登记，而不是报「学期不存在」。
     */
    @Test
    void updateShouldRegisterTermThatOnlyExistsInCourses() {
        assertTrue(semesterMapper.selectById(TERM_C) == null, "前置条件：字典里还没有这个学期");
        createdCourseIds.add(adminCourseService.create(course(TERM_C)));

        List<String> terms = semesterService.list().stream().map(SemesterView::getTerm).toList();
        assertTrue(terms.contains(TERM_C), "只在课程里出现的学期也要出现在列表里");

        SemesterUpdateRequest request = new SemesterUpdateRequest();
        request.setName("补登记的学期");
        request.setStartDate(LocalDate.of(2099, 9, 1));
        request.setEndDate(LocalDate.of(2100, 1, 15));
        SemesterView view = semesterService.update(TERM_C, request);

        assertEquals("补登记的学期", view.getLabel());
        assertEquals(LocalDate.of(2099, 9, 1), view.getStartDate());
        assertNotNull(semesterMapper.selectById(TERM_C), "编辑后应真正写入学期字典");
    }

    // ------------------------------------------------------------------ 辅助

    private SemesterFormRequest form(String term, String name, LocalDate start, LocalDate end) {
        SemesterFormRequest request = new SemesterFormRequest();
        request.setTerm(term);
        request.setName(name);
        request.setStartDate(start);
        request.setEndDate(end);
        return request;
    }

    private CourseFormRequest course(String term) {
        CourseFormRequest request = new CourseFormRequest();
        request.setCourseCode("SEM_" + System.currentTimeMillis());
        request.setTerm(term);
        request.setName("学期字典测试课");
        request.setTeacher("张老师");
        request.setDepartment("测试院系");
        request.setCredit(new BigDecimal("3"));
        request.setCapacity(10);
        request.setStatus(1);
        ScheduleForm schedule = new ScheduleForm();
        schedule.setDayOfWeek(7);
        schedule.setStartSection(1);
        schedule.setEndSection(2);
        schedule.setStartWeek(1);
        schedule.setEndWeek(16);
        schedule.setLocation("测试教室");
        request.setSchedules(List.of(schedule));
        return request;
    }

    /** 清掉本用例留下的学期字典行（课程行按 id 在 restore() 里删） */
    private void purgeTestData() {
        for (String term : List.of(TERM_A, TERM_B, TERM_C)) {
            // 当前学期的行不能删，否则下一次 setCurrent 会找不到
            jdbcTemplate.update("DELETE FROM semester WHERE term = ? AND is_current = 0", term);
        }
    }
}
