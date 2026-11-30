package com.example.course.service;

import com.example.course.dto.TimetableItem;

import java.math.BigDecimal;
import java.util.List;

/**
 * 课表与学分查询接口。
 */
public interface TimetableService {

    /** 课表，term 为空表示当前学期 */
    List<TimetableItem> getMyTimetable(Long studentId, String term);

    /** 该学期已选学分，term 为空表示当前学期 */
    BigDecimal getMyCredits(Long studentId, String term);

    /**
     * 导出学生课表为 iCalendar（.ics），可直接导入系统日历。
     *
     * <p>系统没有「学期开学日期」，这里以导出当天所在周作为起点，
     * 按 startWeek 起的连续周数生成重复日程；节课时间按教务常规作息映射。
     */
    String exportIcs(Long studentId, String term);
}
