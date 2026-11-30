package com.example.course.common;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 审计操作类型。
 *
 * <p>用字符串常量而不是 Java 枚举，是为了让历史数据里的旧编码在代码删掉某个枚举值后
 * 依然能展示（标签表里查不到就回退显示编码本身），不会因为一次重构让审计记录变成空白。
 */
public final class AuditAction {

    // 成绩
    public static final String GRADE_CREATE = "GRADE_CREATE";
    public static final String GRADE_UPDATE = "GRADE_UPDATE";
    public static final String GRADE_DELETE = "GRADE_DELETE";
    public static final String GRADE_IMPORT = "GRADE_IMPORT";

    // 账号
    public static final String USER_CREATE = "USER_CREATE";
    public static final String USER_UPDATE = "USER_UPDATE";
    public static final String USER_RESET_PASSWORD = "USER_RESET_PASSWORD";
    public static final String USER_STATUS = "USER_STATUS";

    /** 学生自助注册 */
    public static final String USER_REGISTER = "USER_REGISTER";
    public static final String PASSWORD_CHANGE = "PASSWORD_CHANGE";

    // 课程
    public static final String COURSE_CREATE = "COURSE_CREATE";
    public static final String COURSE_UPDATE = "COURSE_UPDATE";
    public static final String COURSE_DELETE = "COURSE_DELETE";
    public static final String COURSE_STATUS = "COURSE_STATUS";

    // 学期
    public static final String SEMESTER_CREATE = "SEMESTER_CREATE";
    public static final String SEMESTER_UPDATE = "SEMESTER_UPDATE";
    public static final String SEMESTER_DELETE = "SEMESTER_DELETE";

    /** 切换当前学期：影响所有学生的选课范围，属于必须留痕的操作 */
    public static final String SEMESTER_SWITCH = "SEMESTER_SWITCH";

    /** 按保留期裁剪审计日志本身，也要留痕 */
    public static final String AUDIT_CLEANUP = "AUDIT_CLEANUP";

    /** 编码 -> 中文标签，同时决定前端筛选下拉的顺序 */
    private static final Map<String, String> LABELS = new LinkedHashMap<>();

    static {
        LABELS.put(GRADE_CREATE, "录入成绩");
        LABELS.put(GRADE_UPDATE, "修改成绩");
        LABELS.put(GRADE_DELETE, "删除成绩");
        LABELS.put(GRADE_IMPORT, "批量导入成绩");
        LABELS.put(USER_CREATE, "新增账号");
        LABELS.put(USER_UPDATE, "修改账号");
        LABELS.put(USER_RESET_PASSWORD, "重置密码");
        LABELS.put(USER_STATUS, "启用/禁用账号");
        LABELS.put(PASSWORD_CHANGE, "修改自己的密码");
        LABELS.put(COURSE_CREATE, "新增课程");
        LABELS.put(COURSE_UPDATE, "修改课程");
        LABELS.put(COURSE_DELETE, "删除课程");
        LABELS.put(COURSE_STATUS, "开关选课");
        LABELS.put(USER_REGISTER, "学生自助注册");
        LABELS.put(SEMESTER_CREATE, "新增学期");
        LABELS.put(SEMESTER_UPDATE, "修改学期");
        LABELS.put(SEMESTER_DELETE, "删除学期");
        LABELS.put(SEMESTER_SWITCH, "切换当前学期");
        LABELS.put(AUDIT_CLEANUP, "清理审计日志");
    }

    private AuditAction() {
    }

    /** 全部可选项，供前端渲染筛选下拉 */
    public static Map<String, String> labels() {
        return LABELS;
    }

    /** 查不到标签时回退成编码，保证老数据也能显示 */
    public static String labelOf(String action) {
        return action == null ? "" : LABELS.getOrDefault(action, action);
    }
}
