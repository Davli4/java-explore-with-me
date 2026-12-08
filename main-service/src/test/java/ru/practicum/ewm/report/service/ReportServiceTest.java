package ru.practicum.ewm.report.service;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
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

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ContextConfiguration(classes = ru.practicum.ewm.testsupport.JpaTestConfig.class)
@Import(ReportServiceImpl.class)
class ReportServiceTest {
    @Autowired
    private ReportService service;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RequestRepository requestRepository;

    @BeforeEach
    void setUp() {
        User user = userRepository.save(User.builder().name("Анна").email("anna@mail.by").build());
        Category category = categoryRepository.save(Category.builder().name("Квизы").build());
        Event event = eventRepository.save(Event.builder()
                .title("Квиз по истории").annotation("Интеллектуальная игра для всех.")
                .description("Шесть раундов вопросов об истории Минска.")
                .category(category).initiator(user)
                .eventDate(LocalDateTime.now().plusDays(3)).createdOn(LocalDateTime.now())
                .location(Location.builder().lat(53.9f).lon(27.5f).build())
                .paid(false).participantLimit(10).confirmedRequests(4)
                .requestModeration(true).state(EventState.PUBLISHED).views(12L).build());
        requestRepository.save(Request.builder()
                .event(event).requester(user).status(RequestStatus.CONFIRMED).created(LocalDateTime.now()).build());
    }

    private XWPFDocument open(byte[] bytes) throws Exception {
        return new XWPFDocument(new ByteArrayInputStream(bytes));
    }

    private String text(XWPFDocument doc) {
        return doc.getParagraphs().stream().map(p -> p.getText()).collect(Collectors.joining("\n"));
    }

    @Test
    void eventsReportContainsTitleTableAndTotals() throws Exception {
        byte[] bytes = service.report("events", null, null);
        assertTrue(bytes.length > 0);

        XWPFDocument doc = open(bytes);
        assertTrue(text(doc).contains("Отчёт по событиям"));
        assertTrue(text(doc).contains("Итоговые показатели"));
        assertTrue(text(doc).contains("Всего событий: 1"));
        assertEquals(1, doc.getTables().size());
        assertEquals(2, doc.getTables().get(0).getRows().size());
        assertTrue(doc.getTables().get(0).getRow(1).getCell(1).getText().contains("Квиз по истории"));
        doc.close();
    }

    @Test
    void eventsReportRespectsPeriod() throws Exception {
        XWPFDocument doc = open(service.report("events",
                LocalDateTime.now().plusDays(10), LocalDateTime.now().plusDays(20)));
        assertTrue(text(doc).contains("Нет данных за выбранный период"));
        doc.close();
    }

    @Test
    void usersParticipationAndCategoriesReportsAreValidDocx() throws Exception {
        for (String type : new String[]{"users", "participation", "categories"}) {
            XWPFDocument doc = open(service.report(type, null, null));
            assertFalse(doc.getTables().isEmpty(), type);
            assertTrue(text(doc).contains("Итоговые показатели"), type);
            doc.close();
        }
    }

    @Test
    void unknownTypeIsRejected() {
        assertThrows(BadRequestException.class, () -> service.report("unknown", null, null));
    }

    @Test
    void invertedPeriodIsRejected() {
        assertThrows(BadRequestException.class,
                () -> service.report("events", LocalDateTime.now(), LocalDateTime.now().minusDays(1)));
    }
}
