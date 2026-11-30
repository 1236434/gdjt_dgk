package com.example.course.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.course.common.AuditAction;
import com.example.course.common.BusinessException;
import com.example.course.common.PageResult;
import com.example.course.common.PasswordPolicy;
import com.example.course.common.ResultCode;
import com.example.course.dto.PasswordResetRequest;
import com.example.course.dto.UserFormRequest;
import com.example.course.dto.UserView;
import com.example.course.entity.Course;
import com.example.course.entity.CourseGrade;
import com.example.course.entity.Enrollment;
import com.example.course.entity.User;
import com.example.course.mapper.CourseGradeMapper;
import com.example.course.mapper.CourseMapper;
import com.example.course.mapper.EnrollmentMapper;
import com.example.course.mapper.UserMapper;
import com.example.course.security.LoginAttemptService;
import com.example.course.service.AuditService;
import com.example.course.service.UserAdminService;
import com.example.course.support.TeacherNameSynchronizer;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class UserAdminServiceImpl implements UserAdminService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> ROLES = Set.of("student", "teacher", "admin");

    private final UserMapper userMapper;
    private final EnrollmentMapper enrollmentMapper;
    private final CourseGradeMapper courseGradeMapper;
    private final CourseMapper courseMapper;
    private final BCryptPasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttemptService;
    private final TeacherNameSynchronizer teacherNameSynchronizer;
    private final AuditService auditService;

    @Override
    public PageResult<UserView> list(String keyword, String role, Integer status, int pageNum, int pageSize) {
        int safePageNum = Math.max(pageNum, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);

        LambdaQueryWrapper<User> query = new LambdaQueryWrapper<User>()
                .select(User::getId, User::getUsername, User::getName, User::getRole,
                        User::getDepartment, User::getStatus, User::getCreatedAt)
                .orderByAsc(User::getId);
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            query.and(wrapper -> wrapper.like(User::getUsername, trimmed)
                    .or().like(User::getName, trimmed));
        }
        if (StringUtils.hasText(role)) {
            query.eq(User::getRole, role.trim());
        }
        if (status != null) {
            query.eq(User::getStatus, status);
        }

        Page<User> page = userMapper.selectPage(new Page<>(safePageNum, safePageSize), query);
        List<UserView> records = page.getRecords().stream().map(UserView::from).toList();
        return PageResult.of(page, records);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(UserFormRequest request) {
        String username = request.getUsername().trim();
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "账号已存在");
        }
        if (!StringUtils.hasText(request.getPassword())) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "初始密码不能为空");
        }
        // DTO 上有 @Pattern，但直接调 Service（测试、内部任务）不会经过校验，这里再兜一次
        PasswordPolicy.requireValid(request.getPassword());

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setName(request.getName().trim());
        user.setRole(request.getRole());
        user.setDepartment(normalizeDepartment(request.getDepartment()));
        user.setStatus(1);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "账号已存在");
        }
        auditService.record(AuditAction.USER_CREATE, "USER", user.getId(),
                String.format("新增账号 %s（%s，%s）", user.getUsername(), user.getName(), user.getRole()));
        return user.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, UserFormRequest request) {
        User user = requireUser(id);
        String newRole = request.getRole();
        if (!newRole.equals(user.getRole())) {
            if (hasBusinessData(id)) {
                throw new BusinessException(ResultCode.CONFLICT.getCode(),
                        "该用户已有选课、成绩或授课数据，不能修改角色");
            }
            if ("admin".equals(user.getRole())) {
                requireAnotherEnabledAdmin(id);
            }
        }
        String newName = request.getName().trim();
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, id)
                .set(User::getName, newName)
                .set(User::getRole, newRole)
                .set(User::getDepartment, normalizeDepartment(request.getDepartment())));
        // 课程列表直接展示 course.teacher 这个姓名副本，改名后要回写，否则列表还是旧姓名
        teacherNameSynchronizer.sync(id, newName);
        String roleNote = newRole.equals(user.getRole()) ? ""
                : String.format("，角色 %s → %s", user.getRole(), newRole);
        auditService.record(AuditAction.USER_UPDATE, "USER", id,
                String.format("修改账号 %s：姓名 %s → %s%s", user.getUsername(), user.getName(), newName, roleNote));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long id, PasswordResetRequest request) {
        User user = requireUser(id);
        PasswordPolicy.requireValid(request.getNewPassword());
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, id)
                .set(User::getPassword, passwordEncoder.encode(request.getNewPassword())));
        // 重置密码后顺手解除登录锁定，否则用户拿到新密码还要等锁定期结束
        loginAttemptService.reset(user.getUsername());
        auditService.record(AuditAction.USER_RESET_PASSWORD, "USER", id,
                String.format("重置账号 %s 的密码", user.getUsername()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Integer status, Long operatorId) {
        User user = requireUser(id);
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "账号状态只能是 0 或 1");
        }
        if (status == 0) {
            if (id.equals(operatorId)) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "不能禁用当前登录账号");
            }
            if ("admin".equals(user.getRole())) {
                requireAnotherEnabledAdmin(id);
            }
        }
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, id)
                .set(User::getStatus, status));
        auditService.record(AuditAction.USER_STATUS, "USER", id,
                String.format("%s账号 %s", status == 1 ? "启用" : "禁用", user.getUsername()));
    }

    private User requireUser(Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "用户不存在");
        }
        return user;
    }

    /**
     * 判断用户是否已产生业务数据：有选课、成绩或授课课程时不允许改角色，
     * 否则学生会带着选课记录变成教师，数据口径全乱。
     */
    private boolean hasBusinessData(Long userId) {
        Long enrollments = enrollmentMapper.selectCount(new LambdaQueryWrapper<Enrollment>()
                .eq(Enrollment::getStudentId, userId));
        if (enrollments != null && enrollments > 0) {
            return true;
        }
        Long grades = courseGradeMapper.selectCount(new LambdaQueryWrapper<CourseGrade>()
                .eq(CourseGrade::getStudentId, userId));
        if (grades != null && grades > 0) {
            return true;
        }
        Long courses = courseMapper.selectCount(new LambdaQueryWrapper<Course>()
                .eq(Course::getTeacherId, userId));
        return courses != null && courses > 0;
    }

    /**
     * 管理员降级 / 禁用前的兜底：系统至少要留一个可用的管理员，否则没人能再进后台。
     */
    private void requireAnotherEnabledAdmin(Long excludeId) {
        Long others = userMapper.selectCount(new LambdaQueryWrapper<User>()
                .eq(User::getRole, "admin")
                .eq(User::getStatus, 1)
                .ne(User::getId, excludeId));
        if (others == null || others == 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "系统至少需要保留一个可用的管理员账号");
        }
    }

    private String normalizeDepartment(String department) {
        return StringUtils.hasText(department) ? department.trim() : null;
    }
}
