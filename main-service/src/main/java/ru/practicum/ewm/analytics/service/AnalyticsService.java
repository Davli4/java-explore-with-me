package ru.practicum.ewm.analytics.service;

import ru.practicum.ewm.analytics.dto.AnalyticsDto;

import java.time.LocalDateTime;

public interface AnalyticsService {
    AnalyticsDto analytics(LocalDateTime rangeStart, LocalDateTime rangeEnd);
}
