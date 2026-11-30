package com.example.course.controller;

import com.example.course.common.BusinessException;
import com.example.course.common.Result;
import com.example.course.common.ResultCode;
import com.example.course.dto.GradeSummary;
import com.example.course.dto.GradeView;
import com.example.course.service.GradeService;
import com.example.course.support.FileResponses;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学生端成绩查询（只读）。
 */
@Tag(name = "我的成绩", description = "学生查看自己的成绩")
@RestController
@RequestMapping("/grades")
@RequiredArgsConstructor
public class GradeController {

    private final GradeService gradeService;

    @GetMapping("/my")
    public Result<List<GradeView>> myGrades(@RequestAttribute("userId") Long userId,
                                            @RequestAttribute("role") String role,
                                            @RequestParam(required = false) String term) {
        requireStudent(role);
        return Result.ok(gradeService.listByStudent(userId, term));
    }

    /**
     * 成绩汇总（按课程编号去重）。
     *
     * <p>单独一个接口而不是塞进 /grades/my：前端筛选学期时只需要列表，
     * 而汇总要跑一次全量聚合，两条数据生命周期不同，合在一起会让简单列表变慢。
     */
    @GetMapping("/my/summary")
    public Result<GradeSummary> mySummary(@RequestAttribute("userId") Long userId,
                                          @RequestAttribute("role") String role,
                                          @RequestParam(required = false) String term) {
        requireStudent(role);
        return Result.ok(gradeService.getStudentSummary(userId, term));
    }

    /**
     * 导出自己的成绩单（CSV）。
     *
     * <p>只导出当前登录学生本人的数据，接口不接受任何学生 id 参数 —— 学生之间不能互相导成绩。
     */
    @GetMapping("/my/export")
    public ResponseEntity<byte[]> exportMyGrades(@RequestAttribute("userId") Long userId,
                                                 @RequestAttribute("role") String role) {
        requireStudent(role);
        return FileResponses.csv(gradeService.exportStudentCsv(userId), "my-grades.csv");
    }

    private void requireStudent(String role) {
        if (!"student".equals(role)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅学生可查看自己的成绩");
        }
    }
}
