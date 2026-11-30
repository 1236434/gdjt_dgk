package com.example.course.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.course.dto.CoursePrerequisiteRow;
import com.example.course.dto.CourseView;
import com.example.course.dto.PrerequisiteView;
import com.example.course.dto.ScheduleView;
import com.example.course.entity.Course;
import com.example.course.entity.CourseSchedule;
import com.example.course.mapper.CoursePrerequisiteMapper;
import com.example.course.mapper.CourseScheduleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 把课程实体批量装配成对外视图。
 *
 * <p>一次查出这一批课程的全部时间安排与先修关系再按 courseId 分组，
 * 避免「每门课查一次课表 / 一次先修课」的 N+1 查询。
 */
@Component
@RequiredArgsConstructor
public class CourseViewAssembler {

    private final CourseScheduleMapper courseScheduleMapper;
    private final CoursePrerequisiteMapper coursePrerequisiteMapper;

    public List<CourseView> assemble(List<Course> courses) {
        if (courses == null || courses.isEmpty()) {
            return List.of();
        }
        List<Long> courseIds = courses.stream().map(Course::getId).toList();

        Map<Long, List<ScheduleView>> schedulesByCourse = courseScheduleMapper.selectList(
                        new LambdaQueryWrapper<CourseSchedule>().in(CourseSchedule::getCourseId, courseIds))
                .stream()
                .sorted(Comparator.comparing(CourseSchedule::getDayOfWeek)
                        .thenComparing(CourseSchedule::getStartSection))
                .collect(Collectors.groupingBy(CourseSchedule::getCourseId,
                        Collectors.mapping(CourseViewAssembler::toView, Collectors.toList())));

        Map<Long, List<PrerequisiteView>> prerequisitesByCourse = coursePrerequisiteMapper
                .selectRowsByCourseIds(courseIds)
                .stream()
                .collect(Collectors.groupingBy(CoursePrerequisiteRow::getCourseId,
                        Collectors.mapping(CourseViewAssembler::toView, Collectors.toList())));

        return courses.stream()
                .map(course -> CourseView.from(course,
                        schedulesByCourse.get(course.getId()),
                        prerequisitesByCourse.get(course.getId())))
                .toList();
    }

    private static ScheduleView toView(CourseSchedule schedule) {
        return new ScheduleView(schedule.getDayOfWeek(), schedule.getStartSection(),
                schedule.getEndSection(), schedule.getStartWeek(), schedule.getEndWeek(),
                schedule.getLocation());
    }

    private static PrerequisiteView toView(CoursePrerequisiteRow row) {
        return new PrerequisiteView(row.getPrerequisiteId(), row.getCourseCode(), row.getName());
    }
}
