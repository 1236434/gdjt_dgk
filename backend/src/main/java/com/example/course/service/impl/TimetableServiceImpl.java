package com.example.course.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.course.dto.TimetableItem;
import com.example.course.entity.Course;
import com.example.course.entity.CourseSchedule;
import com.example.course.entity.Enrollment;
import com.example.course.enums.EnrollmentStatus;
import com.example.course.mapper.CourseMapper;
import com.example.course.mapper.CourseScheduleMapper;
import com.example.course.mapper.EnrollmentMapper;
import com.example.course.service.TimetableService;
import com.example.course.support.TermSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TimetableServiceImpl implements TimetableService {

    private final EnrollmentMapper enrollmentMapper;
    private final CourseMapper courseMapper;
    private final CourseScheduleMapper courseScheduleMapper;
    private final TermSupport termSupport;

    private static final DateTimeFormatter ICS_TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");

    private static final DateTimeFormatter ICS_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");

    /** 第 1~12 节的开始时间（分钟），按常见高校作息；超出范围按每节 45 分钟顺延 */
    private static final int[] SECTION_START_MINUTES = {
            0, 8 * 60, 8 * 60 + 55, 10 * 60, 10 * 60 + 55, 14 * 60,
            14 * 60 + 55, 16 * 60, 16 * 60 + 55, 19 * 60, 19 * 60 + 55,
            20 * 60 + 50, 21 * 60 + 45
    };

    @Override
    @Transactional(readOnly = true)
    public List<TimetableItem> getMyTimetable(Long studentId, String term) {
        List<Long> courseIds = getActiveCourseIds(studentId, term);
        if (courseIds.isEmpty()) {
            return List.of();
        }

        Map<Long, Course> courseMap = courseMapper.selectList(
                        new LambdaQueryWrapper<Course>().in(Course::getId, courseIds))
                .stream()
                .collect(Collectors.toMap(Course::getId, Function.identity(), (a, b) -> a));

        return courseScheduleMapper.selectList(
                        new LambdaQueryWrapper<CourseSchedule>().in(CourseSchedule::getCourseId, courseIds))
                .stream()
                .filter(schedule -> courseMap.containsKey(schedule.getCourseId()))
                .map(schedule -> new TimetableItem(
                        courseMap.get(schedule.getCourseId()).getName(),
                        schedule.getDayOfWeek(),
                        schedule.getStartSection(),
                        schedule.getEndSection(),
                        schedule.getLocation(),
                        schedule.getStartWeek(),
                        schedule.getEndWeek()))
                .sorted(Comparator.comparingInt(TimetableItem::getDayOfWeek)
                        .thenComparingInt(TimetableItem::getStartSection))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getMyCredits(Long studentId, String term) {
        List<Long> courseIds = getActiveCourseIds(studentId, term);
        if (courseIds.isEmpty()) {
            return BigDecimal.ZERO;
        }

        LambdaQueryWrapper<Course> query = new LambdaQueryWrapper<Course>()
                .select(Course::getId, Course::getCredit)
                .in(Course::getId, courseIds);
        termSupport.applyScope(query, StringUtils.hasText(term) ? term : termSupport.current());
        return courseMapper.selectList(query)
                .stream()
                .map(Course::getCredit)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    @Transactional(readOnly = true)
    public String exportIcs(Long studentId, String term) {
        List<TimetableItem> items = getMyTimetable(studentId, term);
        String dtStamp = LocalDateTime.now(ZoneOffset.UTC).format(ICS_TIMESTAMP);
        String today = LocalDate.now().toString();

        StringBuilder ics = new StringBuilder();
        ics.append("BEGIN:VCALENDAR\r\n")
                .append("VERSION:2.0\r\n")
                .append("PRODID:-//Course System//Timetable//CN\r\n")
                .append("CALSCALE:GREGORIAN\r\n")
                .append("METHOD:PUBLISH\r\n")
                .append("X-WR-CALNAME:我的课表\r\n");

        int index = 0;
        LocalDate todayDate = LocalDate.parse(today);
        for (TimetableItem item : items) {
            int dayOfWeek = item.getDayOfWeek() == null ? 1 : item.getDayOfWeek();
            int startSection = item.getStartSection() == null ? 1 : item.getStartSection();
            int endSection = item.getEndSection() == null ? startSection : item.getEndSection();
            int startMinutes = sectionStartMinutes(startSection);
            int duration = Math.max(45, (endSection - startSection + 1) * 45);
            int endMinutes = startMinutes + duration;

            // 系统没有学期开学日期：以导出当天所在周为起点，找到该星期几最近的一天（含当天）
            int delta = (dayOfWeek - todayDate.getDayOfWeek().getValue() + 7) % 7;
            LocalDate classDate = todayDate.plusDays(delta);
            LocalDateTime start = classDate.atTime(startMinutes / 60, startMinutes % 60);
            LocalDateTime end = classDate.atTime(endMinutes / 60, endMinutes % 60);

            int startWeek = item.getStartWeek() == null ? 1 : item.getStartWeek();
            int endWeek = item.getEndWeek() == null ? startWeek : item.getEndWeek();
            int weeks = Math.max(1, endWeek - startWeek + 1);

            ics.append("BEGIN:VEVENT\r\n")
                    .append("UID:course-").append(studentId).append('-').append(index++).append('-')
                    .append(Math.abs(Objects.hashCode(item.getCourseName()))).append("@course-system\r\n")
                    .append("DTSTAMP:").append(dtStamp).append("\r\n")
                    .append("DTSTART:").append(start.format(ICS_DATE_TIME)).append("\r\n")
                    .append("DTEND:").append(end.format(ICS_DATE_TIME)).append("\r\n")
                    .append("RRULE:FREQ=WEEKLY;COUNT=").append(weeks).append("\r\n")
                    .append("SUMMARY:").append(escapeIcs(item.getCourseName())).append("\r\n")
                    .append("LOCATION:").append(escapeIcs(item.getLocation())).append("\r\n")
                    .append("END:VEVENT\r\n");
        }
        ics.append("END:VCALENDAR\r\n");
        return ics.toString();
    }

    private int sectionStartMinutes(int section) {
        if (section >= 1 && section < SECTION_START_MINUTES.length) {
            return SECTION_START_MINUTES[section];
        }
        return 8 * 60 + Math.max(0, section - 1) * 45;
    }

    private String escapeIcs(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace("\r\n", "\\n")
                .replace("\n", "\\n")
                .replace("\r", "\\n");
    }

    /**
     * 当前学生所有 ACTIVE 选课记录对应的课程 ID。
     */
    private List<Long> getActiveCourseIds(Long studentId, String term) {
        List<Long> enrolledCourseIds = enrollmentMapper.selectList(new LambdaQueryWrapper<Enrollment>()
                        .select(Enrollment::getCourseId)
                        .eq(Enrollment::getStudentId, studentId)
                        .eq(Enrollment::getStatus, EnrollmentStatus.ACTIVE.getValue()))
                .stream()
                .map(Enrollment::getCourseId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (enrolledCourseIds.isEmpty()) {
            return List.of();
        }
        // 选课记录跨学期存在，这里只保留目标学期的课程
        LambdaQueryWrapper<Course> query = new LambdaQueryWrapper<Course>()
                .select(Course::getId)
                .in(Course::getId, enrolledCourseIds);
        termSupport.applyScope(query, StringUtils.hasText(term) ? term : termSupport.current());
        return courseMapper.selectList(query).stream().map(Course::getId).toList();
    }
}
