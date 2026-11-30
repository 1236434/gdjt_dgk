package com.example.course.service;

import com.example.course.common.PageResult;
import com.example.course.dto.CourseView;
import com.example.course.entity.Course;
import com.example.course.enums.CourseStatus;
import com.example.course.mapper.CourseMapper;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分页回归测试。
 *
 * <p>重点：MyBatis-Plus 的分页依赖 PaginationInnerInterceptor，一旦该插件没注册，
 * selectPage 会静默退化成「查全表 + total = 0」——不报错、不抛异常，
 * 只有通过总条数和返回条数才能发现。因此这里显式断言这两项。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class CoursePaginationTest {

    private static final int COURSE_TOTAL = 25;

    @Autowired
    private CourseService courseService;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void listShouldReturnPagedResultWithTotal() {
        String department = "分页测试院系_" + System.currentTimeMillis();
        List<Course> created = createCourses(department, COURSE_TOTAL);

        try {
            // 第 2 页，每页 10 条
            PageResult<CourseView> page = courseService.list(null, department, null, 2, 10);

            assertEquals(COURSE_TOTAL, page.getTotal(), "总条数应为全部匹配记录数");
            assertEquals(10, page.getRecords().size(), "每页应返回 10 条");
            assertEquals(2, page.getPageNum(), "当前页码应为 2");
            assertEquals(10, page.getPageSize(), "每页条数应为 10");
            assertEquals(3, page.getPages(), "25 条 / 每页 10 条应为 3 页");

            // 第 2 页必须排在按 id 升序的第 11 条之后，验证排序和 offset 生效
            Long expectedFirstId = created.get(10).getId();
            assertEquals(expectedFirstId, page.getRecords().get(0).getId(), "第 2 页首条应为第 11 条记录");

            // 第 3 页只剩 5 条
            PageResult<CourseView> lastPage = courseService.list(null, department, null, 3, 10);
            assertEquals(5, lastPage.getRecords().size(), "最后一页应只有 5 条");
        } finally {
            testDatabaseSupport.purgeCoursesByDepartment(department);
        }
    }

    @Test
    void pageSizeShouldBeClampedToUpperBound() {
        String department = "分页上限测试_" + System.currentTimeMillis();
        List<Course> created = createCourses(department, 3);

        try {
            PageResult<CourseView> page = courseService.list(null, department, null, 1, 5000);
            assertTrue(page.getPageSize() <= 100, "pageSize 应被夹到上限 100，实际为 " + page.getPageSize());
            assertEquals(3, page.getTotal());
        } finally {
            testDatabaseSupport.purgeCoursesByDepartment(department);
        }
    }

    /**
     * 批量插入测试课程，返回按 id 升序排列的结果（用于校验分页顺序）。
     */
    private List<Course> createCourses(String department, int count) {
        String suffix = String.valueOf(System.currentTimeMillis());
        List<Course> created = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Course course = new Course();
            course.setCourseCode("PAGE_" + suffix + "_" + i);
            course.setName("分页测试课程" + i);
            course.setTeacher("测试教师");
            course.setDepartment(department);
            course.setCredit(BigDecimal.ONE);
            course.setCapacity(10);
            course.setSelectedCount(0);
            course.setStatus(CourseStatus.OPEN.getValue());
            courseMapper.insert(course);
            created.add(course);
        }
        return created;
    }
}
