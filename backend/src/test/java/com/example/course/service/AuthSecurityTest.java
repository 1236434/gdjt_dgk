package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.ChangePasswordRequest;
import com.example.course.dto.LoginRequest;
import com.example.course.dto.ProfileView;
import com.example.course.dto.UpdateProfileRequest;
import com.example.course.entity.User;
import com.example.course.mapper.UserMapper;
import com.example.course.security.LoginAttemptService;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 登录安全与个人中心：失败锁定、禁用账号、改资料、改密码。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class AuthSecurityTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void loginShouldBeLockedAfterRepeatedFailures() {
        String username = "lock_" + System.currentTimeMillis();
        User user = student(username, "123456");

        try {
            for (int i = 0; i < 5; i++) {
                BusinessException ex = assertThrows(BusinessException.class,
                        () -> authService.login(login(username, "wrong-password")));
                assertEquals(401, ex.getCode());
            }
            // 第 6 次即使密码正确也被锁定：连密码都不再校验
            BusinessException locked = assertThrows(BusinessException.class,
                    () -> authService.login(login(username, "123456")));
            assertEquals(429, locked.getCode());
            assertTrue(locked.getMessage().contains("分钟"), locked.getMessage());

            // 管理员重置密码 / 锁定期结束后可以正常登录
            loginAttemptService.reset(username);
            assertNotNull(authService.login(login(username, "123456")).getToken());
        } finally {
            loginAttemptService.reset(username);
            testDatabaseSupport.purgeUsers(user.getId());
        }
    }

    @Test
    void disabledUserCannotLogin() {
        String username = "disabled_" + System.currentTimeMillis();
        User user = student(username, "123456");
        userMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId())
                .set(User::getStatus, 0));

        try {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> authService.login(login(username, "123456")));
            assertEquals(403, ex.getCode());
            assertTrue(ex.getMessage().contains("禁用"), ex.getMessage());
        } finally {
            testDatabaseSupport.purgeUsers(user.getId());
        }
    }

    @Test
    void changePasswordShouldRequireOldPassword() {
        String username = "pwd_" + System.currentTimeMillis();
        User user = student(username, "123456");

        try {
            ChangePasswordRequest wrongOld = new ChangePasswordRequest();
            wrongOld.setOldPassword("bad");
            wrongOld.setNewPassword("NewPass123");
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> authService.changePassword(user.getId(), wrongOld));
            assertEquals(400, ex.getCode());

            ChangePasswordRequest request = new ChangePasswordRequest();
            request.setOldPassword("123456");
            request.setNewPassword("NewPass123");
            authService.changePassword(user.getId(), request);

            assertThrows(BusinessException.class,
                    () -> authService.login(login(username, "123456")));
            assertNotNull(authService.login(login(username, "NewPass123")).getToken());
        } finally {
            testDatabaseSupport.purgeUsers(user.getId());
        }
    }

    @Test
    void profileUpdateShouldPersistNameAndDepartment() {
        String username = "profile_" + System.currentTimeMillis();
        User user = student(username, "123456");

        try {
            UpdateProfileRequest request = new UpdateProfileRequest();
            request.setName("新名字");
            request.setDepartment("软件学院");
            authService.updateProfile(user.getId(), request);

            ProfileView profile = authService.getProfile(user.getId());
            assertEquals("新名字", profile.getName());
            assertEquals("软件学院", profile.getDepartment());
            assertEquals(username, profile.getUsername(), "账号不允许通过个人中心修改");
        } finally {
            testDatabaseSupport.purgeUsers(user.getId());
        }
    }

    private LoginRequest login(String username, String password) {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(password);
        return request;
    }

    private User student(String username, String rawPassword) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setName("安全测试学生");
        user.setRole("student");
        user.setDepartment("测试院系");
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }
}
