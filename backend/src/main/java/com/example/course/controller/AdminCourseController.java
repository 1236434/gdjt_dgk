package com.example.course.controller;

import com.example.course.common.BusinessException;
import com.example.course.common.PageResult;
import com.example.course.common.Result;
import com.example.course.common.ResultCode;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.CourseView;
import com.example.course.dto.StudentEnrollmentItem;
import com.example.course.service.AdminCourseService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 教务端课程管理接口。
 *
 * <p>写操作仅管理员可用；列表与选课名单对教师开放，但教师只能看到自己授课的数据。
 */
@Validated
@Tag(name = "教务 · 课程管理", description = "课程增删改、开关选课、查看选课名单")
@RestController
@RequestMapping("/admin/courses")
@RequiredArgsConstructor
public class AdminCourseController {

    private final AdminCourseService adminCourseService;

    @GetMapping
    public Result<PageResult<CourseView>> list(
            @RequestAttribute("userId") Long userId,
            @RequestAttribute("role") String role,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String term,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码不能小于 1") Integer pageNum,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页条数不能小于 1")
            @Max(value = 100, message = "每页条数不能超过 100") Integer pageSize) {
        requireTeacherOrAdmin(role);
        return Result.ok(adminCourseService.list(keyword, department, term, role, userId, pageNum, pageSize));
    }

    @PostMapping
    public Result<Long> create(@RequestAttribute("role") String role,
                               @Valid @RequestBody CourseFormRequest request) {
        requireAdmin(role);
        return Result.ok(adminCourseService.create(request));
    }

    @PutMapping("/{courseId}")
    public Result<Void> update(@RequestAttribute("role") String role,
                               @PathVariable @Positive(message = "课程ID必须为正数") Long courseId,
                               @Valid @RequestBody CourseFormRequest request) {
        requireAdmin(role);
        adminCourseService.update(courseId, request);
        return Result.ok();
    }

    @PatchMapping("/{courseId}/status")
    public Result<Void> updateStatus(@RequestAttribute("role") String role,
                                     @PathVariable @Positive(message = "课程ID必须为正数") Long courseId,
                                     @RequestParam @NotNull(message = "选课状态不能为空")
                                     @Min(value = 0, message = "选课状态只能是 0 或 1")
                                     @Max(value = 1, message = "选课状态只能是 0 或 1") Integer status) {
        requireAdmin(role);
        adminCourseService.updateStatus(courseId, status);
        return Result.ok();
    }

    @DeleteMapping("/{courseId}")
    public Result<Void> delete(@RequestAttribute("role") String role,
                               @PathVariable @Positive(message = "课程ID必须为正数") Long courseId) {
        requireAdmin(role);
        adminCourseService.delete(courseId);
        return Result.ok();
    }

    @GetMapping("/{courseId}/enrollments")
    public Result<List<StudentEnrollmentItem>> enrollments(
            @RequestAttribute("userId") Long userId,
            @RequestAttribute("role") String role,
            @PathVariable @Positive(message = "课程ID必须为正数") Long courseId) {
        requireTeacherOrAdmin(role);
        return Result.ok(adminCourseService.listEnrollments(courseId, role, userId));
    }

    private void requireAdmin(String role) {
        if (!"admin".equals(role)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅管理员可执行课程管理操作");
        }
    }

    private void requireTeacherOrAdmin(String role) {
        if (!"admin".equals(role) && !"teacher".equals(role)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅管理员或教师可访问");
        }
    }
}
