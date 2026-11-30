package com.example.course.dto;

import com.example.course.common.PasswordPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 管理员为用户重置密码。
 */
@Data
public class PasswordResetRequest {

    @NotBlank(message = "新密码不能为空")
    @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.MESSAGE)
    private String newPassword;
}
