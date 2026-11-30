package com.example.course.service;

import com.example.course.dto.ChangePasswordRequest;
import com.example.course.dto.LoginRequest;
import com.example.course.dto.LoginResponse;
import com.example.course.dto.ProfileView;
import com.example.course.dto.RegisterRequest;
import com.example.course.dto.RegisterResult;
import com.example.course.dto.UpdateProfileRequest;

/**
 * 认证与个人资料业务。
 */
public interface AuthService {

    /**
     * 登录：校验账号状态、失败锁定与密码，成功后签发 JWT。
     */
    LoginResponse login(LoginRequest request);

    /**
     * 学生自助注册。教师 / 管理员不能自助注册，只能由教务创建。
     *
     * @param request      注册信息
     * @param clientIp     来源 IP，用于限流
     */
    RegisterResult register(RegisterRequest request, String clientIp);

    /**
     * 当前用户资料。
     */
    ProfileView getProfile(Long userId);

    /**
     * 修改自己的姓名 / 院系。
     */
    void updateProfile(Long userId, UpdateProfileRequest request);

    /**
     * 修改自己的密码，需要提供原密码。
     */
    void changePassword(Long userId, ChangePasswordRequest request);
}
