package com.example.course.dto;

import com.example.course.entity.User;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户管理列表项，绝不包含密码字段。
 */
@Data
@AllArgsConstructor
public class UserView {

    private Long id;

    private String username;

    private String name;

    private String role;

    private String department;

    /** 1-启用 / 0-禁用 */
    private Integer status;

    private LocalDateTime createdAt;

    public static UserView from(User user) {
        return new UserView(user.getId(), user.getUsername(), user.getName(), user.getRole(),
                user.getDepartment(), user.getStatus(), user.getCreatedAt());
    }
}
