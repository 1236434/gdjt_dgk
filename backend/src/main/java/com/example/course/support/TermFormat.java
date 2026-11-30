package com.example.course.support;

import com.example.course.common.BusinessException;
import com.example.course.common.ResultCode;

import java.util.regex.Pattern;

/**
 * 学期字符串的格式规则与展示文案。
 *
 * <p>纯静态工具，不依赖任何 Bean：学期格式在三个地方都要用（配置启动校验、
 * {@link TermSupport} 的入参规范化、学期字典的增改），如果放在其中一处的实例方法里，
 * 另外两处就得反向依赖它，容易绕成循环依赖。
 */
public final class TermFormat {

    /** 学年-学年-第几学期，如 2025-2026-1 */
    public static final Pattern PATTERN = Pattern.compile("^\\d{4}-\\d{4}-[1-3]$");

    /** 错误提示里统一用的样例，改格式时只改这一处 */
    public static final String SAMPLE = "2025-2026-1";

    private TermFormat() {
    }

    public static boolean isValid(String term) {
        return term != null && PATTERN.matcher(term.trim()).matches();
    }

    /**
     * 校验学期格式，不合法直接抛 400。
     *
     * @param term 待校验的学期
     * @return 去掉首尾空格后的学期
     */
    public static String requireValid(String term) {
        if (term == null || term.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "学期不能为空");
        }
        String value = term.trim();
        if (!PATTERN.matcher(value).matches()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "学期格式不合法：" + value + "，应为 " + SAMPLE);
        }
        return value;
    }

    /**
     * 展示文案：2025-2026-1 → 2025-2026 学年第 1 学期。
     *
     * <p>格式不认识的学期原样返回，不要在这里抛异常 —— 展示层不该因为一条脏数据整页报错。
     */
    public static String display(String term) {
        if (term == null || term.isBlank()) {
            return "未标注学期";
        }
        String value = term.trim();
        if (!PATTERN.matcher(value).matches()) {
            return value;
        }
        String academicYear = value.substring(0, 9);
        String half = value.substring(10);
        return academicYear + " 学年第 " + half + " 学期";
    }
}
