package com.example.course.config;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * 选课相关的可调策略，全部来自 application.yml 的 {@code course.selection.*}。
 *
 * <p>放在一个类里而不是散落的 {@code @Value}：配置项集中、可校验、改了位置只要改这里。
 */
@Data
@Component
@ConfigurationProperties(prefix = "course.selection")
public class CourseSelectionProperties {

    /**
     * 当前学期，如 2025-2026-1。选课、课表、学分统计、看板默认都按它过滤；
     * 课程上留空学期的历史数据也视为属于当前学期。
     */
    private String currentTerm = "2025-2026-1";

    /** 单学期可选学分上限 */
    private BigDecimal maxCredits = new BigDecimal("30");

    /**
     * 先修课成绩及格线（百分制）。
     * 先修课判定看 course_grade 中的最高分是否达到该值，改这里即可整体调整。
     */
    private BigDecimal passingScore = new BigDecimal("60");

    /**
     * 已经及格（历史最高分 ≥ {@link #passingScore}）后是否还允许再选同一门课。
     *
     * <p>两种真实场景都要考虑：
     * <ul>
     *   <li>挂科后重修 —— 必须允许，否则学生拿不到这门课的学分；</li>
     *   <li>及格后刷分 —— 各校政策不一：有的允许（取最高分），有的禁止（避免学生刷绩点）。</li>
     * </ul>
     * 所以拆成开关：关掉只影响「已及格」，不影响挂科重修。
     */
    private boolean allowRetakeAfterPass = true;

    /**
     * 选课开放时间，ISO-8601 格式（如 2026-09-01T08:00:00），留空表示不限制开始时间。
     */
    private String enrollStart = "";

    /**
     * 选课截止时间，留空表示不限制结束时间。
     */
    private String enrollEnd = "";

    /**
     * 退课截止时间，留空表示不限制。
     * 三个时间都支持用 "T" 或空格分隔日期与时间。
     */
    private String cancelDeadline = "";

    private RateLimit rateLimit = new RateLimit();

    /** 解析后的选课开始 / 结束时间，为空表示该侧不限制 */
    private LocalDateTime enrollStartTime;

    private LocalDateTime enrollEndTime;

    /** 解析后的退课截止时间，为空表示不限制 */
    private LocalDateTime cancelDeadlineTime;

    private static final List<DateTimeFormatter> TIME_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));

    /** 学期格式：学年-学年-第几学期，如 2025-2026-1 */
    private static final java.util.regex.Pattern TERM_PATTERN =
            java.util.regex.Pattern.compile("^\\d{4}-\\d{4}-[1-3]$");

    @PostConstruct
    void parseTimes() {
        if (currentTerm == null || !TERM_PATTERN.matcher(currentTerm.trim()).matches()) {
            throw new IllegalStateException(
                    "course.selection.current-term 格式不合法：" + currentTerm + "，应为 2025-2026-1");
        }
        currentTerm = currentTerm.trim();
        if (passingScore == null || passingScore.compareTo(BigDecimal.ZERO) < 0
                || passingScore.compareTo(new BigDecimal("100")) > 0) {
            // 配错了就启动失败，比运行到选课校验才报错好排查
            throw new IllegalStateException(
                    "course.selection.passing-score 必须在 0~100 之间，当前为：" + passingScore);
        }
        enrollStartTime = parseTime(enrollStart, "enroll-start");
        enrollEndTime = parseTime(enrollEnd, "enroll-end");
        cancelDeadlineTime = parseTime(cancelDeadline, "cancel-deadline");

        if (enrollStartTime != null && enrollEndTime != null && enrollStartTime.isAfter(enrollEndTime)) {
            throw new IllegalStateException("course.selection.enroll-start 不能晚于 enroll-end");
        }
    }

    /**
     * 当前是否处于选课开放窗口内。
     */
    public boolean isEnrollOpen(LocalDateTime now) {
        return (enrollStartTime == null || !now.isBefore(enrollStartTime))
                && (enrollEndTime == null || !now.isAfter(enrollEndTime));
    }

    private LocalDateTime parseTime(String value, String key) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        for (DateTimeFormatter formatter : TIME_FORMATS) {
            try {
                return LocalDateTime.parse(text, formatter);
            } catch (DateTimeParseException ignored) {
                // 换下一种格式再试
            }
        }
        // 配错了就启动失败，比运行到选课 / 退课时才报错好排查
        throw new IllegalStateException(
                "course.selection." + key + " 格式不合法：" + text + "，应为 2026-12-31T23:59:59");
    }

    /** 选课接口的限流参数 */
    @Data
    public static class RateLimit {

        /** 关闭后不做任何限制 */
        private boolean enabled = true;

        /** 每个学生最多可连续发起的选课请求数（令牌桶容量） */
        private int capacity = 10;

        /** 桶从空到满所需秒数，即平均每 capacity/refillSeconds 秒放行一个请求 */
        private int refillSeconds = 10;
    }
}
