package com.example.course.support;

import com.example.course.dto.GradeSummary;
import com.example.course.dto.GradeView;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 成绩的「按课程编号聚合」规则集合。
 *
 * <p>集中在这里的原因：修读次数、已修学分、加权平均分这三件事必须用同一套口径。
 * 如果选课页按 A 算法、成绩单按 B 算法，学生看到的数字会对不上，而这类不一致
 * 往往只在毕业审核时才暴露，排查成本极高。
 */
public final class GradeStats {

    private GradeStats() {
    }

    /**
     * 给每条成绩标注「第几次修读同一课程编号」，原地修改并返回同一列表。
     *
     * <p>按学期升序编号（学期是定长编码，字符串序即时间序），同分同课再按 id 兜底，
     * 保证同一份数据每次算出来的次数一致。
     */
    public static List<GradeView> assignAttemptNumbers(List<GradeView> grades) {
        if (grades == null || grades.isEmpty()) {
            return grades == null ? List.of() : grades;
        }
        Map<String, List<GradeView>> byCode = new LinkedHashMap<>();
        for (GradeView grade : grades) {
            byCode.computeIfAbsent(keyOf(grade), code -> new ArrayList<>()).add(grade);
        }
        for (List<GradeView> attempts : byCode.values()) {
            attempts.sort(Comparator
                    .comparing((GradeView view) -> view.getTerm() == null ? "" : view.getTerm())
                    .thenComparing(view -> view.getId() == null ? 0L : view.getId()));
            for (int i = 0; i < attempts.size(); i++) {
                attempts.get(i).setAttemptNo(i + 1);
            }
        }
        return grades;
    }

    /**
     * 按课程编号聚合出汇总数据。
     *
     * @param passingScore 及格线，null 时退回 60
     */
    public static GradeSummary summarize(List<GradeView> grades, BigDecimal passingScore) {
        List<GradeView> rows = grades == null ? List.of() : grades;
        BigDecimal pass = passingScore == null ? new BigDecimal("60") : passingScore;

        Map<String, GradeView> bestByCode = new LinkedHashMap<>();
        Map<String, Integer> attemptsByCode = new LinkedHashMap<>();
        for (GradeView grade : rows) {
            String key = keyOf(grade);
            attemptsByCode.merge(key, 1, Integer::sum);
            GradeView current = bestByCode.get(key);
            if (current == null || higher(grade, current)) {
                bestByCode.put(key, grade);
            }
        }

        BigDecimal earnedCredits = BigDecimal.ZERO;
        BigDecimal weightedSum = BigDecimal.ZERO;
        BigDecimal creditBase = BigDecimal.ZERO;
        int passedCourses = 0;
        for (GradeView best : bestByCode.values()) {
            if (best.getScore() == null || best.getScore().compareTo(pass) < 0) {
                continue;
            }
            passedCourses++;
            BigDecimal credit = best.getCredit() == null ? BigDecimal.ZERO : best.getCredit();
            earnedCredits = earnedCredits.add(credit);
            if (credit.compareTo(BigDecimal.ZERO) > 0) {
                weightedSum = weightedSum.add(best.getScore().multiply(credit));
                creditBase = creditBase.add(credit);
            }
        }

        int retakeCourses = (int) attemptsByCode.values().stream().filter(count -> count > 1).count();
        BigDecimal average = creditBase.compareTo(BigDecimal.ZERO) > 0
                ? weightedSum.divide(creditBase, 2, RoundingMode.HALF_UP)
                : null;

        return new GradeSummary(bestByCode.size(), passedCourses, earnedCredits, average,
                rows.size(), retakeCourses);
    }

    /** 按课程编号聚合的键；编号缺失时退回课程 id，避免把不同课程合并成一条 */
    private static String keyOf(GradeView grade) {
        if (grade.getCourseCode() != null && !grade.getCourseCode().isBlank()) {
            return grade.getCourseCode();
        }
        return "#" + Objects.toString(grade.getCourseId(), "unknown");
    }

    private static boolean higher(GradeView candidate, GradeView current) {
        BigDecimal left = candidate.getScore();
        BigDecimal right = current.getScore();
        if (left == null) {
            return false;
        }
        return right == null || left.compareTo(right) > 0;
    }
}
