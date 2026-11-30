package com.example.course.service;

import com.example.course.dto.AuditCleanupResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 审计日志按保留期清理。
 *
 * <p>测试用例插入的是一条 20 年前的记录，而清理阈值取 10 年（{@code cleanup(3650)}），
 * 这样只会命中测试自己造的数据，不会把开发库里的真实审计记录删掉。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class AuditCleanupTest {

    private static final String OLD_DETAIL = "cleanup-test-old";

    private static final String NEW_DETAIL = "cleanup-test-new";

    @Autowired
    private AuditCleanupService auditCleanupService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void cleanupShouldDeleteOnlyRecordsOlderThanRetention() {
        long oldId = insertLog(OLD_DETAIL, LocalDate.now().minusYears(20).atStartOfDay());
        long newId = insertLog(NEW_DETAIL, LocalDateTime.now());
        try {
            // 保留 10 年：20 年前的记录该被删，刚写入的不该被删
            AuditCleanupResult result = auditCleanupService.cleanup(3650);

            assertNotNull(result.getThreshold());
            assertEquals(3650, result.getRetentionDays());
            assertTrue(result.getDeleted() >= 1, "至少应删掉测试插入的那条老记录");
            assertNull(findDetailById(oldId), "超出保留期的记录应被删除");
            assertEquals(NEW_DETAIL, findDetailById(newId), "保留期内的记录不能被删");
        } finally {
            jdbcTemplate.update("DELETE FROM audit_log WHERE id IN (?, ?)", oldId, newId);
        }
    }

    @Test
    void cleanupShouldDoNothingWhenRetentionIsZero() {
        long oldId = insertLog(OLD_DETAIL + "-zero", LocalDate.now().minusYears(20).atStartOfDay());
        try {
            AuditCleanupResult result = auditCleanupService.cleanup(0);

            assertEquals(0, result.getDeleted(), "保留期为 0 表示永久保留，不应删除任何数据");
            assertNull(result.getThreshold());
            assertEquals(OLD_DETAIL + "-zero", findDetailById(oldId), "记录应原样保留");
        } finally {
            jdbcTemplate.update("DELETE FROM audit_log WHERE id = ?", oldId);
        }
    }

    private long insertLog(String detail, LocalDateTime createdAt) {
        jdbcTemplate.update("INSERT INTO audit_log (operator_id, operator_name, operator_role, action,"
                        + " target_type, target_id, detail, ip, created_at)"
                        + " VALUES (NULL, 'cleanup-test', 'admin', 'GRADE_UPDATE', 'GRADE', NULL, ?, '', ?)",
                detail, Timestamp.valueOf(createdAt));
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM audit_log WHERE detail = ? ORDER BY id DESC LIMIT 1", Long.class, detail);
        assertNotNull(id);
        return id;
    }

    private String findDetailById(long id) {
        return jdbcTemplate.query("SELECT detail FROM audit_log WHERE id = ?",
                rs -> rs.next() ? rs.getString(1) : null, id);
    }
}
