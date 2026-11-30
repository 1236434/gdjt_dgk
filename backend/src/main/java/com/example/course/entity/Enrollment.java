package com.example.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("enrollment")
public class Enrollment implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long studentId;

    private Long courseId;

    private Integer status;

    /**
     * 是否重修：选课时该课程编号已有成绩记录。
     *
     * <p>用 {@code Integer} 而不是 {@code Boolean}：MySQL 的 TINYINT(1) 与 MyBatis 默认映射更稳，
     * 且「未知」和「否」在历史数据里需要区分（老数据迁移前无从判断）。
     */
    private Integer retake;

    private LocalDateTime createdAt;

    private LocalDateTime cancelledAt;

    private String activeKey;
}
