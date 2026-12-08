package ru.practicum.ewm.analytics.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.analytics.dto.AnalyticsDto;
import ru.practicum.ewm.analytics.dto.AnalyticsDto.Attendance;
import ru.practicum.ewm.analytics.dto.AnalyticsDto.DynamicsPoint;
import ru.practicum.ewm.analytics.dto.AnalyticsDto.NameValue;
import ru.practicum.ewm.analytics.dto.AnalyticsDto.PopularEvent;
import ru.practicum.ewm.category.repository.CategoryRepository;
import ru.practicum.ewm.comment.repository.CommentRepository;
import ru.practicum.ewm.compilation.repository.CompilationRepository;
import ru.practicum.ewm.event.model.Event;
import ru.practicum.ewm.event.model.EventState;
import ru.practicum.ewm.event.repository.EventRepository;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.request.model.RequestStatus;
import ru.practicum.ewm.request.repository.RequestRepository;
import ru.practicum.ewm.user.repository.UserRepository;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnalyticsServiceImpl implements AnalyticsService {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final EventRepository eventRepository;
    private final RequestRepository requestRepository;
    private final CommentRepository commentRepository;
    private final CompilationRepository compilationRepository;

    @Override
    @Transactional(readOnly = true)
    public AnalyticsDto analytics(LocalDateTime rangeStart, LocalDateTime rangeEnd) {
        LocalDateTime end = rangeEnd == null ? LocalDateTime.now() : rangeEnd;
        LocalDateTime start = rangeStart == null ? end.minusDays(30) : rangeStart;
        if (start.isAfter(end)) {
            throw new BadRequestException("rangeStart must be before rangeEnd");
        }

        Map<String, Long> totals = new LinkedHashMap<>();
        totals.put("users", userRepository.count());
        totals.put("events", eventRepository.count());
        totals.put("categories", categoryRepository.count());
        totals.put("compilations", compilationRepository.count());
        totals.put("requests", requestRepository.count());
        totals.put("comments", commentRepository.count());

        List<NameValue> eventsByState = nameValues(eventRepository.countGroupByState(start, end));
        List<NameValue> requestsByStatus = nameValues(requestRepository.countGroupByStatus(start, end));
        List<NameValue> eventsByCategory = nameValues(eventRepository.countGroupByCategory(start, end));
        List<NameValue> topOrganizers = nameValues(eventRepository.countGroupByInitiator(start, end)).stream()
                .limit(10).collect(Collectors.toList());
        List<NameValue> topParticipants = nameValues(requestRepository.countGroupByRequester(start, end)).stream()
                .limit(10).collect(Collectors.toList());

        List<PopularEvent> popularEvents = eventRepository
                .findTop10ByStateOrderByConfirmedRequestsDesc(EventState.PUBLISHED).stream()
                .map(e -> new PopularEvent(e.getId(), e.getTitle(), e.getConfirmedRequests(), e.getViews()))
                .collect(Collectors.toList());

        List<DynamicsPoint> dynamics = dynamics(start, end);

        Map<String, Long> statusCounts = requestsByStatus.stream()
                .collect(Collectors.toMap(NameValue::getName, NameValue::getValue));
        double avgFillRate = avgFillRate();
        Attendance attendance = new Attendance(
                statusCounts.getOrDefault(RequestStatus.CONFIRMED.name(), 0L),
                statusCounts.getOrDefault(RequestStatus.REJECTED.name(), 0L),
                statusCounts.getOrDefault(RequestStatus.PENDING.name(), 0L),
                statusCounts.getOrDefault(RequestStatus.CANCELED.name(), 0L),
                avgFillRate);

        return AnalyticsDto.builder()
                .totals(totals)
                .rangeStart(start.format(DATE_TIME))
                .rangeEnd(end.format(DATE_TIME))
                .eventsCreated(eventsByState.stream().mapToLong(NameValue::getValue).sum())
                .requestsCreated(requestsByStatus.stream().mapToLong(NameValue::getValue).sum())
                .eventsByState(eventsByState)
                .requestsByStatus(requestsByStatus)
                .eventsByCategory(eventsByCategory)
                .topOrganizers(topOrganizers)
                .topParticipants(topParticipants)
                .popularEvents(popularEvents)
                .dynamics(dynamics)
                .attendance(attendance)
                .build();
    }

    private List<NameValue> nameValues(List<Object[]> rows) {
        return rows.stream()
                .map(row -> new NameValue(String.valueOf(row[0]), ((Number) row[1]).longValue()))
                .collect(Collectors.toList());
    }

    private List<DynamicsPoint> dynamics(LocalDateTime start, LocalDateTime end) {
        Map<LocalDate, Long> eventsPerDay = perDay(eventRepository.countPerDay(start, end));
        Map<LocalDate, Long> requestsPerDay = perDay(requestRepository.countPerDay(start, end));

        Map<LocalDate, DynamicsPoint> merged = new TreeMap<>();
        for (Map.Entry<LocalDate, Long> entry : eventsPerDay.entrySet()) {
            merged.put(entry.getKey(), new DynamicsPoint(entry.getKey().toString(), entry.getValue(), 0));
        }
        for (Map.Entry<LocalDate, Long> entry : requestsPerDay.entrySet()) {
            DynamicsPoint point = merged.get(entry.getKey());
            merged.put(entry.getKey(), new DynamicsPoint(entry.getKey().toString(),
                    point == null ? 0 : point.getEvents(), entry.getValue()));
        }
        return new ArrayList<>(merged.values());
    }

    private Map<LocalDate, Long> perDay(List<Object[]> rows) {
        Map<LocalDate, Long> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            result.put(((Date) row[0]).toLocalDate(), ((Number) row[1]).longValue());
        }
        return result;
    }

    private double avgFillRate() {
        List<Event> limited = eventRepository.findAll().stream()
                .filter(e -> e.getState() == EventState.PUBLISHED && e.getParticipantLimit() > 0)
                .collect(Collectors.toList());
        if (limited.isEmpty()) {
            return 0;
        }
        double avg = limited.stream()
                .mapToDouble(e -> Math.min(1.0, (double) e.getConfirmedRequests() / e.getParticipantLimit()))
                .average().orElse(0);
        return Math.round(avg * 1000) / 10.0;
    }
}
