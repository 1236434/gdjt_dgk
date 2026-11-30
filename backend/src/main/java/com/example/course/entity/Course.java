package com.example.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

@Data
@TableName("course")
public class Course implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String courseCode;

    /** 开课学期，如 2025-2026-1。同一课程编号可在不同学期重复开设 */
    private String term;

    private String name;

    /** 授课教师姓名，冗余存储，列表直接展示 */
    private String teacher;

    /** 授课教师 user.id；为空表示该课程尚未绑定系统账号，按姓名归属 */
    private Long teacherId;

    private String department;

    private BigDecimal credit;

    private Integer capacity;

    private Integer selectedCount;

    private Integer status;

    /**
     * 软删除标记，MyBatis-Plus 自动在全部查询上追加 {@code deleted = 0}。
     *
     * <p>删除时写入本行 id 而不是 1：唯一键是 (course_code, deleted)，
     * 若固定写 1，同一课程编号被删两次就会撞唯一键；写自身 id 则天然互不相同，
     * 同时保证「未删除的课程编号仍然唯一」。
     */
    @TableLogic(value = "0", delval = "id")
    private Long deleted;
}
