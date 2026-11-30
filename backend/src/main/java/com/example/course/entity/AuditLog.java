package com.example.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 操作审计记录。
 *
 * <p>故意不建外键、也不做逻辑删除：审计的价值就在于「人删了、数据改了，记录还在」。
 * 操作人姓名是写入时的快照，账号后续改名或被删除都不影响这条记录的可读性。
 */
@Data
@TableName("audit_log")
public class AuditLog implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人ID；用户被删除后为 null，但姓名快照仍在 */
    private Long operatorId;

    private String operatorName;

    private String operatorRole;

    /** 操作类型编码，见 {@link com.example.course.common.AuditAction} */
    private String action;

    /** 对象类型：GRADE / USER / COURSE / ACCOUNT */
    private String targetType;

    private Long targetId;

    /** 可读描述 */
    private String detail;

    private String ip;

    private LocalDateTime createdAt;
}
