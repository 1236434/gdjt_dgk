package com.example.course.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.course.common.AuditAction;
import com.example.course.common.BusinessException;
import com.example.course.common.PasswordPolicy;
import com.example.course.common.ResultCode;
import com.example.course.dto.ChangePasswordRequest;
import com.example.course.dto.LoginRequest;
import com.example.course.dto.LoginResponse;
import com.example.course.dto.ProfileView;
import com.example.course.dto.RegisterRequest;
import com.example.course.dto.RegisterResult;
import com.example.course.dto.UpdateProfileRequest;
import com.example.course.entity.User;
import com.example.course.mapper.UserMapper;
import com.example.course.security.JwtTokenProvider;
import com.example.course.config.SecurityProperties;
import com.example.course.security.LoginAttemptService;
import com.example.course.security.RegisterGuard;
import com.example.course.service.AuditService;
import com.example.course.service.AuthService;
import com.example.course.support.TeacherNameSynchronizer;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final LoginAttemptService loginAttemptService;
    private final TeacherNameSynchronizer teacherNameSynchronizer;
    private final AuditService auditService;
    private final SecurityProperties securityProperties;
    private final RegisterGuard registerGuard;

    @Override
    public LoginResponse login(LoginRequest request) {
        String username = request.getUsername().trim();

        // 先看是否处于锁定期：锁定期间不查库、不比密码，避免继续被撞库
        loginAttemptService.checkAllowed(username);

        User user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username));
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            loginAttemptService.recordFailure(username);
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "用户名或密码错误");
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            // 密码对了才提示禁用，避免通过报错差异探测账号是否存在
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "账号已被禁用，请联系管理员");
        }

        loginAttemptService.reset(username);
        String token = jwtTokenProvider.createToken(user.getId(), user.getUsername(), user.getRole());
        return new LoginResponse(token, user.getId(), user.getUsername(), user.getName(), user.getRole());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RegisterResult register(RegisterRequest request, String clientIp) {
        SecurityProperties.Register policy = securityProperties.getRegister();
        if (!policy.isEnabled()) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(),
                    "暂未开放自助注册，请联系教务创建账号");
        }
        // 先限流再查库：否则被刷时每次请求都要打一次数据库
        registerGuard.checkAndRecord(clientIp);
        PasswordPolicy.requireValid(request.getPassword());

        String username = request.getUsername().trim();
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "学号「" + username + "」已被注册，请直接登录或联系教务");
        }

        boolean pending = policy.isRequiresApproval();
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setName(request.getName().trim());
        // 角色写死 student：注册接口一旦能被用来造教师 / 管理员，整个权限体系就形同虚设
        user.setRole("student");
        user.setDepartment(StringUtils.hasText(request.getDepartment())
                ? request.getDepartment().trim()
                : policy.getDefaultDepartment());
        user.setStatus(pending ? 0 : 1);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            // 并发注册同一学号时由唯一键兜底
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "学号「" + username + "」已被注册，请直接登录或联系教务");
        }

        auditService.record(AuditAction.USER_REGISTER, "USER", user.getId(),
                String.format("学生自助注册账号 %s（%s，%s）%s", username, user.getName(),
                        user.getDepartment(), pending ? "，待审核" : ""));
        return new RegisterResult(username, pending,
                pending ? "注册成功，请等待管理员审核通过后登录" : "注册成功，请使用新账号登录");
    }

    @Override
    public ProfileView getProfile(Long userId) {
        return ProfileView.from(requireUser(userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProfile(Long userId, UpdateProfileRequest request) {
        requireUser(userId);
        String newName = request.getName().trim();
        // 只更新这两列，避免把并发修改的密码、角色覆盖回旧值
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getName, newName)
                .set(User::getDepartment,
                        StringUtils.hasText(request.getDepartment()) ? request.getDepartment().trim() : null));
        // 教师自己改名同样要回写课程上的姓名副本
        teacherNameSynchronizer.sync(userId, newName);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = requireUser(userId);
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "原密码不正确");
        }
        // 先确认身份再谈新密码强度：否则攻击者可以借密码策略的报错差异试探原密码
        PasswordPolicy.requireValid(request.getNewPassword());
        if (request.getOldPassword().equals(request.getNewPassword())) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "新密码不能与原密码相同");
        }
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getPassword, passwordEncoder.encode(request.getNewPassword())));
        auditService.record(AuditAction.PASSWORD_CHANGE, "ACCOUNT", userId,
                String.format("账号 %s 修改了自己的密码", user.getUsername()));
    }

    private User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "用户不存在");
        }
        return user;
    }
}
