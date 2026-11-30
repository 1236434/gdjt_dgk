package com.example.course.service.impl;

import com.example.course.common.BusinessException;
import com.example.course.common.ResultCode;
import com.example.course.config.CourseSelectionProperties;
import com.example.course.dto.CourseStat;
import com.example.course.dto.DepartmentStat;
import com.example.course.dto.StatsOverview;
import com.example.course.dto.StatsSummaryRow;
import com.example.course.mapper.StatsMapper;
import com.example.course.service.StatsService;
import com.example.course.support.TermSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StatsServiceImpl implements StatsService {

    private static final int TOP_COURSE_LIMIT = 8;

    private final StatsMapper statsMapper;
    private final CourseSelectionProperties selectionProperties;
    private final TermSupport termSupport;

    @Override
    @Transactional(readOnly = true)
    public StatsOverview getOverview(String role, Long userId, String term) {
        Long teacherId = resolveTeacherScope(role, userId);
        // 看板默认看当前学期：跨学期混在一起算「选课率」没有意义
        java.util.List<String> terms = termSupport.scopeTerms(
                org.springframework.util.StringUtils.hasText(term) ? term : termSupport.current());
        StatsSummaryRow summary = statsMapper.selectSummary(teacherId, terms,
                selectionProperties.getPassingScore());

        StatsOverview overview = new StatsOverview();
        overview.setCourseCount(summary.getCourseCount());
        overview.setOpenCourseCount(summary.getOpenCourseCount());
        overview.setStudentCount(summary.getStudentCount());
        overview.setTeacherCount(summary.getTeacherCount());
        overview.setEnrollmentCount(summary.getEnrollmentCount());
        overview.setEnrolledStudentCount(summary.getEnrolledStudentCount());
        overview.setTotalCapacity(summary.getTotalCapacity());
        overview.setUsedCapacity(summary.getUsedCapacity());
        overview.setGradeCount(summary.getGradeCount());
        overview.setPassedGradeCount(summary.getPassedGradeCount());
        overview.setCapacityUtilization(percent(summary.getUsedCapacity(), summary.getTotalCapacity()));
        overview.setGradePassRate(percent(summary.getPassedGradeCount(), summary.getGradeCount()));

        List<DepartmentStat> departments = new ArrayList<>();
        for (DepartmentStat stat : statsMapper.selectDepartmentStats(teacherId, terms)) {
            departments.add(new DepartmentStat(stat.getDepartment(), stat.getCourseCount(),
                    stat.getEnrollmentCount(), stat.getCapacity(),
                    percent(stat.getEnrollmentCount(), stat.getCapacity())));
        }
        overview.setDepartments(departments);

        List<CourseStat> topCourses = new ArrayList<>();
        for (CourseStat stat : statsMapper.selectTopCourses(teacherId, terms, TOP_COURSE_LIMIT)) {
            topCourses.add(new CourseStat(stat.getCourseId(), stat.getCourseCode(), stat.getName(),
                    stat.getTeacher(), stat.getCredit(), stat.getCapacity(), stat.getSelectedCount(),
                    percent(stat.getSelectedCount(), stat.getCapacity())));
        }
        overview.setTopCourses(topCourses);
        overview.setTerm(termSupport.current());
        return overview;
    }

    private Long resolveTeacherScope(String role, Long userId) {
        if ("admin".equals(role)) {
            return null;
        }
        if ("teacher".equals(role)) {
            return userId;
        }
        throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅管理员或教师可查看看板");
    }

    /**
     * 百分比，保留一位小数；分母为 0 时返回 0，避免除零和 NaN。
     */
    private double percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0.0;
        }
        return Math.round(numerator * 1000.0 / denominator) / 10.0;
    }
}
