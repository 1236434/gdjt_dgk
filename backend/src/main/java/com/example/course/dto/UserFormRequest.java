package com.example.course.dto;

import com.example.course.common.PasswordPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 管理员新增 / 编辑用户。
 *
 * <p>账号（username）只在新增时生效，编辑时不可修改：它是登录凭据，
 * 改掉会让用户以为账号丢了，也会让已签发的 token 与库里对不上。
 * 密码不在这里改，统一走「重置密码」接口，避免编辑资料时误改密码。
 */
@Data
public class UserFormRequest {

    @NotBlank(message = "账号不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_]{3,64}$", message = "账号只能包含字母、数字、下划线，长度 3~64")
    private String username;

    @NotBlank(message = "姓名不能为空")
    @Size(max = 64, message = "姓名不能超过 64 个字符")
    private String name;

    @NotBlank(message = "角色不能为空")
    @Pattern(regexp = "student|teacher|admin", message = "角色只能是 student / teacher / admin")
    private String role;

    @Size(max = 100, message = "院系不能超过 100 个字符")
    private String department;

    /** 仅新增时必填；密码复杂度见 {@link com.example.course.common.PasswordPolicy} */
    @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.MESSAGE)
    private String password;
}
