package com.example.course.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.course.common.AuditAction;
import com.example.course.common.BusinessException;
import com.example.course.common.PageResult;
import com.example.course.common.ResultCode;
import com.example.course.config.CourseSelectionProperties;
import com.example.course.dto.GradeFormRequest;
import com.example.course.dto.GradeImportError;
import com.example.course.dto.GradeImportResult;
import com.example.course.dto.GradeRow;
import com.example.course.dto.GradeSummary;
import com.example.course.dto.GradeView;
import com.example.course.dto.StudentOption;
import com.example.course.entity.Course;
import com.example.course.entity.CourseGrade;
import com.example.course.entity.User;
import com.example.course.mapper.CourseGradeMapper;
import com.example.course.mapper.CourseMapper;
import com.example.course.mapper.UserMapper;
import com.example.course.service.AuditService;
import com.example.course.service.GradeService;
import com.example.course.support.GradeStats;
import com.example.course.support.TermFormat;
import com.example.course.support.TermSupport;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class GradeServiceImpl implements GradeService {

    private static final int MAX_PAGE_SIZE = 100;

    /** 学生搜索下拉最多返回的条数，避免关键字过宽时把整张用户表拉到前端 */
    private static final int STUDENT_SEARCH_LIMIT = 20;

    /** 单次导入最多数据行数 */
    private static final int MAX_IMPORT_ROWS = 1000;

    /** 导入失败明细最多返回的条数 */
    private static final int MAX_IMPORT_ERRORS = 100;

    /** 导入文件体积上限：成绩单是纯文本 / 小表格，2MB 足够 1000 行 */
    private static final long MAX_IMPORT_BYTES = 2L * 1024 * 1024;

    /** 导入模板列数：学号、课程编号、学期、成绩 */
    private static final int IMPORT_COLUMNS = 4;

    private static final String CSV_HEADER = "学号,姓名,课程编号,课程名称,学分,学期,成绩,是否及格,录入时间\r\n";

    private static final String IMPORT_HEADER = "学号,课程编号,学期,成绩";

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final CourseGradeMapper courseGradeMapper;
    private final UserMapper userMapper;
    private final CourseMapper courseMapper;
    private final CourseSelectionProperties selectionProperties;
    private final AuditService auditService;
    private final TermSupport termSupport;

    @Override
    public PageResult<GradeView> list(String studentKeyword, String courseKeyword, String term,
                                      String role, Long userId, int pageNum, int pageSize) {
        int safePageNum = Math.max(pageNum, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);

        Page<GradeRow> page = new Page<>(safePageNum, safePageSize);
        IPage<GradeRow> result = courseGradeMapper.selectGradePage(page,
                trimToNull(studentKeyword), trimToNull(courseKeyword), trimToNull(term),
                teacherScope(role, userId));
        List<GradeView> records = result.getRecords().stream().map(this::toView).toList();
        return PageResult.of(result, records);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(GradeFormRequest request, String role, Long userId) {
        User student = validateStudent(request.getStudentId());
        Course course = validateCourse(request.getCourseId());
        String term = resolveTerm(request.getTerm(), course);
        requireCourseAccess(course, role, userId);
        ensureNoDuplicate(request.getStudentId(), request.getCourseId(), term, null);

        CourseGrade grade = new CourseGrade();
        grade.setStudentId(request.getStudentId());
        grade.setCourseId(request.getCourseId());
        grade.setTerm(term);
        grade.setScore(request.getScore());
        try {
            courseGradeMapper.insert(grade);
        } catch (DuplicateKeyException e) {
            // 并发下两个请求同时通过上面的查重，由唯一键兜底
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "该学生这个学期已有这门课的成绩，请直接修改");
        }
        auditService.record(AuditAction.GRADE_CREATE, "GRADE", grade.getId(),
                String.format("为 %s(%s) 录入 %s(%s) %s 成绩 %s",
                        student.getName(), student.getUsername(),
                        course.getName(), course.getCourseCode(), term, plain(request.getScore())));
        return grade.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, GradeFormRequest request, String role, Long userId) {
        CourseGrade existing = requireGrade(id);
        Course existingCourse = validateCourse(existing.getCourseId());
        requireCourseAccess(existingCourse, role, userId);

        User student = validateStudent(request.getStudentId());
        Course targetCourse = validateCourse(request.getCourseId());
        requireCourseAccess(targetCourse, role, userId);
        String term = resolveTerm(request.getTerm(), targetCourse);
        ensureNoDuplicate(request.getStudentId(), request.getCourseId(), term, id);

        // 只更新表单涉及的列，避免把并发修改过的其他字段覆盖回旧值
        try {
            courseGradeMapper.update(null, new LambdaUpdateWrapper<CourseGrade>()
                    .eq(CourseGrade::getId, id)
                    .set(CourseGrade::getStudentId, request.getStudentId())
                    .set(CourseGrade::getCourseId, request.getCourseId())
                    .set(CourseGrade::getTerm, term)
                    .set(CourseGrade::getScore, request.getScore()));
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "该学生这个学期已有这门课的成绩，请直接修改");
        }
        auditService.record(AuditAction.GRADE_UPDATE, "GRADE", id,
                String.format("把 %s(%s) 的 %s(%s) %s 成绩由 %s 改为 %s",
                        student.getName(), student.getUsername(),
                        targetCourse.getName(), targetCourse.getCourseCode(), term,
                        plain(existing.getScore()), plain(request.getScore())));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, String role, Long userId) {
        CourseGrade existing = requireGrade(id);
        Course course = validateCourse(existing.getCourseId());
        requireCourseAccess(course, role, userId);
        int deleted = courseGradeMapper.deleteById(id);
        if (deleted == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "成绩记录不存在");
        }
        User student = userMapper.selectById(existing.getStudentId());
        auditService.record(AuditAction.GRADE_DELETE, "GRADE", id,
                String.format("删除 %s 的 %s(%s) %s 成绩 %s",
                        student == null ? "学生#" + existing.getStudentId() : student.getName(),
                        course.getName(), course.getCourseCode(), existing.getTerm(),
                        plain(existing.getScore())));
    }

    @Override
    public List<GradeView> listByStudent(Long studentId, String term) {
        // 修读次数必须基于该学生的全部历史成绩来计算：
        // 如果先按学期过滤再编号，学生会看到「本学期重修 CS101」显示成第 1 次，
        // 因为这条记录在过滤后成了孤例。所以先查全量、编号，最后再按学期筛选。
        List<GradeView> all = GradeStats.assignAttemptNumbers(
                courseGradeMapper.selectRowsByStudent(studentId, null)
                        .stream().map(this::toView).toList());
        String filter = trimToNull(term);
        if (filter == null) {
            return all;
        }
        return all.stream().filter(view -> filter.equals(view.getTerm())).toList();
    }

    @Override
    public GradeSummary getStudentSummary(Long studentId, String term) {
        return GradeStats.summarize(listByStudent(studentId, term), selectionProperties.getPassingScore());
    }

    @Override
    public List<StudentOption> searchStudents(String keyword) {
        LambdaQueryWrapper<User> query = new LambdaQueryWrapper<User>()
                .select(User::getId, User::getUsername, User::getName, User::getDepartment)
                .eq(User::getRole, "student")
                .orderByAsc(User::getUsername)
                .last("LIMIT " + STUDENT_SEARCH_LIMIT);
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            query.and(wrapper -> wrapper.like(User::getUsername, trimmed)
                    .or().like(User::getName, trimmed));
        }
        return userMapper.selectList(query).stream()
                .map(user -> new StudentOption(user.getId(), user.getUsername(), user.getName(),
                        user.getDepartment()))
                .toList();
    }

    @Override
    public String exportStudentCsv(Long studentId) {
        List<GradeView> grades = new ArrayList<>(listByStudent(studentId, null));
        // 学期是定长编码（2025-2026-1），字符串升序即时间升序；学期内按课程编号排，便于对照培养方案
        grades.sort(Comparator
                .comparing((GradeView view) -> view.getTerm() == null ? "" : view.getTerm())
                .thenComparing(view -> view.getCourseCode() == null ? "" : view.getCourseCode()));

        StringBuilder csv = new StringBuilder("\uFEFF")
                .append("学期,课程编号,课程名称,学分,成绩,是否及格,修读次数,录入时间\r\n");

        for (GradeView grade : grades) {
            String passedText = grade.isPassed() ? "及格" : "不及格";
            String attemptText = grade.getAttemptNo() == null
                    ? ""
                    : (grade.isRetake() ? "第 " + grade.getAttemptNo() + " 次（重修）" : "第 1 次");
            csv.append(csvCell(TermFormat.display(grade.getTerm()))).append(',')
                    .append(csvCell(grade.getCourseCode())).append(',')
                    .append(csvCell(grade.getCourseName())).append(',')
                    .append(csvCell(grade.getCredit())).append(',')
                    .append(csvCell(grade.getScore())).append(',')
                    .append(csvCell(passedText)).append(',')
                    .append(csvCell(attemptText)).append(',')
                    .append(csvCell(grade.getCreatedAt() == null ? "" : grade.getCreatedAt().format(TIME_FORMATTER)))
                    .append("\r\n");
        }

        // 汇总口径按课程编号去重：重修不会把同一门课的学分算两遍。
        // 明细行保留每次考试，汇总行只认每门课的最好成绩，两者口径差异在下面两行里说清楚。
        GradeSummary summary = GradeStats.summarize(grades, selectionProperties.getPassingScore());
        csv.append("\r\n")
                .append(csvCell("成绩单统计")).append(',')
                .append(csvCell("课程数")).append(',')
                .append(csvCell(summary.getCourseCount())).append(',')
                .append(csvCell("已修学分")).append(',')
                .append(csvCell(summary.getEarnedCredits().stripTrailingZeros().toPlainString())).append(',')
                .append(csvCell("加权平均分")).append(',')
                .append(csvCell(summary.getWeightedAverage() == null
                        ? "—"
                        : summary.getWeightedAverage().stripTrailingZeros().toPlainString()))
                .append("\r\n")
                .append(csvCell("成绩单说明")).append(',')
                .append(csvCell("记录条数")).append(',')
                .append(csvCell(summary.getAttempts())).append(',')
                .append(csvCell("重修门数")).append(',')
                .append(csvCell(summary.getRetakeCourses())).append(',')
                .append(csvCell("统计口径")).append(',')
                .append(csvCell("按课程编号去重，取每门课最高分"))
                .append("\r\n");
        return csv.toString();
    }

    @Override
    public String exportCsv(String studentKeyword, String courseKeyword, String term,
                            String role, Long userId) {
        List<GradeRow> rows = courseGradeMapper.selectRowsForExport(
                trimToNull(studentKeyword), trimToNull(courseKeyword), trimToNull(term),
                teacherScope(role, userId));
        StringBuilder csv = new StringBuilder("\uFEFF").append(CSV_HEADER);
        for (GradeRow row : rows) {
            csv.append(csvCell(row.getStudentUsername())).append(',')
                    .append(csvCell(row.getStudentName())).append(',')
                    .append(csvCell(row.getCourseCode())).append(',')
                    .append(csvCell(row.getCourseName())).append(',')
                    .append(csvCell(row.getCredit())).append(',')
                    .append(csvCell(row.getTerm())).append(',')
                    .append(csvCell(row.getScore())).append(',')
                    .append(csvCell(passed(row.getScore()) ? "及格" : "不及格")).append(',')
                    .append(csvCell(row.getCreatedAt() == null ? "" : row.getCreatedAt().format(TIME_FORMATTER)))
                    .append("\r\n");
        }
        return csv.toString();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GradeImportResult importGrades(MultipartFile file, String role, Long userId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "请选择要导入的文件");
        }
        List<ImportLine> lines = readRows(file);

        List<GradeImportError> errors = new ArrayList<>();
        int total = 0;
        int created = 0;
        int updated = 0;
        int failed = 0;
        boolean headerChecked = false;

        for (ImportLine line : lines) {
            List<String> cells = line.cells();
            if (isBlankRow(cells)) {
                continue;
            }
            if (!headerChecked) {
                headerChecked = true;
                if (isHeader(cells)) {
                    continue;
                }
            }
            total++;
            if (total > MAX_IMPORT_ROWS) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                        "单次最多导入 " + MAX_IMPORT_ROWS + " 行，请拆分文件后重试");
            }
            try {
                boolean inserted = importRow(cells, role, userId);
                if (inserted) {
                    created++;
                } else {
                    updated++;
                }
            } catch (BusinessException e) {
                failed++;
                addError(errors, line.lineNo(), e.getMessage());
            } catch (Exception e) {
                failed++;
                addError(errors, line.lineNo(), "数据格式错误，请检查该行内容");
            }
        }
        // 逐行错误已经随结果返回给前端；审计只记批次结果，不把上千行明细塞进一条记录
        auditService.record(AuditAction.GRADE_IMPORT, "GRADE", null,
                String.format("批量导入成绩：共 %d 行，新增 %d 条、更新 %d 条、失败 %d 条",
                        total, created, updated, failed));
        return new GradeImportResult(total, created, updated, failed, errors);
    }

    @Override
    public String templateCsv() {
        return "\uFEFF" + IMPORT_HEADER + "\r\nstudent1,CS101,2025-2026-1,86\r\n";
    }

    @Override
    public byte[] templateExcel() {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("成绩导入模板");
            CellStyle headerStyle = workbook.createCellStyle();
            Font bold = workbook.createFont();
            bold.setBold(true);
            headerStyle.setFont(bold);

            Row header = sheet.createRow(0);
            String[] titles = IMPORT_HEADER.split(",");
            for (int i = 0; i < titles.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(titles[i]);
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, 18 * 256);
            }
            Row sample = sheet.createRow(1);
            sample.createCell(0).setCellValue("student1");
            sample.createCell(1).setCellValue("CS101");
            sample.createCell(2).setCellValue("2025-2026-1");
            sample.createCell(3).setCellValue(86);

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), "模板生成失败，请重试");
        }
    }

    /**
     * 按扩展名 + 文件头识别格式后统一读成「行号 + 单元格」列表。
     *
     * <p>先看扩展名，是因为老师上传的文件常常没有正确的 MIME；再嗅探文件头（xlsx 是 ZIP，
     * xls 是 OLE2），避免有人把 xlsx 改名成 .csv 后导入失败却看不出原因。
     */
    private List<ImportLine> readRows(MultipartFile file) {
        byte[] bytes = readBytes(file);
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        boolean excelByName = name.endsWith(".xlsx") || name.endsWith(".xls");
        boolean excelByMagic = isZip(bytes) || isOle2(bytes);
        return excelByName || excelByMagic ? parseExcel(bytes) : parseCsv(bytes);
    }

    private List<ImportLine> parseCsv(byte[] bytes) {
        String content = decodeText(bytes);
        String[] lines = content.split("\\r?\\n", -1);
        List<ImportLine> rows = new ArrayList<>(lines.length);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i] == null || lines[i].isBlank()) {
                continue;
            }
            rows.add(new ImportLine(i + 1, parseCsvLine(lines[i])));
        }
        return rows;
    }

    private List<ImportLine> parseExcel(byte[] bytes) {
        List<ImportLine> rows = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "Excel 里没有工作表");
            }
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            for (Row row : sheet) {
                if (row == null) {
                    continue;
                }
                List<String> cells = new ArrayList<>(IMPORT_COLUMNS);
                for (int i = 0; i < IMPORT_COLUMNS; i++) {
                    cells.add(cellText(row.getCell(i, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL), formatter));
                }
                // Excel 的行号从 0 开始，报错时用文件里看到的行号更直观
                rows.add(new ImportLine(row.getRowNum() + 1, cells));
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "Excel 解析失败，请确认文件未加密且为 .xlsx / .xls 格式");
        }
        return rows;
    }

    /**
     * 单元格转文本。数字必须按「原值」输出：学号 2021001 若按浮点渲染会变成 2021001.0 或科学计数法。
     */
    private String cellText(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        if (type == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().toLocalDate().toString();
            }
            return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        if (type == CellType.BOOLEAN) {
            return String.valueOf(cell.getBooleanCellValue());
        }
        return formatter.formatCellValue(cell).trim();
    }

    private boolean isBlankRow(List<String> cells) {
        for (String cell : cells) {
            if (cell != null && !cell.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private boolean isZip(byte[] bytes) {
        return bytes.length >= 4 && (bytes[0] & 0xFF) == 0x50 && (bytes[1] & 0xFF) == 0x4B
                && (bytes[2] & 0xFF) == 0x03 && (bytes[3] & 0xFF) == 0x04;
    }

    private boolean isOle2(byte[] bytes) {
        return bytes.length >= 4 && (bytes[0] & 0xFF) == 0xD0 && (bytes[1] & 0xFF) == 0xCF
                && (bytes[2] & 0xFF) == 0x11 && (bytes[3] & 0xFF) == 0xE0;
    }

    /** 一行解析结果：lineNo 是用户在文件里看到的行号，用于错误提示。 */
    private record ImportLine(int lineNo, List<String> cells) {
    }

    /**
     * 导入单行，返回 true 表示新增、false 表示更新已有成绩。
     */
    private boolean importRow(List<String> cells, String role, Long userId) {
        if (cells.size() < 4) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "列数不足，应为 " + IMPORT_HEADER);
        }
        String username = cells.get(0);
        String courseCode = cells.get(1);
        if (username.isBlank() || courseCode.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "学号与课程编号不能为空");
        }
        String term = normalizeTerm(cells.get(2));
        if (term.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "学期不能为空，例如 2025-2026-1");
        }
        BigDecimal score = parseScore(cells.get(3));

        User student = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username)
                .last("LIMIT 1"));
        if (student == null || !"student".equals(student.getRole())) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "学号「" + username + "」不存在或不是学生");
        }
        // 同一课程编号可能跨学期开多次，必须按「编号 + 学期」定位那一条课程记录
        LambdaQueryWrapper<Course> courseQuery = new LambdaQueryWrapper<Course>()
                .eq(Course::getCourseCode, courseCode);
        termSupport.applyScope(courseQuery, term);
        Course course = courseMapper.selectOne(courseQuery.last("LIMIT 1"));
        if (course == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    notFoundCourseMessage(courseCode, term));
        }
        requireCourseAccess(course, role, userId);

        CourseGrade existing = courseGradeMapper.selectOne(new LambdaQueryWrapper<CourseGrade>()
                .eq(CourseGrade::getStudentId, student.getId())
                .eq(CourseGrade::getCourseId, course.getId())
                .eq(CourseGrade::getTerm, term)
                .last("LIMIT 1"));
        if (existing != null) {
            // 导入按「有则更新」处理，方便期中成绩反复覆盖
            courseGradeMapper.update(null, new LambdaUpdateWrapper<CourseGrade>()
                    .eq(CourseGrade::getId, existing.getId())
                    .set(CourseGrade::getScore, score));
            return false;
        }
        CourseGrade grade = new CourseGrade();
        grade.setStudentId(student.getId());
        grade.setCourseId(course.getId());
        grade.setTerm(term);
        grade.setScore(score);
        courseGradeMapper.insert(grade);
        return true;
    }

    /**
     * 课程找不到时的提示：如果这门课在别的学期开过，直接告诉老师真实学期，
     * 比只回一句「课程编号不存在」省一轮排查。
     */
    private String notFoundCourseMessage(String courseCode, String term) {
        List<Course> sameCode = courseMapper.selectList(new LambdaQueryWrapper<Course>()
                .select(Course::getTerm)
                .eq(Course::getCourseCode, courseCode));
        if (sameCode.isEmpty()) {
            return "课程编号「" + courseCode + "」不存在";
        }
        String terms = sameCode.stream()
                .map(Course::getTerm)
                .filter(StringUtils::hasText)
                .distinct()
                .sorted()
                .collect(java.util.stream.Collectors.joining("、"));
        return "课程编号「" + courseCode + "」在 " + term + " 学期未开课"
                + (terms.isEmpty() ? "" : "（该课程开设于：" + terms + "）");
    }

    /** 去掉多余的 0：86.0 显示成 86，86.50 显示成 86.5 */
    private String plain(BigDecimal value) {
        return value == null ? "-" : value.stripTrailingZeros().toPlainString();
    }

    private BigDecimal parseScore(String text) {
        if (text == null || text.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "成绩不能为空");
        }
        BigDecimal score;
        try {
            score = new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "成绩「" + text + "」不是数字");
        }
        if (score.compareTo(BigDecimal.ZERO) < 0 || score.compareTo(new BigDecimal("100")) > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "成绩必须在 0~100 之间");
        }
        return score;
    }

    private GradeView toView(GradeRow row) {
        return new GradeView(row.getId(), row.getStudentId(), row.getStudentUsername(),
                row.getStudentName(), row.getCourseId(), row.getCourseCode(), row.getCourseName(),
                row.getCredit(), row.getTerm(), row.getScore(), passed(row.getScore()),
                row.getCreatedAt(), null);
    }

    private boolean passed(BigDecimal score) {
        BigDecimal passingScore = selectionProperties.getPassingScore();
        return score != null && passingScore != null && score.compareTo(passingScore) >= 0;
    }

    private CourseGrade requireGrade(Long id) {
        CourseGrade grade = courseGradeMapper.selectById(id);
        if (grade == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "成绩记录不存在");
        }
        return grade;
    }

    private User validateStudent(Long studentId) {
        User student = userMapper.selectById(studentId);
        if (student == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "学生不存在");
        }
        if (!"student".equals(student.getRole())) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "只能给角色为学生的账号录入成绩");
        }
        return student;
    }

    private Course validateCourse(Long courseId) {
        // Course 有 @TableLogic，selectById 会自动过滤已软删除的课程
        Course course = courseMapper.selectById(courseId);
        if (course == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "课程不存在或已被删除");
        }
        return course;
    }

    /**
     * 管理员不限；教师只能操作自己授课课程的成绩。教师归属按 course.teacher_id 判定，
     * 未绑定账号的老数据（teacher_id 为空）只有管理员能录，避免按姓名猜错人。
     */
    private void requireCourseAccess(Course course, String role, Long userId) {
        if ("admin".equals(role)) {
            return;
        }
        if ("teacher".equals(role) && course != null && Objects.equals(course.getTeacherId(), userId)) {
            return;
        }
        throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "只能操作自己授课课程的成绩");
    }

    /**
     * 教师数据隔离：教师的成绩列表只看自己授课的课程；管理员与其他人返回 null（不限制）。
     */
    private Long teacherScope(String role, Long userId) {
        return "teacher".equals(role) ? userId : null;
    }

    private void ensureNoDuplicate(Long studentId, Long courseId, String term, Long excludeId) {
        LambdaQueryWrapper<CourseGrade> query = new LambdaQueryWrapper<CourseGrade>()
                .eq(CourseGrade::getStudentId, studentId)
                .eq(CourseGrade::getCourseId, courseId)
                .eq(CourseGrade::getTerm, term);
        if (excludeId != null) {
            query.ne(CourseGrade::getId, excludeId);
        }
        Long count = courseGradeMapper.selectCount(query);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "该学生这个学期已有这门课的成绩，请直接修改");
        }
    }

    /**
     * 学期允许不填：库里用空串而不是 NULL，唯一键才能约束住「未标注学期」的重复录入。
     */
    /**
     * 成绩所属学期：请求里没传就跟着课程走（一门课属于哪个学期，成绩默认就落在哪个学期），
     * 课程连学期都没标（老数据）时兜底到当前学期。
     */
    private String resolveTerm(String requested, Course course) {
        String term = normalizeTerm(requested);
        if (!term.isEmpty()) {
            return term;
        }
        String courseTerm = course.getTerm();
        return courseTerm == null || courseTerm.isBlank() ? termSupport.current() : courseTerm.trim();
    }

    private String normalizeTerm(String term) {
        return term == null ? "" : term.trim();
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private boolean isHeader(List<String> cells) {
        if (cells.isEmpty()) {
            return false;
        }
        String first = cells.get(0).trim();
        return first.contains("学号") || "username".equalsIgnoreCase(first)
                || "studentusername".equalsIgnoreCase(first);
    }

    private void addError(List<GradeImportError> errors, int line, String message) {
        if (errors.size() < MAX_IMPORT_ERRORS) {
            errors.add(new GradeImportError(line, message));
        }
    }

    /**
     * 读文件字节，顺带挡住过大的上传（前端也校验，但不能只靠前端）。
     */
    private byte[] readBytes(MultipartFile file) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "文件读取失败，请重试");
        }
        if (bytes.length == 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "文件内容为空");
        }
        if (bytes.length > MAX_IMPORT_BYTES) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "文件不能超过 2MB");
        }
        return bytes;
    }

    /**
     * 文本解码：优先 UTF-8，出现替换字符时回退 GBK（Excel 导出的中文 CSV 常见编码）。
     */
    private String decodeText(byte[] bytes) {
        int offset = 0;
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF) {
            offset = 3;
        }
        String utf8 = new String(bytes, offset, bytes.length - offset, StandardCharsets.UTF_8);
        if (utf8.indexOf('\uFFFD') < 0) {
            return utf8;
        }
        try {
            return new String(bytes, Charset.forName("GBK"));
        } catch (Exception ignored) {
            return utf8;
        }
    }

    /**
     * 极简 CSV 行解析：支持双引号包裹与 "" 转义，足够覆盖成绩单场景。
     */
    private List<String> parseCsvLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
                inQuotes = true;
            } else if (ch == ',') {
                cells.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        cells.add(current.toString().trim());
        return cells;
    }

    private String csvCell(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
