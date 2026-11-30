package com.example.course.controller;

import com.example.course.common.Result;
import com.example.course.dto.ChangePasswordRequest;
import com.example.course.dto.LoginRequest;
import com.example.course.dto.LoginResponse;
import com.example.course.dto.ProfileView;
import com.example.course.dto.RegisterRequest;
import com.example.course.dto.RegisterResult;
import com.example.course.dto.UpdateProfileRequest;
import com.example.course.service.AuthService;
import com.example.course.support.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "认证与账号", description = "登录、当前用户、个人资料与密码")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(authService.login(request));
    }

    /**
     * 兼容旧前端的「当前用户」接口，返回内容与登录响应同构（不含 token）。
     */
    /**
     * 学生自助注册。仅开放学生角色，教师 / 管理员账号只能由教务创建。
     */
    @PostMapping("/register")
    public Result<RegisterResult> register(@Valid @RequestBody RegisterRequest request,
                                           HttpServletRequest httpRequest) {
        return Result.ok(authService.register(request, ClientIp.resolve(httpRequest)));
    }

    @GetMapping("/me")
    public Result<LoginResponse> me(@RequestAttribute("userId") Long userId) {
        ProfileView profile = authService.getProfile(userId);
        return Result.ok(new LoginResponse(null, profile.getId(), profile.getUsername(),
                profile.getName(), profile.getRole()));
    }

    @GetMapping("/profile")
    public Result<ProfileView> profile(@RequestAttribute("userId") Long userId) {
        return Result.ok(authService.getProfile(userId));
    }

    @PutMapping("/profile")
    public Result<Void> updateProfile(@RequestAttribute("userId") Long userId,
                                      @Valid @RequestBody UpdateProfileRequest request) {
        authService.updateProfile(userId, request);
        return Result.ok();
    }

    @PutMapping("/password")
    public Result<Void> changePassword(@RequestAttribute("userId") Long userId,
                                       @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(userId, request);
        return Result.ok();
    }
}
