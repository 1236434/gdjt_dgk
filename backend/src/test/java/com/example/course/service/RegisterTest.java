package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.LoginRequest;
import com.example.course.dto.LoginResponse;
import com.example.course.dto.ProfileView;
import com.example.course.dto.RegisterRequest;
import com.example.course.dto.RegisterResult;
import com.example.course.entity.User;
import com.example.course.mapper.UserMapper;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学生自助注册：注册即可登录、角色被锁定为学生、弱口令与重复学号被拒、来源限流。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class RegisterTest {

    /** 每个用例用独立 IP，避免限流计数互相干扰 */
    private static final AtomicInteger IP_SEQ = new AtomicInteger();

    @Autowired
    private AuthService authService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void registerShouldCreateUsableStudentAccount() {
        String username = "reg_" + System.currentTimeMillis();
        try {
            RegisterResult result = authService.register(register(username, "Passw0rd1"), nextIp());
            assertEquals(username, result.getUsername());
            assertFalse(result.isPendingApproval(), "默认配置下注册后可直接登录");

            LoginResponse login = authService.login(login(username, "Passw0rd1"));
            assertEquals("student", login.getRole(), "自助注册只能是学生");
            assertTrue(login.getToken() != null && !login.getToken().isBlank());

            ProfileView profile = authService.getProfile(login.getUserId());
            assertEquals("注册测试学生", profile.getName());
            assertEquals("未分配", profile.getDepartment(), "没填院系时落到默认院系");
        } finally {
            purge(username);
        }
    }

    @Test
    void registerShouldRejectDuplicateUsername() {
        String username = "reg_dup_" + System.currentTimeMillis();
        try {
            authService.register(register(username, "Passw0rd1"), nextIp());
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> authService.register(register(username, "Passw0rd2"), nextIp()));
            assertEquals(409, ex.getCode());
            assertTrue(ex.getMessage().contains("已被注册"), ex.getMessage());
        } finally {
            purge(username);
        }
    }

    @Test
    void registerShouldRejectWeakPassword() {
        String username = "reg_weak_" + System.currentTimeMillis();
        try {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> authService.register(register(username, "12345678"), nextIp()));
            assertEquals(400, ex.getCode());
            assertTrue(ex.getMessage().contains("字母和数字"), ex.getMessage());
            // 被拒的注册不应留下账号
            assertEquals(0, countUser(username));
        } finally {
            purge(username);
        }
    }

    @Test
    void registerShouldBeRateLimitedPerIp() {
        String ip = "10.9.9." + (System.nanoTime() % 200);
        String prefix = "reg_limit_" + System.currentTimeMillis();
        int created = 0;
        try {
            for (int i = 0; i < 5; i++) {
                authService.register(register(prefix + "_" + i, "Passw0rd1"), ip);
                created++;
            }
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> authService.register(register(prefix + "_x", "Passw0rd1"), ip));
            assertEquals(429, ex.getCode());
            assertTrue(ex.getMessage().contains("频繁"), ex.getMessage());
        } finally {
            for (int i = 0; i < created; i++) {
                purge(prefix + "_" + i);
            }
        }
    }

    private String nextIp() {
        return "192.0.2." + IP_SEQ.incrementAndGet();
    }

    private RegisterRequest register(String username, String password) {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(username);
        request.setPassword(password);
        request.setName("注册测试学生");
        return request;
    }

    private LoginRequest login(String username, String password) {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(password);
        return request;
    }

    private long countUser(String username) {
        Long count = userMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                        .eq(User::getUsername, username));
        return count == null ? 0 : count;
    }

    private void purge(String username) {
        User user = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                        .eq(User::getUsername, username));
        if (user != null) {
            testDatabaseSupport.purgeUsers(user.getId());
        }
    }
}
