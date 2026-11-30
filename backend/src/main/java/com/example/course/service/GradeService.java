package com.example.course.service;

import com.example.course.common.PageResult;
import com.example.course.dto.GradeFormRequest;
import com.example.course.dto.GradeImportResult;
import com.example.course.dto.GradeSummary;
import com.example.course.dto.GradeView;
import com.example.course.dto.StudentOption;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 成绩业务：教务端 / 任课教师录入维护，学生查看自己的成绩；先修课判定也读取这里的数据。
 *
 * <p>所有写操作都带角色与操作人：管理员可操作全部课程，教师只能操作自己授课课程的成绩。
 */
public interface GradeService {

    /**
     * 成绩分页查询。teacher 角色只返回自己授课课程的成绩。
     *
     * @param term 学期（按成绩所属学期过滤），为空表示全部学期
     */
    PageResult<GradeView> list(String studentKeyword, String courseKeyword, String term, String role, Long userId,
                               int pageNum, int pageSize);

    /**
     * 录入一条成绩，返回主键。
     */
    Long create(GradeFormRequest request, String role, Long userId);

    /**
     * 修改成绩。
     */
    void update(Long id, GradeFormRequest request, String role, Long userId);

    /**
     * 删除成绩：删除后该学生这门课不再算「已修」，之后的先修课校验会重新拦截。
     */
    void delete(Long id, String role, Long userId);

    /**
     * 学生自己的成绩列表（含是否及格）。
     *
     * @param term 学期，为空表示全部学期（跨学期看成绩是学生端的常态）
     */
    List<GradeView> listByStudent(Long studentId, String term);

    /**
     * 学生成绩汇总：按课程编号去重后的课程数、已修学分、加权平均分与重修门数。
     *
     * <p>必须由后端算：重修会让同一门课出现多条成绩，前端各自累加必然算出「学分翻倍」。
     *
     * @param term 学期，为空表示全部学期
     */
    GradeSummary getStudentSummary(Long studentId, String term);

    /**
     * 学生成绩单导出（CSV，按学期正序 + 课程编号排序，末尾附已修学分与加权平均分）。
     *
     * <p>学生需要的是能直接发给家长 / 实习单位的一张表，所以学期写成可读文案，
     * 统计口径只算及格课程 —— 与「已修学分」保持一致，避免出现「平均分 70 但学分没拿到」的矛盾。
     */
    String exportStudentCsv(Long studentId);

    /**
     * 录入成绩时按学号 / 姓名搜索学生，最多返回 20 条。
     */
    List<StudentOption> searchStudents(String keyword);

    /**
     * 按当前筛选条件导出 CSV（含 BOM，Excel 直接打开不乱码）。
     */
    String exportCsv(String studentKeyword, String courseKeyword, String term, String role, Long userId);

    /**
     * 批量导入成绩：列顺序为 学号,课程编号,学期,成绩；已存在的（学生+课程+学期）更新成绩。
     * 课程按「编号 + 学期」定位——同一门课在不同学期各有一条课程记录。
     *
     * <p>文件按扩展名与内容头自动识别 CSV（UTF-8 / GBK）与 Excel（.xlsx / .xls），
     * 有表头则跳过，失败行按「文件里的物理行号」返回原因。
     */
    GradeImportResult importGrades(MultipartFile file, String role, Long userId);

    /**
     * CSV 导入模板内容（带 BOM，Excel 直接打开不乱码）。
     */
    String templateCsv();

    /**
     * Excel 导入模板（.xlsx），列与 CSV 模板一致。
     */
    byte[] templateExcel();
}
