package com.example.course.controller;

import com.example.course.common.BusinessException;
import com.example.course.common.PageResult;
import com.example.course.common.Result;
import com.example.course.common.ResultCode;
import com.example.course.dto.GradeFormRequest;
import com.example.course.dto.GradeImportResult;
import com.example.course.dto.GradeView;
import com.example.course.dto.StudentOption;
import com.example.course.service.GradeService;
import com.example.course.support.FileResponses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 成绩管理接口。
 *
 * <p>管理员可管理全部课程成绩；教师只能查看 / 录入自己授课课程的成绩（服务层按 teacher_id 校验）。
 */
@Validated
@Tag(name = "教务 · 成绩管理", description = "成绩录入、CSV / Excel 批量导入与导出")
@RestController
@RequestMapping("/admin/grades")
@RequiredArgsConstructor
public class AdminGradeController {

    private final GradeService gradeService;

    @GetMapping
    public Result<PageResult<GradeView>> list(
            @RequestAttribute("role") String role,
            @RequestAttribute("userId") Long userId,
            @RequestParam(required = false) String studentKeyword,
            @RequestParam(required = false) String courseKeyword,
            @RequestParam(required = false) String term,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码不能小于 1") Integer pageNum,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页条数不能小于 1")
            @Max(value = 100, message = "每页条数不能超过 100") Integer pageSize) {
        requireTeacherOrAdmin(role);
        return Result.ok(gradeService.list(studentKeyword, courseKeyword, term, role, userId, pageNum, pageSize));
    }

    @PostMapping
    public Result<Long> create(@RequestAttribute("role") String role,
                               @RequestAttribute("userId") Long userId,
                               @Valid @RequestBody GradeFormRequest request) {
        requireTeacherOrAdmin(role);
        return Result.ok(gradeService.create(request, role, userId));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@RequestAttribute("role") String role,
                               @RequestAttribute("userId") Long userId,
                               @PathVariable @Positive(message = "成绩ID必须为正数") Long id,
                               @Valid @RequestBody GradeFormRequest request) {
        requireTeacherOrAdmin(role);
        gradeService.update(id, request, role, userId);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@RequestAttribute("role") String role,
                               @RequestAttribute("userId") Long userId,
                               @PathVariable @Positive(message = "成绩ID必须为正数") Long id) {
        requireTeacherOrAdmin(role);
        gradeService.delete(id, role, userId);
        return Result.ok();
    }

    /**
     * 录入成绩时的学生远程搜索，按学号 / 姓名模糊匹配。
     */
    @GetMapping("/students")
    public Result<List<StudentOption>> students(@RequestAttribute("role") String role,
                                                @RequestParam(required = false) String keyword) {
        requireTeacherOrAdmin(role);
        return Result.ok(gradeService.searchStudents(keyword));
    }

    /**
     * 按当前筛选条件导出 CSV。
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestAttribute("role") String role,
                                         @RequestAttribute("userId") Long userId,
                                         @RequestParam(required = false) String studentKeyword,
                                         @RequestParam(required = false) String courseKeyword,
                                         @RequestParam(required = false) String term) {
        requireTeacherOrAdmin(role);
        String csv = gradeService.exportCsv(studentKeyword, courseKeyword, term, role, userId);
        return csvResponse(csv, "grades.csv");
    }

    /**
     * 下载导入模板。`format=xlsx` 返回 Excel 模板，默认返回 CSV。
     */
    @GetMapping("/template")
    public ResponseEntity<byte[]> template(@RequestAttribute("role") String role,
                                           @RequestParam(required = false, defaultValue = "csv") String format) {
        requireTeacherOrAdmin(role);
        if ("xlsx".equalsIgnoreCase(format) || "excel".equalsIgnoreCase(format)) {
            return xlsxResponse(gradeService.templateExcel(), "grade-import-template.xlsx");
        }
        return csvResponse(gradeService.templateCsv(), "grade-import-template.csv");
    }

    /**
     * 批量导入成绩，支持 .csv / .xlsx / .xls。已存在的（学生 + 课程 + 学期）更新成绩，不存在的新增。
     */
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<GradeImportResult> importGrades(@RequestAttribute("role") String role,
                                                  @RequestAttribute("userId") Long userId,
                                                  @RequestParam("file") MultipartFile file) {
        requireTeacherOrAdmin(role);
        return Result.ok(gradeService.importGrades(file, role, userId));
    }

    private ResponseEntity<byte[]> csvResponse(String csv, String filename) {
        return FileResponses.csv(csv, filename);
    }

    private ResponseEntity<byte[]> xlsxResponse(byte[] bytes, String filename) {
        return FileResponses.attachment(bytes, filename,
                MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    private void requireTeacherOrAdmin(String role) {
        if (!"admin".equals(role) && !"teacher".equals(role)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅管理员或教师可管理成绩");
        }
    }
}
