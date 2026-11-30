package com.example.course.controller;

import com.example.course.common.Result;
import com.example.course.dto.TimetableItem;
import com.example.course.service.TimetableService;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "课表", description = "我的课表与 .ics 导出")
@RestController
@RequiredArgsConstructor
public class TimetableController {

    private final TimetableService timetableService;

    @GetMapping("/timetable/my")
    public Result<List<TimetableItem>> myTimetable(@RequestAttribute("userId") Long userId,
                                                   @RequestParam(required = false) String term) {
        return Result.ok(timetableService.getMyTimetable(userId, term));
    }

    @GetMapping("/credits/my")
    public Result<BigDecimal> myCredits(@RequestAttribute("userId") Long userId,
                                        @RequestParam(required = false) String term) {
        return Result.ok(timetableService.getMyCredits(userId, term));
    }

    /**
     * 导出课表为 .ics，可导入手机 / 电脑日历。
     */
    @GetMapping("/timetable/export")
    public ResponseEntity<byte[]> exportTimetable(@RequestAttribute("userId") Long userId,
                                                  @RequestParam(required = false) String term) {
        String ics = timetableService.exportIcs(userId, term);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("timetable.ics", StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(new MediaType("text", "calendar", StandardCharsets.UTF_8))
                .body(ics.getBytes(StandardCharsets.UTF_8));
    }
}
