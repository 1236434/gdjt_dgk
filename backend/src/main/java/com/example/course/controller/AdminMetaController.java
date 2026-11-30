package com.example.course.controller;

import com.example.course.common.BusinessException;
import com.example.course.common.Result;
import com.example.course.common.ResultCode;
import com.example.course.dto.TeacherOption;
import com.example.course.service.AdminCourseService;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 教务端基础数据接口（当前只有授课教师下拉）。
 */
@Tag(name = "教务 · 基础数据", description = "授课教师等下拉选项数据")
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminMetaController {

    private final AdminCourseService adminCourseService;

    @GetMapping("/teachers")
    public Result<List<TeacherOption>> teachers(@RequestAttribute("role") String role) {
        if (!"admin".equals(role)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅管理员可访问");
        }
        return Result.ok(adminCourseService.listTeachers());
    }
}
