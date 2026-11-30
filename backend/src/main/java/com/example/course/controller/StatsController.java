package com.example.course.controller;

import com.example.course.common.BusinessException;
import com.example.course.common.Result;
import com.example.course.common.ResultCode;
import com.example.course.dto.StatsOverview;
import com.example.course.service.StatsService;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据看板接口：管理员看全局，教师看自己授课课程。
 */
@Tag(name = "数据看板", description = "管理员全局统计与教师授课范围统计")
@RestController
@RequestMapping("/admin/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;

    @GetMapping("/overview")
    public Result<StatsOverview> overview(@RequestAttribute("role") String role,
                                          @RequestAttribute("userId") Long userId,
                                          @RequestParam(required = false) String term) {
        if (!"admin".equals(role) && !"teacher".equals(role)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅管理员或教师可查看看板");
        }
        return Result.ok(statsService.getOverview(role, userId, term));
    }
}
