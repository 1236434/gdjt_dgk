package com.example.course.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.course.common.PageResult;
import com.example.course.dto.CourseView;
import com.example.course.dto.SemesterView;
import com.example.course.entity.Course;
import com.example.course.mapper.CourseMapper;
import com.example.course.service.CourseService;
import com.example.course.service.SemesterService;
import com.example.course.support.CourseViewAssembler;
import com.example.course.support.TermSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CourseServiceImpl implements CourseService {

    /** 单页上限，防止前端传入超大 pageSize 把整张表拉出来 */
    private static final int MAX_PAGE_SIZE = 100;

    private final CourseMapper courseMapper;
    private final CourseViewAssembler courseViewAssembler;
    private final TermSupport termSupport;
    private final SemesterService semesterService;

    @Override
    public PageResult<CourseView> list(String keyword, String department, String term, int pageNum, int pageSize) {
        // 参数兜底：Controller 已校验，这里再夹一次，保证任何调用方都拿不到非法分页值
        int safePageNum = Math.max(pageNum, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);

        LambdaQueryWrapper<Course> query = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            query.and(wrapper -> wrapper.like(Course::getName, trimmed)
                    .or().like(Course::getCourseCode, trimmed)
                    .or().like(Course::getTeacher, trimmed));
        }
        if (StringUtils.hasText(department)) {
            query.eq(Course::getDepartment, department.trim());
        }
        // 学生端课程列表始终落在某一个学期上：不传就按当前学期，避免把往届课程混进来
        termSupport.applyScope(query, StringUtils.hasText(term) ? term : termSupport.current());
        // 排序固定为主键，保证翻页顺序稳定（不排序时 MySQL 分页返回顺序不确定，会出现跨页重复/遗漏）
        query.orderByAsc(Course::getId);

        Page<Course> page = new Page<>(safePageNum, safePageSize);
        Page<Course> result = courseMapper.selectPage(page, query);
        List<CourseView> records = courseViewAssembler.assemble(result.getRecords());
        return PageResult.of(result, records);
    }

    @Override
    public List<String> listTerms() {
        // 学期清单以学期字典为准（当前学期排第一，字典里没登记但课程里存在的学期也会带上）。
        // 这里只返回编码，前端展示名走 SemesterView.label，避免同一个学期在两处的写法不一致。
        return semesterService.list().stream()
                .map(SemesterView::getTerm)
                .collect(Collectors.toList());
    }
}
