package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.RegisterRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 关闭注册：接口必须直接拒绝，而不是留下半截数据。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "security.register.enabled=false")
@ActiveProfiles("test")
class RegisterDisabledTest {

    @Autowired
    private AuthService authService;

    @Test
    void registerShouldBeForbiddenWhenSwitchedOff() {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("reg_off_" + System.currentTimeMillis());
        request.setPassword("Passw0rd1");
        request.setName("不该被创建");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> authService.register(request, "198.51.100.8"));
        assertEquals(403, ex.getCode());
        assertTrue(ex.getMessage().contains("暂未开放"), ex.getMessage());
    }
}
