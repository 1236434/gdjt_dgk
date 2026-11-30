package com.example.course.controller;

import com.example.course.common.PageResult;
import com.example.course.common.Result;
import com.example.course.dto.CourseView;
import com.example.course.service.CourseService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@Tag(name = "课程查询", description = "学生端课程检索与分页")
@RestController
@RequestMapping("/courses")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;

    @GetMapping
    public Result<PageResult<CourseView>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String term,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码不能小于 1") Integer pageNum,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页条数不能小于 1")
            @Max(value = 100, message = "每页条数不能超过 100") Integer pageSize) {
        return Result.ok(courseService.list(keyword, department, term, pageNum, pageSize));
    }

    /**
     * 学期下拉选项，当前学期固定在最前面。
     */
    @GetMapping("/terms")
    public Result<List<String>> terms() {
        return Result.ok(courseService.listTerms());
    }
}
