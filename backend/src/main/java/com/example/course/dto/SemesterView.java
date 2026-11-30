package com.example.course.dto;

import com.example.course.entity.Semester;
import com.example.course.support.TermFormat;
import lombok.Data;

import java.time.LocalDate;

/**
 * 学期视图：给前端下拉与学期管理页共用。
 */
@Data
public class SemesterView {

    /** 学期编码，如 2025-2026-1，同时是课程 / 成绩里存的取值 */
    private String term;

    /** 展示名称；教务没自定义时按编码生成「2025-2026 学年第 1 学期」 */
    private String label;

    private LocalDate startDate;

    private LocalDate endDate;

    /** 是否当前学期；页面用它高亮，选课 / 课表 / 看板默认按它过滤 */
    private boolean current;

    /**
     * @param semester   学期字典行；为 null 表示这是一条「只在课程表里出现、字典里还没登记」的学期
     * @param term       学期编码
     * @param currentTerm 当前学期编码
     */
    public static SemesterView from(Semester semester, String term, String currentTerm) {
        SemesterView view = new SemesterView();
        view.setTerm(term);
        String name = semester == null ? null : semester.getName();
        view.setLabel(name == null || name.isBlank() ? TermFormat.display(term) : name);
        view.setStartDate(semester == null ? null : semester.getStartDate());
        view.setEndDate(semester == null ? null : semester.getEndDate());
        view.setCurrent(term != null && term.equals(currentTerm));
        return view;
    }
}
