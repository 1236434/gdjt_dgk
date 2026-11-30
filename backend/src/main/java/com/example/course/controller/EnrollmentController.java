package com.example.course.controller;

import com.example.course.common.BusinessException;
import com.example.course.common.Result;
import com.example.course.common.ResultCode;
import com.example.course.dto.EnrollmentRequest;
import com.example.course.dto.CourseView;
import com.example.course.dto.EnrollmentPolicy;
import com.example.course.service.EnrollmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@Tag(name = "选课与退课", description = "选课窗口、学分与先修校验、退课")
@RestController
@RequestMapping("/enrollments")
@RequiredArgsConstructor
public class EnrollmentController {

    private final EnrollmentService enrollmentService;

    @PostMapping
    public Result<Void> enroll(@RequestAttribute("userId") Long userId,
                               @RequestAttribute("role") String role,
                               @Valid @RequestBody EnrollmentRequest request) {
        requireStudent(role);
        enrollmentService.enroll(userId, request.getCourseId());
        return Result.ok();
    }

    @DeleteMapping
    public Result<Void> cancel(@RequestAttribute("userId") Long userId,
                               @RequestAttribute("role") String role,
                               @RequestParam @Positive Long courseId) {
        requireStudent(role);
        enrollmentService.cancel(userId, courseId);
        return Result.ok();
    }

    @GetMapping("/my")
    public Result<List<CourseView>> myCourses(@RequestAttribute("userId") Long userId,
                                             @RequestParam(required = false) String term) {
        return Result.ok(enrollmentService.getMyCourses(userId, term));
    }

    /**
     * 选课 / 退课规则（学分上限、退课截止时间），前端据此提前提示并禁用按钮。
     */
    @GetMapping("/policy")
    public Result<EnrollmentPolicy> policy() {
        return Result.ok(enrollmentService.getPolicy());
    }

    private void requireStudent(String role) {
        if (!"student".equals(role)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅学生可执行选课操作");
        }
    }
}
