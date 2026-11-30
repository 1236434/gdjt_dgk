package com.example.course.service;

import com.example.course.dto.SemesterFormRequest;
import com.example.course.dto.SemesterUpdateRequest;
import com.example.course.dto.SemesterView;

import java.util.List;

/**
 * 学期字典。
 *
 * <p>学期编码（{@code 2025-2026-1}）是课程与成绩上的取值，所以这里只管「学期清单 + 当前学期」，
 * 不改动任何课程 / 成绩数据。
 */
public interface SemesterService {

    /**
     * 学期清单，当前学期固定排第一。
     *
     * <p>除了字典里登记的学期，还会带上课程表里出现过但未登记的学期（标记为可补登记），
     * 否则老库升级后管理员在学期管理页看不到自己已有的学期，会以为数据丢了。
     */
    List<SemesterView> list();

    SemesterView create(SemesterFormRequest request);

    /**
     * 修改学期的名称与起止日期。
     *
     * <p>学期编码不可改（课程和成绩里存的就是它）。如果这个学期是「课程里出现过、字典里还没登记」的，
     * 这里会顺手把它登记下来 —— 教务在列表里点到「编辑」却报「学期不存在」是很费解的体验。
     */
    SemesterView update(String term, SemesterUpdateRequest request);

    /**
     * 切换当前学期：选课范围、课表、学分统计、看板默认口径立刻跟着变。
     */
    SemesterView setCurrent(String term);

    /**
     * 删除学期。当前学期、以及仍被课程 / 成绩引用的学期不允许删除。
     */
    void delete(String term);

    /** 当前学期编码（与 {@code TermSupport.current()} 同源） */
    String currentTerm();
}
