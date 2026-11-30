package com.example.course.controller;

import com.example.course.common.BusinessException;
import com.example.course.common.PageResult;
import com.example.course.common.Result;
import com.example.course.common.ResultCode;
import com.example.course.dto.PasswordResetRequest;
import com.example.course.dto.UserFormRequest;
import com.example.course.dto.UserView;
import com.example.course.service.UserAdminService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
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

/**
 * 管理员用户管理接口（学生 / 教师 / 管理员账号）。
 */
@Validated
@Tag(name = "教务 · 用户管理", description = "账号新增修改、重置密码、启用禁用")
@RestController
@RequestMapping("/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserAdminService userAdminService;

    @GetMapping
    public Result<PageResult<UserView>> list(
            @RequestAttribute("role") String operatorRole,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @Pattern(regexp = "student|teacher|admin",
                    message = "角色只能是 student / teacher / admin") String role,
            @RequestParam(required = false) @Min(value = 0, message = "状态只能是 0 或 1")
            @Max(value = 1, message = "状态只能是 0 或 1") Integer status,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码不能小于 1") Integer pageNum,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页条数不能小于 1")
            @Max(value = 100, message = "每页条数不能超过 100") Integer pageSize) {
        requireAdmin(operatorRole);
        return Result.ok(userAdminService.list(keyword, role, status, pageNum, pageSize));
    }

    @PostMapping
    public Result<Long> create(@RequestAttribute("role") String operatorRole,
                               @Valid @RequestBody UserFormRequest request) {
        requireAdmin(operatorRole);
        return Result.ok(userAdminService.create(request));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@RequestAttribute("role") String operatorRole,
                               @PathVariable @Positive(message = "用户ID必须为正数") Long id,
                               @Valid @RequestBody UserFormRequest request) {
        requireAdmin(operatorRole);
        userAdminService.update(id, request);
        return Result.ok();
    }

    @PatchMapping("/{id}/status")
    public Result<Void> updateStatus(@RequestAttribute("role") String operatorRole,
                                     @RequestAttribute("userId") Long operatorId,
                                     @PathVariable @Positive(message = "用户ID必须为正数") Long id,
                                     @RequestParam @NotNull(message = "状态不能为空")
                                     @Min(value = 0, message = "状态只能是 0 或 1")
                                     @Max(value = 1, message = "状态只能是 0 或 1") Integer status) {
        requireAdmin(operatorRole);
        userAdminService.updateStatus(id, status, operatorId);
        return Result.ok();
    }

    @PatchMapping("/{id}/password")
    public Result<Void> resetPassword(@RequestAttribute("role") String operatorRole,
                                      @PathVariable @Positive(message = "用户ID必须为正数") Long id,
                                      @Valid @RequestBody PasswordResetRequest request) {
        requireAdmin(operatorRole);
        userAdminService.resetPassword(id, request);
        return Result.ok();
    }

    private void requireAdmin(String role) {
        if (!"admin".equals(role)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅管理员可管理用户");
        }
    }
}
