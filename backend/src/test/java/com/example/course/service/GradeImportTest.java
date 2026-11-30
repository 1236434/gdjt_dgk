package com.example.course.service;

import com.example.course.common.BusinessException;
import com.example.course.dto.CourseFormRequest;
import com.example.course.dto.GradeFormRequest;
import com.example.course.dto.GradeImportResult;
import com.example.course.dto.GradeView;
import com.example.course.dto.ScheduleForm;
import com.example.course.dto.UserFormRequest;
import com.example.course.entity.User;
import com.example.course.mapper.UserMapper;
import com.example.course.support.TestDatabaseSupport;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 成绩批量导入（CSV / Excel）与导出，以及教师只能操作自己课程成绩的归属校验。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class GradeImportTest {

    @Autowired
    private GradeService gradeService;

    @Autowired
    private UserAdminService userAdminService;

    @Autowired
    private AdminCourseService adminCourseService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private TestDatabaseSupport testDatabaseSupport;

    @Test
    void importShouldCreateThenUpdateAndReportBadRows() {
        String suffix = String.valueOf(System.currentTimeMillis());
        String username = "import_" + suffix;
        String code = "IMP_" + suffix;
        Long teacherId = teacherOneId();
        Long studentId = userAdminService.create(user(username, "student"));
        Long courseId = adminCourseService.create(course(code, "导入测试课", teacherId));

        try {
            String csv = "\uFEFF学号,课程编号,学期,成绩\r\n"
                    + username + "," + code + ",2025-2026-1,88\r\n"
                    + username + "," + code + ",2025-2026-1,abc\r\n";
            GradeImportResult first = gradeService.importGrades(file(csv), "admin", 1L);
            assertEquals(2, first.getTotal());
            assertEquals(1, first.getCreated());
            assertEquals(0, first.getUpdated());
            assertEquals(1, first.getFailed());
            assertEquals(3, first.getErrors().get(0).getLine(), "失败行号应是文件中的物理行号");
            assertTrue(first.getErrors().get(0).getMessage().contains("不是数字"),
                    first.getErrors().get(0).getMessage());

            // 同一学生 + 课程 + 学期再导入：更新而不是重复插入
            String updateCsv = "学号,课程编号,学期,成绩\r\n"
                    + username + "," + code + ",2025-2026-1,91\r\n";
            GradeImportResult second = gradeService.importGrades(file(updateCsv), "admin", 1L);
            assertEquals(1, second.getTotal());
            assertEquals(0, second.getCreated());
            assertEquals(1, second.getUpdated());
            assertEquals(0, second.getFailed());

            List<GradeView> grades = gradeService.listByStudent(studentId, null);
            assertEquals(1, grades.size(), "同一学期不应产生重复成绩");
            assertEquals(0, new BigDecimal("91").compareTo(grades.get(0).getScore()));
            assertTrue(grades.get(0).isPassed());
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(studentId);
        }
    }

    @Test
    void excelImportShouldHandleXlsxWithNumericStudentId() {
        String suffix = String.valueOf(System.currentTimeMillis());
        // 学号故意用纯数字：Excel 会把它存成数值，解析后必须原样还原，不能变成 2.021E7 或带 .0
        // 控制在 10 位以内——Excel 用双精度存数字，超过 15 位本身就会丢精度，这不是解析的问题
        String username = "20" + suffix.substring(suffix.length() - 8);
        String code = "XLS_" + suffix;
        Long studentId = userAdminService.create(user(username, "student"));
        Long courseId = adminCourseService.create(course(code, "Excel 导入课", teacherOneId()));

        try {
            MockMultipartFile excel = excel(
                    new String[]{"学号", "课程编号", "学期", "成绩"},
                    new Object[]{Long.valueOf(username), code, "2025-2026-1", 88.5},
                    new Object[]{Long.valueOf(username), code, "2025-2026-1", "abc"});

            GradeImportResult result = gradeService.importGrades(excel, "admin", 1L);
            assertEquals(2, result.getTotal());
            assertEquals(1, result.getCreated(), "数值型学号应能匹配到学生");
            assertEquals(1, result.getFailed());
            assertEquals(3, result.getErrors().get(0).getLine(), "失败行号应是 Excel 里的行号");
            assertTrue(result.getErrors().get(0).getMessage().contains("不是数字"),
                    result.getErrors().get(0).getMessage());

            List<GradeView> grades = gradeService.listByStudent(studentId, null);
            assertEquals(1, grades.size());
            assertEquals(0, new BigDecimal("88.5").compareTo(grades.get(0).getScore()));
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(studentId);
        }
    }

    @Test
    void excelTemplateShouldBeReadableWorkbook() throws Exception {
        byte[] bytes = gradeService.templateExcel();
        assertTrue(bytes.length > 0);
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Row header = workbook.getSheetAt(0).getRow(0);
            assertEquals("学号", header.getCell(0).getStringCellValue());
            assertEquals(4, header.getLastCellNum());
        }
    }

    @Test
    void teacherShouldOnlySeeAndEditOwnCourseGrades() {
        String suffix = String.valueOf(System.currentTimeMillis());
        Long teacherId = teacherOneId();
        Long studentId = userAdminService.create(user("scope_" + suffix, "student"));
        Long otherTeacherId = userAdminService.create(user("other_teacher_" + suffix, "teacher"));
        Long courseId = adminCourseService.create(course("OWN_" + suffix, "归属测试课", teacherId));

        try {
            GradeFormRequest grade = new GradeFormRequest();
            grade.setStudentId(studentId);
            grade.setCourseId(courseId);
            grade.setTerm("2025-2026-1");
            grade.setScore(new BigDecimal("80"));

            // 非授课教师：看不到、也录不了
            assertEquals(0, gradeService.list(null, null, null, "teacher", otherTeacherId, 1, 10).getTotal(),
                    "其他教师不应看到这门课的成绩");
            BusinessException forbidden = assertThrows(BusinessException.class,
                    () -> gradeService.create(grade, "teacher", otherTeacherId));
            assertEquals(403, forbidden.getCode());

            // 授课教师（teacher1，id=2）可以录入
            gradeService.create(grade, "teacher", teacherId);
            assertEquals(1, gradeService.list(null, "OWN_" + suffix, null, "teacher", teacherId, 1, 10).getTotal());
        } finally {
            testDatabaseSupport.purgeCourses(courseId);
            testDatabaseSupport.purgeUsers(studentId, otherTeacherId);
        }
    }

    @Test
    void exportShouldContainHeaderAndRows() {
        String csv = gradeService.exportCsv(null, null, null, "admin", 1L);
        assertTrue(csv.startsWith("\uFEFF学号,姓名,课程编号"), "导出应带 BOM 与表头");
        assertTrue(csv.contains("CS101"), "演示数据里的数据结构成绩应被导出");
    }

    private Long teacherOneId() {
        User teacher = userMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                .eq(User::getUsername, "teacher1"));
        return teacher == null ? 2L : teacher.getId();
    }

    private MockMultipartFile file(String content) {
        return new MockMultipartFile("file", "grades.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    /** 用 POI 现造一个 .xlsx，模拟老师从 Excel 里直接上传的文件 */
    private MockMultipartFile excel(String[] header, Object[]... rows) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("成绩");
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < header.length; i++) {
                headerRow.createCell(i).setCellValue(header[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) {
                    Object value = rows[r][c];
                    if (value instanceof Number number) {
                        row.createCell(c).setCellValue(number.doubleValue());
                    } else {
                        row.createCell(c).setCellValue(String.valueOf(value));
                    }
                }
            }
            workbook.write(out);
            return new MockMultipartFile("file", "grades.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("构造 Excel 测试文件失败", e);
        }
    }

    private UserFormRequest user(String username, String role) {
        UserFormRequest request = new UserFormRequest();
        request.setUsername(username);
        request.setName("导入测试用户");
        request.setRole(role);
        request.setDepartment("测试院系");
        request.setPassword("Test1234");
        return request;
    }

    private CourseFormRequest course(String code, String name, Long teacherId) {
        CourseFormRequest request = new CourseFormRequest();
        request.setCourseCode(code);
        request.setName(name);
        request.setTeacher("张老师");
        request.setTeacherId(teacherId);
        request.setDepartment("测试院系");
        request.setCredit(BigDecimal.ONE);
        request.setCapacity(10);
        request.setStatus(1);
        ScheduleForm schedule = new ScheduleForm();
        schedule.setDayOfWeek(7);
        schedule.setStartSection(1);
        schedule.setEndSection(2);
        schedule.setStartWeek(1);
        schedule.setEndWeek(16);
        schedule.setLocation("测试教室");
        request.setSchedules(List.of(schedule));
        return request;
    }
}
