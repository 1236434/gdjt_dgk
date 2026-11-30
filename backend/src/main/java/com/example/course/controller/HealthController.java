package com.example.course.controller;

import com.example.course.common.Result;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 健康检查：不鉴权，供容器编排 / 反向代理探活。
 *
 * <p>只做一次 SELECT 1，不查业务表：数据库通就好，业务数据缺失不该让实例被判定为不健康。
 */
@Tag(name = "运维", description = "健康检查（含数据库连通性）")
@RestController
@RequestMapping("/health")
@RequiredArgsConstructor
public class HealthController {

    private final JdbcTemplate jdbcTemplate;

    @GetMapping
    public ResponseEntity<Result<Map<String, Object>>> health() {
        boolean databaseUp;
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            databaseUp = true;
        } catch (Exception e) {
            databaseUp = false;
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", databaseUp ? "UP" : "DOWN");
        data.put("database", databaseUp ? "UP" : "DOWN");
        data.put("time", LocalDateTime.now());

        if (!databaseUp) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Result.fail(503, "数据库连接异常"));
        }
        return ResponseEntity.ok(Result.ok(data));
    }
}
