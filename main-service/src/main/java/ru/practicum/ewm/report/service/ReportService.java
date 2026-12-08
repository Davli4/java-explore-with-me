package ru.practicum.ewm.report.service;

import java.time.LocalDateTime;

public interface ReportService {
    byte[] report(String type, LocalDateTime rangeStart, LocalDateTime rangeEnd);
}
