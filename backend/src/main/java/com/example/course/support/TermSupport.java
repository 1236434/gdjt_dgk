package com.example.course.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.course.entity.Course;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 学期维度的公共规则。
 *
 * <p>集中在一处，避免「课程列表按学期过滤、课表按学期过滤、选课校验学期」各写一遍正则与空值兜底，
 * 三处慢慢就不一致了。
 *
 * <p>空学期（历史数据 / 手工插入的行）一律视为「当前学期」：
 * 学期字段是后加的，线上老库升级前创建的课程没有学期值，
 * 若把它们当成「不属于任何学期」，这些课会突然不能选、也不会出现在课表里。
 */
@Component
@RequiredArgsConstructor
public class TermSupport {

    private final TermClock termClock;

    public String current() {
        return termClock.current();
    }

    /**
     * 该学期是否属于当前学期（空学期视为当前学期）。
     */
    public boolean isCurrent(String term) {
        return !StringUtils.hasText(term) || term.trim().equals(current());
    }

    /**
     * 校验并规范化学期：空值落到当前学期，非空必须是合法格式。
     */
    public String normalize(String term) {
        if (!StringUtils.hasText(term)) {
            return current();
        }
        return TermFormat.requireValid(term);
    }

    /**
     * 学期条件等价的 IN 列表：当前学期要连带空学期（老数据），其它学期只有自己。
     * 给不方便拼 Wrapper 的原生 SQL（如学分汇总）使用。
     */
    public java.util.List<String> scopeTerms(String term) {
        String value = StringUtils.hasText(term) ? term.trim() : current();
        return value.equals(current())
                ? java.util.List.of(value, "")
                : java.util.List.of(value);
    }

    /**
     * 给课程查询追加学期条件。
     *
     * <p>筛当前学期时把空学期也算进去（老数据兼容）；筛其它学期则精确匹配。
     * 不传学期表示不限，用于教务端「看全部学期」。
     */
    public void applyScope(LambdaQueryWrapper<Course> query, String term) {
        if (!StringUtils.hasText(term)) {
            return;
        }
        String value = term.trim();
        if (value.equals(current())) {
            query.and(wrapper -> wrapper.eq(Course::getTerm, value).or().eq(Course::getTerm, ""));
        } else {
            query.eq(Course::getTerm, value);
        }
    }
}
