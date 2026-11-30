package com.example.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.course.common.BusinessException;
import com.example.course.entity.Course;
import com.example.course.entity.CourseSchedule;
import com.example.course.entity.Enrollment;
import com.example.course.entity.User;
import com.example.course.enums.CourseStatus;
import com.example.course.mapper.CourseMapper;
import com.example.course.mapper.CourseScheduleMapper;
import com.example.course.mapper.EnrollmentMapper;
import com.example.course.mapper.UserMapper;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class EnrollmentConcurrencyTest {

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Autowired
    private EnrollmentService enrollmentService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private EnrollmentMapper enrollmentMapper;

    @Autowired
    private CourseScheduleMapper courseScheduleMapper;

    @Test
    void concurrentEnrollShouldOnlySucceedOnce() throws Exception {
        String suffix = String.valueOf(System.currentTimeMillis());

        User student = new User();
        student.setUsername("concurrent_" + suffix);
        student.setPassword("test-only");
        student.setName("并发测试学生");
        student.setRole("student");
        userMapper.insert(student);

        Course course = new Course();
        course.setCourseCode("CONC_" + suffix);
        course.setName("并发测试课程");
        course.setTeacher("测试教师");
        course.setDepartment("测试院系");
        course.setCredit(BigDecimal.ONE);
        course.setCapacity(10);
        course.setSelectedCount(0);
        course.setStatus(CourseStatus.OPEN.getValue());
        courseMapper.insert(course);

        try {
            int threadCount = 8;
            ExecutorService pool = Executors.newFixedThreadPool(threadCount);
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(threadCount);
            AtomicInteger successCount = new AtomicInteger();

            for (int i = 0; i < threadCount; i++) {
                pool.submit(() -> {
                    try {
                        start.await();
                        enrollmentService.enroll(student.getId(), course.getId());
                        successCount.incrementAndGet();
                    } catch (BusinessException ignored) {
                        // 唯一约束或名额校验拦截，属于预期结果
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }

            start.countDown();
            assertTrue(done.await(30, TimeUnit.SECONDS), "并发选课任务未在 30 秒内结束");
            pool.shutdownNow();

            assertEquals(1, successCount.get(), "并发选课只应成功一次");
            assertEquals(1, courseMapper.selectById(course.getId()).getSelectedCount(), "已选人数只应增加一次");
        } finally {
            enrollmentMapper.delete(new LambdaQueryWrapper<Enrollment>()
                    .eq(Enrollment::getStudentId, student.getId())
                    .eq(Enrollment::getCourseId, course.getId()));
            testDatabaseSupport.purgeCourses(course.getId());
            testDatabaseSupport.purgeUsers(student.getId());
        }
    }

    /**
     * 回归测试：两门上课时间完全重叠的课程，同一学生并发提交选课，只应成功一门。
     * 若 checkTimeConflict 的「先查后写」没有串行化保护，两笔都会通过校验并写入，
     * 导致课表出现冲突但仍返回成功。
     */
    @Test
    void concurrentEnrollOfConflictingCoursesShouldOnlySucceedOnce() throws Exception {
        String suffix = String.valueOf(System.currentTimeMillis());

        User student = new User();
        student.setUsername("conflict_" + suffix);
        student.setPassword("test-only");
        student.setName("时间冲突测试学生");
        student.setRole("student");
        userMapper.insert(student);

        Course first = newCourse("CONF_A_" + suffix, "冲突课程A");
        Course second = newCourse("CONF_B_" + suffix, "冲突课程B");
        courseMapper.insert(first);
        courseMapper.insert(second);

        CourseSchedule firstSchedule = newSchedule(first.getId());
        CourseSchedule secondSchedule = newSchedule(second.getId());
        courseScheduleMapper.insert(firstSchedule);
        courseScheduleMapper.insert(secondSchedule);

        try {
            CyclicBarrier barrier = new CyclicBarrier(2);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch done = new CountDownLatch(2);
            AtomicInteger successCount = new AtomicInteger();

            for (Long courseId : new Long[]{first.getId(), second.getId()}) {
                pool.submit(() -> {
                    try {
                        // 两线程尽量同时起跑，最大化复现「都读不到对方记录」的窗口
                        barrier.await(5, TimeUnit.SECONDS);
                        enrollmentService.enroll(student.getId(), courseId);
                        successCount.incrementAndGet();
                    } catch (BusinessException expected) {
                        // 时间冲突或名额校验拦截，属于预期结果
                    } catch (Exception e) {
                        // 锁等待超时、死锁等异常同样视为本次选课失败
                    } finally {
                        done.countDown();
                    }
                });
            }

            assertTrue(done.await(30, TimeUnit.SECONDS), "并发选课任务未在 30 秒内结束");
            pool.shutdownNow();

            assertEquals(1, successCount.get(), "上课时间冲突的两门课并发选课只应成功一门");
        } finally {
            for (Course course : new Course[]{first, second}) {
                enrollmentMapper.delete(new LambdaQueryWrapper<Enrollment>()
                        .eq(Enrollment::getStudentId, student.getId())
                        .eq(Enrollment::getCourseId, course.getId()));
                courseScheduleMapper.delete(new LambdaQueryWrapper<CourseSchedule>()
                        .eq(CourseSchedule::getCourseId, course.getId()));
                testDatabaseSupport.purgeCourses(course.getId());
            }
            testDatabaseSupport.purgeUsers(student.getId());
        }
    }

    private Course newCourse(String courseCode, String name) {
        Course course = new Course();
        course.setCourseCode(courseCode);
        course.setName(name);
        course.setTeacher("测试教师");
        course.setDepartment("测试院系");
        course.setCredit(BigDecimal.ONE);
        course.setCapacity(10);
        course.setSelectedCount(0);
        course.setStatus(CourseStatus.OPEN.getValue());
        return course;
    }

    /**
     * 两门冲突课程共用同一套时间安排：周一第 1-2 节，第 1-16 周。
     */
    private CourseSchedule newSchedule(Long courseId) {
        CourseSchedule schedule = new CourseSchedule();
        schedule.setCourseId(courseId);
        schedule.setDayOfWeek(1);
        schedule.setStartSection(1);
        schedule.setEndSection(2);
        schedule.setStartWeek(1);
        schedule.setEndWeek(16);
        schedule.setLocation("测试教室");
        return schedule;
    }
}
