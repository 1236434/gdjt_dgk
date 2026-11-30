package com.example.course.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.course.common.BusinessException;
import com.example.course.common.ResultCode;
import com.example.course.config.CourseSelectionProperties;
import com.example.course.dto.CourseView;
import com.example.course.dto.EnrollmentPolicy;
import com.example.course.dto.GradeAttempt;
import com.example.course.dto.MissingPrerequisiteRow;
import com.example.course.entity.Course;
import com.example.course.entity.Enrollment;
import com.example.course.entity.User;
import com.example.course.enums.CourseStatus;
import com.example.course.enums.EnrollmentStatus;
import com.example.course.mapper.CourseGradeMapper;
import com.example.course.mapper.CourseMapper;
import com.example.course.mapper.CourseScheduleMapper;
import com.example.course.mapper.EnrollmentMapper;
import com.example.course.mapper.UserMapper;
import com.example.course.service.EnrollmentService;
import com.example.course.support.CourseViewAssembler;
import com.example.course.support.TermSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EnrollmentServiceImpl implements EnrollmentService {

    private static final DateTimeFormatter DEADLINE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final EnrollmentMapper enrollmentMapper;
    private final CourseMapper courseMapper;
    private final CourseScheduleMapper courseScheduleMapper;
    private final CourseGradeMapper courseGradeMapper;
    private final UserMapper userMapper;
    private final CourseViewAssembler courseViewAssembler;
    private final CourseSelectionProperties selectionProperties;
    private final TermSupport termSupport;

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void enroll(Long studentId, Long courseId) {
        // 0. 选课窗口：非开放期直接拒绝，不必加锁、查库
        checkEnrollWindow();

        // 0.1 锁定该学生所在行，把同一学生的并发选课串行化。
        //    否则「查冲突 → 写记录」之间存在 TOCTOU 窗口：同时提交两门时间重叠的课，
        //    双方都读不到对方的记录，最终课表冲突却都能选上。
        //    隔离级别取 READ_COMMITTED：每条语句都读最新已提交数据，
        //    保证等到锁之后的冲突校验能看到前一个事务刚写入的记录。
        lockStudent(studentId);

        // 1. 课程状态必须为 OPEN
        Course course = courseMapper.selectById(courseId);
        if (course == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "课程不存在");
        }
        if (!Objects.equals(course.getStatus(), CourseStatus.OPEN.getValue())) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "课程未开放选课");
        }
        // 1.1 只能选当前学期的课：往届 / 未来学期的课程不在本轮选课范围内
        if (!termSupport.isCurrent(course.getTerm())) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "该课程属于 " + course.getTerm() + " 学期，不在本学期（"
                            + termSupport.current() + "）的选课范围内");
        }

        // 2. 不能重复选择同一门课（只判断 ACTIVE 记录）
        Long activeCount = enrollmentMapper.selectCount(new LambdaQueryWrapper<Enrollment>()
                .eq(Enrollment::getStudentId, studentId)
                .eq(Enrollment::getCourseId, courseId)
                .eq(Enrollment::getStatus, EnrollmentStatus.ACTIVE.getValue()));
        if (activeCount != null && activeCount > 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "不能重复选择同一门课程");
        }

        // 3. 重修判定：该课程编号此前是否有成绩记录。
        //    重修本身是合法的（挂科必须能重修），但「已及格还来选」属于刷分，
        //    是否允许由配置决定 —— 两类场景不能用一个开关粗暴处理。
        GradeAttempt history = courseGradeMapper.selectAttemptHistory(studentId, course.getCourseCode());
        boolean retake = history != null && history.getAttemptCount() != null && history.getAttemptCount() > 0;
        if (retake && isPassedScore(history.getBestScore())
                && !selectionProperties.isAllowRetakeAfterPass()) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "该课程已修过且已及格（最高 " + plain(history.getBestScore())
                            + " 分），当前不允许刷分重修");
        }

        // 4. 先修课程校验：把缺失的全部一次性返回，学生不用逐门试
        checkPrerequisites(studentId, courseId);

        // 5. 容量校验
        if (course.getSelectedCount() == null || course.getCapacity() == null
                || course.getSelectedCount() >= course.getCapacity()) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "课程名额已满");
        }

        // 6. 时间冲突校验：一条 SQL 完成区间重叠判定，并直接拿回冲突课程名
        String conflictCourseName = courseScheduleMapper.findConflictCourseName(studentId, courseId);
        if (conflictCourseName != null) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "与已选课程「" + conflictCourseName + "」的上课时间冲突");
        }

        // 7. 学分上限校验
        checkCreditLimit(studentId, course);

        // 8. 新增 ACTIVE 记录，并原子增加已选人数
        Enrollment enrollment = new Enrollment();
        enrollment.setStudentId(studentId);
        enrollment.setCourseId(courseId);
        enrollment.setStatus(EnrollmentStatus.ACTIVE.getValue());
        enrollment.setRetake(retake ? 1 : 0);
        enrollment.setCreatedAt(LocalDateTime.now());
        enrollment.setActiveKey(studentId + "-" + courseId);
        try {
            enrollmentMapper.insert(enrollment);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "不能重复选择同一门课程");
        }

        // 带条件的自增防止并发超额：直接比较列值，避免用到第 1 步读到的旧容量快照
        int updated = courseMapper.update(null, new LambdaUpdateWrapper<Course>()
                .eq(Course::getId, courseId)
                .eq(Course::getStatus, CourseStatus.OPEN.getValue())
                .apply("selected_count < capacity")
                .setSql("selected_count = selected_count + 1"));
        if (updated == 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "课程状态或名额已发生变化，请重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void cancel(Long studentId, Long courseId) {
        checkCancelDeadline();

        // 与选课共用同一把学生行锁，保证同一学生的选课 / 退课不会交错执行
        lockStudent(studentId);

        Enrollment enrollment = enrollmentMapper.selectOne(new LambdaQueryWrapper<Enrollment>()
                .eq(Enrollment::getStudentId, studentId)
                .eq(Enrollment::getCourseId, courseId)
                .eq(Enrollment::getStatus, EnrollmentStatus.ACTIVE.getValue())
                .last("LIMIT 1"));
        if (enrollment == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "未找到有效的选课记录");
        }

        // 仅更新仍为 ACTIVE 的记录，避免重复退课
        int updatedEnrollment = enrollmentMapper.update(null, new LambdaUpdateWrapper<Enrollment>()
                .eq(Enrollment::getId, enrollment.getId())
                .eq(Enrollment::getStatus, EnrollmentStatus.ACTIVE.getValue())
                .set(Enrollment::getStatus, EnrollmentStatus.CANCELLED.getValue())
                .set(Enrollment::getCancelledAt, LocalDateTime.now())
                .set(Enrollment::getActiveKey, null));
        if (updatedEnrollment == 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "选课记录状态已变更，请重试");
        }

        int updatedCourse = courseMapper.update(null, new LambdaUpdateWrapper<Course>()
                .eq(Course::getId, courseId)
                .gt(Course::getSelectedCount, 0)
                .setSql("selected_count = selected_count - 1"));
        if (updatedCourse == 0) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), "课程已选人数数据异常");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<CourseView> getMyCourses(Long studentId, String term) {
        List<Long> courseIds = getActiveCourseIds(studentId);
        if (courseIds.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<Course> query = new LambdaQueryWrapper<Course>()
                .in(Course::getId, courseIds)
                .orderByAsc(Course::getId);
        // 选课记录挂在课程上，课程带学期，所以按课程学期过滤即可
        termSupport.applyScope(query, StringUtils.hasText(term) ? term : termSupport.current());
        List<CourseView> views = courseViewAssembler.assemble(courseMapper.selectList(query));
        // 重修标记给前端展示用：该课程编号此前有任何成绩记录即算重修。
        // 这里按当前成绩实时判断（而不是读 enrollment.retake）：学生关心的是「这门课我修过没有」，
        // 不是「当初选课时算不算重修」，两者在教务改过分后可能不一致。
        java.util.Set<String> attempted =
                new java.util.HashSet<>(courseGradeMapper.selectAttemptedCourseCodes(studentId));
        views.forEach(view -> view.setRetake(attempted.contains(view.getCourseCode())));
        return views;
    }

    @Override
    public EnrollmentPolicy getPolicy() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime deadline = selectionProperties.getCancelDeadlineTime();
        boolean cancelAllowed = deadline == null || !now.isAfter(deadline);
        return new EnrollmentPolicy(termSupport.current(), selectionProperties.getMaxCredits(),
                selectionProperties.getPassingScore(),
                selectionProperties.getEnrollStartTime(),
                selectionProperties.getEnrollEndTime(),
                selectionProperties.isEnrollOpen(now),
                deadline,
                cancelAllowed);
    }

    /**
     * 当前学生所有 ACTIVE 选课记录对应的课程 ID。
     */
    private List<Long> getActiveCourseIds(Long studentId) {
        return enrollmentMapper.selectList(new LambdaQueryWrapper<Enrollment>()
                        .select(Enrollment::getCourseId)
                        .eq(Enrollment::getStudentId, studentId)
                        .eq(Enrollment::getStatus, EnrollmentStatus.ACTIVE.getValue()))
                .stream()
                .map(Enrollment::getCourseId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    /**
     * 先修课程校验：要求学生对每门先修课都有成绩记录，且最高分达到及格线。
     *
     * <p>判定依据是 course_grade（教务端录入的成绩），不再看选课记录：
     * 「选过课」不等于「修完并及格」，重修多学期时取最高分。
     */
    private void checkPrerequisites(Long studentId, Long courseId) {
        BigDecimal passingScore = selectionProperties.getPassingScore();
        List<MissingPrerequisiteRow> missing =
                courseGradeMapper.selectMissingPrerequisites(studentId, courseId, passingScore);
        if (missing == null || missing.isEmpty()) {
            return;
        }
        // 区分「未修」与「修了但没及格」，学生能直接知道要不要重修
        String detail = missing.stream()
                .map(row -> row.getBestScore() == null
                        ? "「" + row.getName() + "」未修"
                        : "「" + row.getName() + "」最高 " + plain(row.getBestScore()) + " 分")
                .collect(Collectors.joining("、"));
        throw new BusinessException(ResultCode.CONFLICT.getCode(),
                "先修课程未达到要求：" + detail + "，需成绩达到 " + plain(passingScore) + " 分");
    }

    /**
     * 选课窗口校验：未开始或已结束时拒绝，配置为空表示该侧不限制。
     */
    private void checkEnrollWindow() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = selectionProperties.getEnrollStartTime();
        if (start != null && now.isBefore(start)) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "选课尚未开始（" + start.format(DEADLINE_FORMATTER) + " 开放）");
        }
        LocalDateTime end = selectionProperties.getEnrollEndTime();
        if (end != null && now.isAfter(end)) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "选课已结束（" + end.format(DEADLINE_FORMATTER) + " 截止），如需调整请联系教务");
        }
    }

    /**
     * 退课截止时间校验：配置为空表示不限制。
     */
    private void checkCancelDeadline() {
        LocalDateTime deadline = selectionProperties.getCancelDeadlineTime();
        if (deadline != null && LocalDateTime.now().isAfter(deadline)) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "已过退课截止时间（" + deadline.format(DEADLINE_FORMATTER) + "），如需调整请联系教务");
        }
    }

    /**
     * 学分上限校验：已选学分 + 本课学分 不得超过 maxCredits。
     */
    private void checkCreditLimit(Long studentId, Course course) {
        BigDecimal courseCredit = course.getCredit();
        BigDecimal maxCredits = selectionProperties.getMaxCredits();
        if (courseCredit == null || maxCredits == null) {
            return;
        }
        BigDecimal currentCredits = enrollmentMapper.sumActiveCredits(studentId,
                termSupport.scopeTerms(null));
        if (currentCredits == null) {
            currentCredits = BigDecimal.ZERO;
        }
        if (currentCredits.add(courseCredit).compareTo(maxCredits) > 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "超过本学期选课学分上限（" + plain(maxCredits) + " 分）：当前已选 "
                            + plain(currentCredits) + " 分，本课程 " + plain(courseCredit) + " 分");
        }
    }

    private String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    /** 历史最高分是否已达及格线；无成绩返回 false */
    private boolean isPassedScore(BigDecimal bestScore) {
        BigDecimal passingScore = selectionProperties.getPassingScore();
        return bestScore != null && passingScore != null && bestScore.compareTo(passingScore) >= 0;
    }

    /**
     * 对 user 行加排他锁（SELECT ... FOR UPDATE），作为「同一学生选课 / 退课」的串行化屏障。
     * 锁顺序固定为 user → course，选课与退课一致，不构成环路，不会死锁。
     */
    private void lockStudent(Long studentId) {
        User locked = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .select(User::getId)
                .eq(User::getId, studentId)
                .last("FOR UPDATE"));
        if (locked == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "学生不存在");
        }
    }
}
