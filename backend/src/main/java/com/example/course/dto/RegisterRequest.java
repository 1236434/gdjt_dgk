package com.example.course.dto;

import com.example.course.common.PasswordPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 学生自助注册请求。
 *
 * <p>只开放学生角色：教师与管理员账号必须由教务创建，
 * 否则任何人都能给自己开一个能改成绩的账号。
 */
@Data
public class RegisterRequest {

    @NotBlank(message = "学号不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_]{3,64}$", message = "学号只能包含字母、数字、下划线，长度 3~64 位")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.MESSAGE)
    private String password;

    @NotBlank(message = "姓名不能为空")
    @Size(max = 64, message = "姓名不能超过 64 个字符")
    private String name;

    @Size(max = 100, message = "院系不能超过 100 个字符")
    private String department;
}
