package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 学生成绩汇总（按课程编号去重）。
 *
 * <p>为什么必须去重：重修会让同一门课出现多条成绩。直接累加会算出「修了 2 门 CS101、
 * 拿了 8 学分」这种明显错误的数字，而培养方案只认这门课一次。
 *
 * <p>统计口径：
 * <ul>
 *   <li>课程数 / 已修学分 / 加权平均 —— 每门课取历史最高分，及格才算已修；</li>
 *   <li>成绩记录条数 —— 保留原始条数，学生能看出自己到底考过几次；</li>
 *   <li>重修门数 —— 同一课程编号有多条成绩的课程数。</li>
 * </ul>
 */
@Data
@AllArgsConstructor
public class GradeSummary {

    /** 修读过的课程门数（按课程编号去重） */
    private int courseCount;

    /** 已通过（最高分 ≥ 及格线）的课程门数，按课程编号去重 */
    private int passedCourses;

    /** 已修学分：通过的课程学分之和，重修不重复累加 */
    private BigDecimal earnedCredits;

    /** 加权平均分（只算通过的课程，按学分加权），无可统计课程时为 null */
    private BigDecimal weightedAverage;

    /** 成绩记录总条数（含重修） */
    private int attempts;

    /** 重修过的课程门数（同一课程编号有 2 条及以上成绩） */
    private int retakeCourses;
}
