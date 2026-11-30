package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 成绩 CSV 导入结果：成功多少、失败多少，以及前若干条失败原因。
 */
@Data
@AllArgsConstructor
public class GradeImportResult {

    /** 有效数据行数（不含表头与空行） */
    private int total;

    private int created;

    private int updated;

    private int failed;

    /** 失败明细，最多保留 100 条，避免超大文件把响应撑爆 */
    private java.util.List<GradeImportError> errors;
}
