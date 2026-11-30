package com.example.course.support;

import com.example.course.config.CourseSelectionProperties;
import org.springframework.stereotype.Component;

/**
 * 「当前学期」的唯一持有者。
 *
 * <p>为什么单独抽一个 Bean：
 * <ul>
 *   <li>{@link TermSupport} 需要它，学期字典服务也需要它（切换当前学期后要立刻生效）；</li>
 *   <li>如果让 {@code TermSupport} 直接依赖学期字典服务，字典服务又要用 {@code TermSupport}
 *       的格式校验，立刻变成循环依赖；</li>
 *   <li>学期字典服务读库拿当前学期，但 {@code TermSupport} 在每个请求里都会被调用，
 *       不能每次查库。放在这里做一层进程内缓存，切学期时由字典服务主动刷新。</li>
 * </ul>
 *
 * <p>初始值来自配置 {@code course.selection.current-term}：字典表为空时它就是兜底值，
 * 学校第一次启动不需要先去库里插一条学期记录。
 */
@Component
public class TermClock {

    /** 由学期字典服务在切换当前学期时更新，读多写极少，volatile 足够 */
    private volatile String current;

    public TermClock(CourseSelectionProperties selectionProperties) {
        this.current = selectionProperties.getCurrentTerm();
    }

    public String current() {
        return current;
    }

    /**
     * 只在学期字典服务内部调用（启动时按库里的标记对齐、管理员切换当前学期时刷新）。
     */
    public void set(String term) {
        if (TermFormat.isValid(term)) {
            this.current = term.trim();
        }
    }
}
