package com.example.course.controller;

import com.example.course.common.BusinessException;
import com.example.course.common.Result;
import com.example.course.common.ResultCode;
import com.example.course.dto.SemesterFormRequest;
import com.example.course.dto.SemesterUpdateRequest;
import com.example.course.dto.SemesterView;
import com.example.course.service.SemesterService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学期字典接口。
 *
 * <p>读接口对所有登录用户开放（每个页面的学期下拉都要用），写接口仅管理员。
 */
@Validated
@Tag(name = "学期", description = "学期字典与当前学期切换")
@RestController
@RequiredArgsConstructor
public class SemesterController {

    private final SemesterService semesterService;

    @GetMapping("/semesters")
    public Result<List<SemesterView>> list() {
        return Result.ok(semesterService.list());
    }

    @PostMapping("/admin/semesters")
    public Result<SemesterView> create(@RequestAttribute("role") String role,
                                       @Valid @RequestBody SemesterFormRequest request) {
        requireAdmin(role);
        return Result.ok(semesterService.create(request));
    }

    @PutMapping("/admin/semesters/{term}")
    public Result<SemesterView> update(@RequestAttribute("role") String role,
                                       @PathVariable String term,
                                       @Valid @RequestBody SemesterUpdateRequest request) {
        requireAdmin(role);
        return Result.ok(semesterService.update(term, request));
    }

    /**
     * 切换当前学期。用 PATCH 而不是 PUT：只改「当前」这一个状态，不动学期本身。
     */
    @PatchMapping("/admin/semesters/{term}/current")
    public Result<SemesterView> setCurrent(@RequestAttribute("role") String role,
                                           @PathVariable String term) {
        requireAdmin(role);
        return Result.ok(semesterService.setCurrent(term));
    }

    @DeleteMapping("/admin/semesters/{term}")
    public Result<Void> delete(@RequestAttribute("role") String role,
                               @PathVariable String term) {
        requireAdmin(role);
        semesterService.delete(term);
        return Result.ok(null);
    }

    private void requireAdmin(String role) {
        if (!"admin".equals(role)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "只有管理员可以维护学期");
        }
    }
}
