package com.example.course.dto;

import com.example.course.entity.User;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 个人中心展示的用户资料（不含密码）。
 */
@Data
@AllArgsConstructor
public class ProfileView {

    private Long id;

    private String username;

    private String name;

    private String role;

    private String department;

    private Integer status;

    private LocalDateTime createdAt;

    public static ProfileView from(User user) {
        return new ProfileView(user.getId(), user.getUsername(), user.getName(), user.getRole(),
                user.getDepartment(), user.getStatus(), user.getCreatedAt());
    }
}
