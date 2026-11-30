package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.LoginRequest;
import com.example.course.dto.RegisterRequest;
import com.example.course.dto.RegisterResult;
import com.example.course.entity.User;
import com.example.course.mapper.UserMapper;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 审核模式：注册后账号为禁用状态，必须由管理员启用才能登录。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "security.register.requires-approval=true")
@ActiveProfiles("test")
class RegisterApprovalTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void registeredAccountShouldWaitForApproval() {
        String username = "reg_approve_" + System.currentTimeMillis();
        try {
            RegisterRequest request = new RegisterRequest();
            request.setUsername(username);
            request.setPassword("Passw0rd1");
            request.setName("待审核学生");
            request.setDepartment("计算机学院");

            RegisterResult result = authService.register(request, "198.51.100.7");
            assertTrue(result.isPendingApproval());
            assertTrue(result.getMessage().contains("审核"), result.getMessage());

            User user = userMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                            .eq(User::getUsername, username));
            assertEquals(0, user.getStatus(), "审核模式下新账号应为禁用状态");

            LoginRequest login = new LoginRequest();
            login.setUsername(username);
            login.setPassword("Passw0rd1");
            BusinessException ex = assertThrows(BusinessException.class, () -> authService.login(login));
            assertEquals(403, ex.getCode(), "未审核通过不能登录");
        } finally {
            User user = userMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                            .eq(User::getUsername, username));
            if (user != null) {
                testDatabaseSupport.purgeUsers(user.getId());
            }
        }
    }
}
