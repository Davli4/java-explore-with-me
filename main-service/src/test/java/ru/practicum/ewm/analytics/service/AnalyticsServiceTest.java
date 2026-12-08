package ru.practicum.ewm.analytics.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import ru.practicum.ewm.analytics.dto.AnalyticsDto;
import ru.practicum.ewm.category.model.Category;
import ru.practicum.ewm.category.repository.CategoryRepository;
import ru.practicum.ewm.event.model.Event;
import ru.practicum.ewm.event.model.EventState;
import ru.practicum.ewm.event.model.Location;
import ru.practicum.ewm.event.repository.EventRepository;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.request.model.Request;
import ru.practicum.ewm.request.model.RequestStatus;
import ru.practicum.ewm.request.repository.RequestRepository;
import ru.practicum.ewm.user.model.User;
import ru.practicum.ewm.user.repository.UserRepository;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ContextConfiguration(classes = ru.practicum.ewm.testsupport.JpaTestConfig.class)
@Import(AnalyticsServiceImpl.class)
class AnalyticsServiceTest {
    @Autowired
    private AnalyticsService service;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RequestRepository requestRepository;

    private User organizer;
    private User participant;

    @BeforeEach
    void setUp() {
        organizer = userRepository.save(User.builder().name("Организатор").email("org@mail.by").build());
        participant = userRepository.save(User.builder().name("Участник").email("part@mail.by").build());
        Category category = categoryRepository.save(Category.builder().name("Спорт").build());

        Event published = event(category, EventState.PUBLISHED, LocalDateTime.now().minusDays(2), 10, 5);
        event(category, EventState.PUBLISHED, LocalDateTime.now().minusDays(2), 0, 0);
        event(category, EventState.PENDING, LocalDateTime.now().minusDays(1), 0, 0);

        request(published, RequestStatus.CONFIRMED, LocalDateTime.now().minusDays(1));
        request(published, RequestStatus.CONFIRMED, LocalDateTime.now().minusDays(1));
        request(published, RequestStatus.PENDING, LocalDateTime.now().minusDays(2));
    }

    private Event event(Category category, EventState state, LocalDateTime createdOn, int limit, int confirmed) {
        return eventRepository.save(Event.builder()
                .title("Событие " + state + " " + createdOn.getNano())
                .annotation("Анонс события длиной более двадцати символов.")
                .description("Описание события длиной более двадцати символов.")
                .category(category).initiator(organizer)
                .eventDate(createdOn.plusDays(5)).createdOn(createdOn)
                .location(Location.builder().lat(53.9f).lon(27.5f).build())
                .paid(false).participantLimit(limit).confirmedRequests(confirmed)
                .requestModeration(true).state(state).views(7L).build());
    }

    private void request(Event event, RequestStatus status, LocalDateTime created) {
        requestRepository.save(Request.builder()
                .event(event).requester(participant).status(status).created(created).build());
    }

    @Test
    void computesTotalsAndPeriodMetrics() {
        AnalyticsDto dto = service.analytics(LocalDateTime.now().minusDays(7), LocalDateTime.now());

        assertEquals(2, dto.getTotals().get("users"));
        assertEquals(3, dto.getTotals().get("events"));
        assertEquals(3, dto.getTotals().get("requests"));
        assertEquals(3, dto.getEventsCreated());
        assertEquals(3, dto.getRequestsCreated());

        assertEquals(2, dto.getEventsByState().stream()
                .filter(n -> n.getName().equals("PUBLISHED")).findFirst().orElseThrow().getValue());
        assertEquals(1, dto.getEventsByState().stream()
                .filter(n -> n.getName().equals("PENDING")).findFirst().orElseThrow().getValue());
        assertEquals(3, dto.getEventsByCategory().get(0).getValue());
        assertEquals("Спорт", dto.getEventsByCategory().get(0).getName());
    }

    @Test
    void computesActivityAndAttendance() {
        AnalyticsDto dto = service.analytics(LocalDateTime.now().minusDays(7), LocalDateTime.now());

        assertEquals("Организатор", dto.getTopOrganizers().get(0).getName());
        assertEquals(3, dto.getTopOrganizers().get(0).getValue());
        assertEquals("Участник", dto.getTopParticipants().get(0).getName());
        assertEquals(3, dto.getTopParticipants().get(0).getValue());

        assertEquals(2, dto.getAttendance().getConfirmed());
        assertEquals(1, dto.getAttendance().getPending());
        assertEquals(0, dto.getAttendance().getRejected());
        assertEquals(50.0, dto.getAttendance().getAvgFillRate());

        assertFalse(dto.getPopularEvents().isEmpty());
        assertEquals(5, dto.getPopularEvents().get(0).getConfirmedRequests());
    }

    @Test
    void computesDailyDynamics() {
        AnalyticsDto dto = service.analytics(LocalDateTime.now().minusDays(7), LocalDateTime.now());

        assertEquals(2, dto.getDynamics().size());
        long eventsSum = dto.getDynamics().stream().mapToLong(AnalyticsDto.DynamicsPoint::getEvents).sum();
        long requestsSum = dto.getDynamics().stream().mapToLong(AnalyticsDto.DynamicsPoint::getRequests).sum();
        assertEquals(3, eventsSum);
        assertEquals(3, requestsSum);
    }

    @Test
    void periodFilterExcludesOldRecords() {
        AnalyticsDto dto = service.analytics(LocalDateTime.now().minusDays(1).minusHours(12), LocalDateTime.now());

        assertEquals(1, dto.getEventsCreated());
        assertEquals(2, dto.getRequestsCreated());
        assertEquals(3, dto.getTotals().get("events"));
    }

    @Test
    void emptyDatabaseProducesZeroMetrics() {
        requestRepository.deleteAll();
        eventRepository.deleteAll();

        AnalyticsDto dto = service.analytics(LocalDateTime.now().minusDays(7), LocalDateTime.now());

        assertEquals(0, dto.getEventsCreated());
        assertEquals(0, dto.getRequestsCreated());
        assertTrue(dto.getDynamics().isEmpty());
        assertTrue(dto.getPopularEvents().isEmpty());
        assertEquals(0, dto.getAttendance().getAvgFillRate());
    }

    @Test
    void rejectsInvertedPeriod() {
        assertThrows(BadRequestException.class,
                () -> service.analytics(LocalDateTime.now(), LocalDateTime.now().minusDays(1)));
    }
}
