package com.example.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.course.common.AuditAction;
import com.example.course.common.PageResult;
import com.example.course.dto.AuditLogView;
import com.example.course.dto.UserFormRequest;
import com.example.course.entity.AuditLog;
import com.example.course.mapper.AuditLogMapper;
import com.example.course.security.AuditContext;
import com.example.course.support.TestDatabaseSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 操作审计：写入内容、操作人快照、分页筛选。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "audit.enabled=true")
@ActiveProfiles("test")
class AuditLogTest {

    private static final Long ADMIN_ID = 1L;

    @Autowired
    private UserAdminService userAdminService;

    @Autowired
    private AuditService auditService;

    @Autowired
    private AuditLogMapper auditLogMapper;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    /**
     * ThreadLocal 是线程绑定的，测试线程在用例之间复用，必须自己清掉。
     * 这也顺带说明拦截器里 {@code afterCompletion} 的清理为什么不能省。
     */
    @AfterEach
    void clearContext() {
        AuditContext.clear();
    }

    @Test
    void createUserShouldWriteAuditWithOperatorSnapshot() {
        AuditContext.set(new AuditContext.Operator(ADMIN_ID, "admin", "admin", "127.0.0.1"));
        String username = "audit_" + System.currentTimeMillis();

        Long userId = userAdminService.create(form(username));
        try {
            List<AuditLog> logs = logsOf(username);
            assertEquals(1, logs.size(), "新增账号应产生一条审计");

            AuditLog log = logs.get(0);
            assertEquals(AuditAction.USER_CREATE, log.getAction());
            assertEquals("USER", log.getTargetType());
            assertEquals(userId, log.getTargetId());
            assertEquals(ADMIN_ID, log.getOperatorId());
            assertEquals("admin", log.getOperatorName());
            assertEquals("admin", log.getOperatorRole());
            assertEquals("127.0.0.1", log.getIp());
            assertTrue(log.getDetail().contains(username), log.getDetail());
        } finally {
            testDatabaseSupport.purgeUsers(userId);
            purgeAudit(username);
        }
    }

    @Test
    void withoutContextAuditShouldFallBackToSystem() {
        // 没有拦截器上下文（定时任务、内部调用）时不能因为取不到操作人就把记录丢掉
        String username = "sys_" + System.currentTimeMillis();
        Long userId = userAdminService.create(form(username));
        try {
            List<AuditLog> logs = logsOf(username);
            assertEquals(1, logs.size());
            assertEquals("system", logs.get(0).getOperatorName());
            assertNull(logs.get(0).getOperatorId());
        } finally {
            testDatabaseSupport.purgeUsers(userId);
            purgeAudit(username);
        }
    }

    @Test
    void listShouldFilterByActionKeywordAndDate() {
        AuditContext.set(new AuditContext.Operator(ADMIN_ID, "admin", "admin", "127.0.0.1"));
        String username = "list_" + System.currentTimeMillis();
        Long userId = userAdminService.create(form(username));
        try {
            PageResult<AuditLogView> byAction = auditService.list(null, AuditAction.USER_CREATE, null, null, 1, 10);
            assertTrue(byAction.getTotal() >= 1);
            assertTrue(byAction.getRecords().stream()
                    .allMatch(r -> AuditAction.USER_CREATE.equals(r.getAction())));
            assertEquals("新增账号", byAction.getRecords().get(0).getActionLabel());

            PageResult<AuditLogView> byKeyword = auditService.list(username, null, null, null, 1, 10);
            assertEquals(1, byKeyword.getTotal());
            assertTrue(byKeyword.getRecords().get(0).getDetail().contains(username));

            // 未来日期区间应该查不到任何记录
            PageResult<AuditLogView> future = auditService.list(null, null,
                    LocalDate.now().plusDays(1), null, 1, 10);
            assertEquals(0, future.getTotal());
        } finally {
            testDatabaseSupport.purgeUsers(userId);
            purgeAudit(username);
        }
    }

    /** 审计是 append-only 的独立事务，测试自己产生的记录要自己收掉 */
    private void purgeAudit(String username) {
        auditLogMapper.delete(new LambdaQueryWrapper<AuditLog>()
                .like(AuditLog::getDetail, username));
    }

    private List<AuditLog> logsOf(String username) {
        // detail 里带账号，借此挑出本用例产生的记录（时间戳保证与其他用例不重叠）
        return auditLogMapper.selectList(new LambdaQueryWrapper<AuditLog>()
                .eq(AuditLog::getAction, AuditAction.USER_CREATE)
                .like(AuditLog::getDetail, username)
                .orderByAsc(AuditLog::getId));
    }

    private UserFormRequest form(String username) {
        UserFormRequest request = new UserFormRequest();
        request.setUsername(username);
        request.setName("审计测试用户");
        request.setRole("student");
        request.setDepartment("测试院系");
        request.setPassword("Test1234");
        return request;
    }
}
