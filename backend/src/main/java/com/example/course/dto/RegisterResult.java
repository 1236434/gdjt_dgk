package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 注册结果。前端据此决定提示「直接登录」还是「等待审核」。
 */
@Data
@AllArgsConstructor
public class RegisterResult {

    private String username;

    /** 是否需要管理员审核通过后才能登录 */
    private boolean pendingApproval;

    /** 给用户看的提示文案 */
    private String message;
}
