package ru.practicum.ewm.analytics.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnalyticsDto {
    private Map<String, Long> totals;
    private String rangeStart;
    private String rangeEnd;
    private long eventsCreated;
    private long requestsCreated;
    private List<NameValue> eventsByState;
    private List<NameValue> requestsByStatus;
    private List<NameValue> eventsByCategory;
    private List<NameValue> topOrganizers;
    private List<NameValue> topParticipants;
    private List<PopularEvent> popularEvents;
    private List<DynamicsPoint> dynamics;
    private Attendance attendance;

    @Data
    @AllArgsConstructor
    public static class NameValue {
        private String name;
        private long value;
    }

    @Data
    @AllArgsConstructor
    public static class PopularEvent {
        private Long id;
        private String title;
        private int confirmedRequests;
        private long views;
    }

    @Data
    @AllArgsConstructor
    public static class DynamicsPoint {
        private String date;
        private long events;
        private long requests;
    }

    @Data
    @AllArgsConstructor
    public static class Attendance {
        private long confirmed;
        private long rejected;
        private long pending;
        private long canceled;
        private double avgFillRate;
    }
}
