package com.example.course.service;

import com.example.course.dto.StatsOverview;

/**
 * 数据看板统计。
 */
public interface StatsService {

    /**
     * 管理员看全局；教师只看自己授课课程的数据。
     */
    /**
     * 看板汇总。
     *
     * @param term 学期，为空表示当前学期
     */
    StatsOverview getOverview(String role, Long userId, String term);
}
