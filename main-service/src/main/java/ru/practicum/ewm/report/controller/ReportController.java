package ru.practicum.ewm.report.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ru.practicum.ewm.report.service.ReportService;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/admin/reports")
@RequiredArgsConstructor
public class ReportController {
    private static final String DOCX_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private final ReportService reportService;

    @GetMapping("/{type}")
    public ResponseEntity<byte[]> report(
            @PathVariable String type,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime rangeStart,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime rangeEnd) {
        byte[] body = reportService.report(type, rangeStart, rangeEnd);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, DOCX_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + type + "-report.docx")
                .body(body);
    }
}
