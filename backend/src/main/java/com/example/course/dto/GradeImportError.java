package com.example.course.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 成绩导入的单行失败原因，line 为文件中的物理行号（含表头，从 1 开始）。
 */
@Data
@AllArgsConstructor
public class GradeImportError {

    private int line;

    private String message;
}
