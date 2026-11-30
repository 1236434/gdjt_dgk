package com.example.course.service;

import com.example.course.common.PageResult;
import com.example.course.dto.PasswordResetRequest;
import com.example.course.dto.UserFormRequest;
import com.example.course.dto.UserView;

/**
 * 管理员维护学生 / 教师 / 管理员账号。
 *
 * <p>刻意不提供物理删除：用户身上挂着选课与成绩，删掉会让历史数据失去主体。
 * 离校 / 离职场景用「禁用」表达，禁用后无法登录且已登录 token 立即失效。
 */
public interface UserAdminService {

    PageResult<UserView> list(String keyword, String role, Integer status, int pageNum, int pageSize);

    Long create(UserFormRequest request);

    void update(Long id, UserFormRequest request);

    void resetPassword(Long id, PasswordResetRequest request);

    /**
     * 启用 / 禁用账号。操作人不能禁用自己，也不能禁用最后一个可用管理员。
     */
    void updateStatus(Long id, Integer status, Long operatorId);
}
