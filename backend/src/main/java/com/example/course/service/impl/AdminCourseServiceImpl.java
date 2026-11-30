package com.example.course.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.course.common.AuditAction;
import com.example.course.common.BusinessException;
import com.example.course.common.PageResult;
import com.example.course.common.ResultCode;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.CourseView;
import com.example.course.dto.ScheduleForm;
import com.example.course.dto.StudentEnrollmentItem;
import com.example.course.dto.TeacherOption;
import com.example.course.entity.Course;
import com.example.course.entity.CoursePrerequisite;
import com.example.course.entity.CourseSchedule;
import com.example.course.entity.Enrollment;
import com.example.course.entity.User;
import com.example.course.enums.EnrollmentStatus;
import com.example.course.mapper.CourseMapper;
import com.example.course.mapper.CoursePrerequisiteMapper;
import com.example.course.mapper.CourseScheduleMapper;
import com.example.course.mapper.EnrollmentMapper;
import com.example.course.mapper.UserMapper;
import com.example.course.service.AdminCourseService;
import com.example.course.service.AuditService;
import com.example.course.support.CourseViewAssembler;
import com.example.course.support.TermSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminCourseServiceImpl implements AdminCourseService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CourseMapper courseMapper;
    private final CourseScheduleMapper courseScheduleMapper;
    private final CoursePrerequisiteMapper coursePrerequisiteMapper;
    private final EnrollmentMapper enrollmentMapper;
    private final UserMapper userMapper;
    private final CourseViewAssembler courseViewAssembler;
    private final AuditService auditService;
    private final TermSupport termSupport;

    @Override
    public PageResult<CourseView> list(String keyword, String department, String term, String role, Long userId,
                                       int pageNum, int pageSize) {
        int safePageNum = Math.max(pageNum, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);

        LambdaQueryWrapper<Course> query = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            query.and(wrapper -> wrapper.like(Course::getName, trimmed)
                    .or().like(Course::getCourseCode, trimmed)
                    .or().like(Course::getTeacher, trimmed));
        }
        if (StringUtils.hasText(department)) {
            query.eq(Course::getDepartment, department.trim());
        }
        // 不传学期表示看全部学期（教务端翻历史课程）；传了就精确到该学期
        termSupport.applyScope(query, term);
        // 教师只能看到自己授课的课程；管理员不限
        applyTeacherScope(query, resolveTeacherScope(role, userId));
        query.orderByAsc(Course::getId);

        Page<Course> page = new Page<>(safePageNum, safePageSize);
        Page<Course> result = courseMapper.selectPage(page, query);
        return PageResult.of(result, courseViewAssembler.assemble(result.getRecords()));
    }

    @Override
    public List<TeacherOption> listTeachers() {
        return userMapper.selectList(new LambdaQueryWrapper<User>()
                        .eq(User::getRole, "teacher")
                        .orderByAsc(User::getId))
                .stream()
                .map(user -> new TeacherOption(user.getId(), user.getUsername(), user.getName(), user.getDepartment()))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(CourseFormRequest request) {
        validateSchedules(request.getSchedules());
        String term = termSupport.normalize(request.getTerm());
        ensureCourseCodeAvailable(request.getCourseCode(), term, null);
        User teacherAccount = resolveTeacherAccount(request.getTeacherId());
        // 新课程还不可能成为别人的先修课，因此只需校验存在性，不会成环
        ensurePrerequisitesExist(request.getPrerequisiteIds(), null);

        Course course = new Course();
        applyForm(course, request, teacherAccount);
        course.setTerm(term);
        course.setSelectedCount(0);
        course.setDeleted(0L);
        courseMapper.insert(course);

        replaceSchedules(course.getId(), request.getSchedules());
        replacePrerequisites(course.getId(), request.getPrerequisiteIds());
        auditService.record(AuditAction.COURSE_CREATE, "COURSE", course.getId(),
                String.format("新增课程 %s %s（%s，教师 %s，%s 学分，容量 %d）",
                        course.getCourseCode(), course.getName(), term, course.getTeacher(),
                        course.getCredit(), course.getCapacity()));
        return course.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long courseId, CourseFormRequest request) {
        validateSchedules(request.getSchedules());
        Course existing = requireCourse(courseId);
        String term = termSupport.normalize(request.getTerm());
        ensureCourseCodeAvailable(request.getCourseCode(), term, courseId);
        User teacherAccount = resolveTeacherAccount(request.getTeacherId());
        ensurePrerequisitesExist(request.getPrerequisiteIds(), courseId);
        ensureNoPrerequisiteCycle(courseId, request.getPrerequisiteIds());

        int selectedCount = existing.getSelectedCount() == null ? 0 : existing.getSelectedCount();
        if (request.getCapacity() < selectedCount) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "课程容量不能小于当前已选人数（" + selectedCount + " 人）");
        }
        // 已有学生选课时禁止改学期：选课记录挂在课程上，一改学期整批学生就被挪到别的学期
        if (selectedCount > 0 && !term.equals(existing.getTerm())) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "已有 " + selectedCount + " 名学生选课，无法修改开课学期；请先把这些学生退课后再调整");
        }
        // 已有学生选课时禁止改动上课时间：否则这些学生的课表会静默变成冲突状态
        if (selectedCount > 0 && !schedulesEqual(courseId, request.getSchedules())) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "已有 " + selectedCount + " 名学生选课，无法修改上课时间；请先把这些学生退课后再调整");
        }

        String teacherName = teacherAccount != null ? teacherAccount.getName() : request.getTeacher().trim();
        Long teacherId = teacherAccount != null ? teacherAccount.getId() : null;

        // 只更新表单涉及的列。不能整实体 updateById：
        // 那样会把开头读到的 selectedCount 一并写回，覆盖并发选课刚做的自增。
        // teacher_id 也要能置空（解绑账号），所以用 set(...) 显式写入而不是靠非空判断。
        courseMapper.update(null, new LambdaUpdateWrapper<Course>()
                .eq(Course::getId, courseId)
                .set(Course::getCourseCode, request.getCourseCode().trim())
                .set(Course::getTerm, term)
                .set(Course::getName, request.getName().trim())
                .set(Course::getTeacher, teacherName)
                .set(Course::getTeacherId, teacherId)
                .set(Course::getDepartment, request.getDepartment().trim())
                .set(Course::getCredit, request.getCredit())
                .set(Course::getCapacity, request.getCapacity())
                .set(Course::getStatus, request.getStatus()));

        if (selectedCount == 0) {
            replaceSchedules(courseId, request.getSchedules());
        }
        // 先修关系与上课时间无关，任何时候都可以调整（不影响在读学生的课表）
        replacePrerequisites(courseId, request.getPrerequisiteIds());
        auditService.record(AuditAction.COURSE_UPDATE, "COURSE", courseId,
                String.format("修改课程 %s %s（%s，教师 %s，容量 %d，状态 %s）",
                        request.getCourseCode(), request.getName().trim(), term, teacherName,
                        request.getCapacity(), request.getStatus() == 1 ? "开放" : "关闭"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long courseId, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "选课状态只能是 0（关闭）或 1（开放）");
        }
        Course course = requireCourse(courseId);
        int updated = courseMapper.update(null, new LambdaUpdateWrapper<Course>()
                .eq(Course::getId, courseId)
                .set(Course::getStatus, status));
        if (updated == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "课程不存在");
        }
        auditService.record(AuditAction.COURSE_STATUS, "COURSE", courseId,
                String.format("%s课程 %s %s（%s）的选课", status == 1 ? "开放" : "关闭",
                        course.getCourseCode(), course.getName(), course.getTerm()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long courseId) {
        Course course = requireCourse(courseId);

        // 1. 取消全部有效选课，保留记录（status=0）作为历史
        int cancelled = enrollmentMapper.update(null, new LambdaUpdateWrapper<Enrollment>()
                .eq(Enrollment::getCourseId, courseId)
                .eq(Enrollment::getStatus, EnrollmentStatus.ACTIVE.getValue())
                .set(Enrollment::getStatus, EnrollmentStatus.CANCELLED.getValue())
                .set(Enrollment::getCancelledAt, LocalDateTime.now())
                .set(Enrollment::getActiveKey, null));
        if (cancelled > 0) {
            courseMapper.update(null, new LambdaUpdateWrapper<Course>()
                    .eq(Course::getId, courseId)
                    .set(Course::getSelectedCount, 0));
        }

        // 2. 先修关系是纯结构数据，物理删除，避免残留指向已删除课程的边
        coursePrerequisiteMapper.delete(new LambdaQueryWrapper<CoursePrerequisite>()
                .eq(CoursePrerequisite::getCourseId, courseId)
                .or()
                .eq(CoursePrerequisite::getPrerequisiteCourseId, courseId));

        // 3. 软删除课程本身：时间安排与选课记录都留在库里，历史可查
        courseMapper.deleteById(courseId);
        auditService.record(AuditAction.COURSE_DELETE, "COURSE", courseId,
                String.format("删除课程 %s %s（%s，同步取消 %d 条有效选课）",
                        course.getCourseCode(), course.getName(), course.getTerm(), cancelled));
        log.info("课程已删除（软删除） courseId={} 同步取消选课 {} 条", courseId, cancelled);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudentEnrollmentItem> listEnrollments(Long courseId, String role, Long userId) {
        Course course = requireCourse(courseId);
        if (!canManage(course, resolveTeacherScope(role, userId))) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "只能查看自己授课课程的选课名单");
        }
        return enrollmentMapper.selectActiveStudents(courseId);
    }

    /**
     * 教师维度：id 用于精确匹配已绑定账号的课程，name 用于兜底匹配尚未绑定账号的老课程。
     */
    private record TeacherScope(Long id, String name) {
    }

    /**
     * 教师角色返回其归属范围；管理员返回 null 表示不限定。
     */
    private TeacherScope resolveTeacherScope(String role, Long userId) {
        if (!"teacher".equals(role)) {
            return null;
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "用户不存在");
        }
        return new TeacherScope(user.getId(), user.getName());
    }

    /**
     * 教师只能操作自己的课程：已绑定账号的按 teacher_id 判定，
     * 未绑定的老数据退化为按姓名判定（同名学生会被视为同一授课人）。
     */
    private void applyTeacherScope(LambdaQueryWrapper<Course> query, TeacherScope scope) {
        if (scope == null) {
            return;
        }
        query.and(wrapper -> wrapper
                .eq(Course::getTeacherId, scope.id())
                .or(unbound -> unbound
                        .isNull(Course::getTeacherId)
                        .eq(Course::getTeacher, scope.name())));
    }

    private boolean canManage(Course course, TeacherScope scope) {
        if (scope == null) {
            return true;
        }
        if (course.getTeacherId() != null) {
            return Objects.equals(course.getTeacherId(), scope.id());
        }
        return Objects.equals(course.getTeacher(), scope.name());
    }

    private Course requireCourse(Long courseId) {
        Course course = courseMapper.selectById(courseId);
        if (course == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "课程不存在");
        }
        return course;
    }

    /**
     * 校验并返回授课教师账号；teacherId 为空时返回 null，表示这门课只记姓名、不绑定账号。
     */
    private User resolveTeacherAccount(Long teacherId) {
        if (teacherId == null) {
            return null;
        }
        User user = userMapper.selectById(teacherId);
        if (user == null || !"teacher".equals(user.getRole())) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "授课教师账号不存在或该账号不是教师");
        }
        return user;
    }

    /**
     * 同一课程编号在同一学期内唯一；不同学期可以各开一次（学期维度改造后编号不再全局唯一）。
     */
    private void ensureCourseCodeAvailable(String courseCode, String term, Long excludeId) {
        LambdaQueryWrapper<Course> query = new LambdaQueryWrapper<Course>()
                .eq(Course::getCourseCode, courseCode.trim())
                .eq(Course::getTerm, term);
        if (excludeId != null) {
            query.ne(Course::getId, excludeId);
        }
        Long count = courseMapper.selectCount(query);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "课程编号「" + courseCode.trim() + "」在 " + term + " 已存在");
        }
    }

    private void applyForm(Course course, CourseFormRequest request, User teacherAccount) {
        course.setCourseCode(request.getCourseCode().trim());
        course.setName(request.getName().trim());
        if (teacherAccount != null) {
            // 绑定了账号就以账号姓名为准，避免 teacher 与 teacher_id 对不上
            course.setTeacher(teacherAccount.getName());
            course.setTeacherId(teacherAccount.getId());
        } else {
            course.setTeacher(request.getTeacher().trim());
            course.setTeacherId(null);
        }
        course.setDepartment(request.getDepartment().trim());
        course.setCredit(request.getCredit());
        course.setCapacity(request.getCapacity());
        course.setStatus(request.getStatus());
    }

    private void validateSchedules(List<ScheduleForm> schedules) {
        for (int i = 0; i < schedules.size(); i++) {
            ScheduleForm form = schedules.get(i);
            String prefix = "第 " + (i + 1) + " 条时间安排：";
            if (form.getEndSection() < form.getStartSection()) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), prefix + "结束节次不能小于开始节次");
            }
            if (form.getEndWeek() < form.getStartWeek()) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), prefix + "结束周次不能小于开始周次");
            }
        }
    }

    private void replaceSchedules(Long courseId, List<ScheduleForm> schedules) {
        courseScheduleMapper.delete(new LambdaQueryWrapper<CourseSchedule>()
                .eq(CourseSchedule::getCourseId, courseId));
        for (ScheduleForm form : schedules) {
            CourseSchedule schedule = new CourseSchedule();
            schedule.setCourseId(courseId);
            schedule.setDayOfWeek(form.getDayOfWeek());
            schedule.setStartSection(form.getStartSection());
            schedule.setEndSection(form.getEndSection());
            schedule.setStartWeek(form.getStartWeek());
            schedule.setEndWeek(form.getEndWeek());
            schedule.setLocation(form.getLocation().trim());
            courseScheduleMapper.insert(schedule);
        }
    }

    private void replacePrerequisites(Long courseId, List<Long> prerequisiteIds) {
        coursePrerequisiteMapper.delete(new LambdaQueryWrapper<CoursePrerequisite>()
                .eq(CoursePrerequisite::getCourseId, courseId));
        if (prerequisiteIds == null || prerequisiteIds.isEmpty()) {
            return;
        }
        for (Long prerequisiteId : prerequisiteIds.stream().distinct().toList()) {
            CoursePrerequisite relation = new CoursePrerequisite();
            relation.setCourseId(courseId);
            relation.setPrerequisiteCourseId(prerequisiteId);
            coursePrerequisiteMapper.insert(relation);
        }
    }

    /**
     * 先修课程必须真实存在且未删除；selfId 非空时额外校验不能以自己为先修课。
     */
    private void ensurePrerequisitesExist(Collection<Long> prerequisiteIds, Long selfId) {
        if (prerequisiteIds == null || prerequisiteIds.isEmpty()) {
            return;
        }
        List<Long> distinct = prerequisiteIds.stream().distinct().toList();
        if (selfId != null && distinct.contains(selfId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "课程不能以自己为先修课");
        }
        // 走 MyBatis-Plus 的 selectList，会自动带上 deleted = 0，已删除的课程不能当先修课
        int found = courseMapper.selectList(new LambdaQueryWrapper<Course>()
                .select(Course::getId)
                .in(Course::getId, distinct)).size();
        if (found != distinct.size()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "部分先修课程不存在或已被删除");
        }
    }

    /**
     * 环路检测：新增 A 的先修课 P 时，若从 P 出发沿「先修」边能走回 A，说明 A 已经（间接）是 P 的先修课。
     * 先修关系图很小（课程量级），直接全量加载在内存里做 DFS 即可。
     */
    private void ensureNoPrerequisiteCycle(Long courseId, List<Long> prerequisiteIds) {
        if (prerequisiteIds == null || prerequisiteIds.isEmpty()) {
            return;
        }
        Map<Long, List<Long>> graph = new HashMap<>();
        for (CoursePrerequisite relation : coursePrerequisiteMapper.selectList(null)) {
            graph.computeIfAbsent(relation.getCourseId(), key -> new ArrayList<>())
                    .add(relation.getPrerequisiteCourseId());
        }
        for (Long prerequisiteId : prerequisiteIds.stream().distinct().toList()) {
            if (reaches(graph, prerequisiteId, courseId, new HashSet<>())) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                        "先修关系存在环路：「" + courseName(prerequisiteId) + "」已经（间接）以本课程为先修课");
            }
        }
    }

    private boolean reaches(Map<Long, List<Long>> graph, Long from, Long target, Set<Long> visited) {
        if (Objects.equals(from, target)) {
            return true;
        }
        if (!visited.add(from)) {
            return false;
        }
        for (Long next : graph.getOrDefault(from, List.of())) {
            if (reaches(graph, next, target, visited)) {
                return true;
            }
        }
        return false;
    }

    private String courseName(Long courseId) {
        Course course = courseMapper.selectById(courseId);
        return course == null ? String.valueOf(courseId) : course.getName();
    }

    /**
     * 比较「库中已有安排」与「提交的安排」是否等价（顺序无关）。
     */
    private boolean schedulesEqual(Long courseId, List<ScheduleForm> forms) {
        Set<String> existing = courseScheduleMapper.selectList(new LambdaQueryWrapper<CourseSchedule>()
                        .eq(CourseSchedule::getCourseId, courseId))
                .stream()
                .map(this::scheduleKey)
                .collect(Collectors.toSet());
        Set<String> target = forms.stream().map(this::scheduleKey).collect(Collectors.toSet());
        return existing.equals(target);
    }

    private String scheduleKey(CourseSchedule schedule) {
        return String.join("-", String.valueOf(schedule.getDayOfWeek()),
                String.valueOf(schedule.getStartSection()),
                String.valueOf(schedule.getEndSection()),
                String.valueOf(schedule.getStartWeek()),
                String.valueOf(schedule.getEndWeek()),
                Objects.toString(schedule.getLocation(), ""));
    }

    private String scheduleKey(ScheduleForm form) {
        return String.join("-", String.valueOf(form.getDayOfWeek()),
                String.valueOf(form.getStartSection()),
                String.valueOf(form.getEndSection()),
                String.valueOf(form.getStartWeek()),
                String.valueOf(form.getEndWeek()),
                form.getLocation() == null ? "" : form.getLocation().trim());
    }
}
