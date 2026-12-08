package ru.practicum.ewm.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import ru.practicum.ewm.category.model.Category;
import ru.practicum.ewm.category.repository.CategoryRepository;
import ru.practicum.ewm.data.dto.ExportRequest;
import ru.practicum.ewm.data.dto.ImportResult;
import ru.practicum.ewm.event.model.Event;
import ru.practicum.ewm.event.model.EventState;
import ru.practicum.ewm.event.model.Location;
import ru.practicum.ewm.event.repository.EventRepository;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.request.repository.RequestRepository;
import ru.practicum.ewm.user.model.User;
import ru.practicum.ewm.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ContextConfiguration(classes = ru.practicum.ewm.testsupport.JpaTestConfig.class)
@Import(DataTransferServiceImpl.class)
class DataTransferServiceTest {
    @Autowired
    private DataTransferService service;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RequestRepository requestRepository;

    private final ObjectMapper mapper = new ObjectMapper();

    private static final String VALID_JSON = "{\"format\":\"ewm-data\",\"version\":1,"
            + "\"users\":[{\"id\":10,\"name\":\"Иван Петров\",\"email\":\"ivan@mail.by\"},"
            + "{\"id\":11,\"name\":\"Ольга Смирнова\",\"email\":\"olga@mail.by\"}],"
            + "\"categories\":[{\"id\":20,\"name\":\"Квизы\"}],"
            + "\"events\":[{\"id\":30,\"title\":\"Квиз по истории Минска\",\"annotation\":\"Интеллектуальная игра для всех желающих.\","
            + "\"description\":\"Шесть раундов вопросов об истории и архитектуре Минска. Команды до шести человек.\","
            + "\"categoryId\":20,\"initiatorId\":10,\"eventDate\":\"2026-12-20 19:00:00\","
            + "\"location\":{\"lat\":53.9,\"lon\":27.5},\"paid\":false,\"participantLimit\":10,"
            + "\"requestModeration\":true,\"state\":\"PUBLISHED\",\"confirmedRequests\":1,\"views\":5,"
            + "\"createdOn\":\"2026-12-01 10:00:00\"}],"
            + "\"requests\":[{\"id\":40,\"eventId\":30,\"requesterId\":11,\"status\":\"CONFIRMED\",\"created\":\"2026-12-02 10:00:00\"}],"
            + "\"comments\":[{\"id\":50,\"eventId\":30,\"authorId\":11,\"text\":\"Отличное событие\",\"createdOn\":\"2026-12-03 10:00:00\"}],"
            + "\"compilations\":[{\"id\":60,\"title\":\"Лучшее декабря\",\"pinned\":true,\"eventIds\":[30]}]}";

    private JsonNode json(String value) throws Exception {
        return mapper.readTree(value);
    }

    @Test
    void importCreatesRecordsAndRemapsReferences() throws Exception {
        ImportResult result = service.importData(json(VALID_JSON));

        assertEquals(2, result.getImported().get("users"));
        assertEquals(1, result.getImported().get("events"));
        assertEquals(1, result.getImported().get("requests"));
        assertEquals(1, result.getImported().get("comments"));
        assertEquals(1, result.getImported().get("compilations"));

        User ivan = userRepository.findByEmail("ivan@mail.by").orElseThrow();
        Event event = eventRepository.findAll().get(0);
        assertEquals("Квизы", event.getCategory().getName());
        assertEquals(ivan.getId(), event.getInitiator().getId());
        assertNotEquals(30L, event.getId());

        var request = requestRepository.findAll().get(0);
        assertEquals(event.getId(), request.getEvent().getId());
        assertEquals(userRepository.findByEmail("olga@mail.by").orElseThrow().getId(), request.getRequester().getId());
    }

    @Test
    void importSkipsDuplicates() throws Exception {
        service.importData(json(VALID_JSON));
        long usersBefore = userRepository.count();
        long eventsBefore = eventRepository.count();

        ImportResult second = service.importData(json(VALID_JSON));

        assertEquals(2, second.getSkipped().get("users"));
        assertEquals(1, second.getSkipped().get("events"));
        assertEquals(1, second.getSkipped().get("requests"));
        assertEquals(1, second.getSkipped().get("comments"));
        assertEquals(1, second.getSkipped().get("compilations"));
        assertEquals(usersBefore, userRepository.count());
        assertEquals(eventsBefore, eventRepository.count());
    }

    @Test
    void importRejectsInvalidRecordsWithoutSaving() throws Exception {
        String broken = VALID_JSON
                .replace("\"state\":\"PUBLISHED\"", "\"state\":\"WRONG_STATE\"")
                .replace("\"eventDate\":\"2026-12-20 19:00:00\"", "\"eventDate\":\"not-a-date\"")
                .replace("\"annotation\":\"Интеллектуальная игра для всех желающих.\"", "\"annotation\":\"короткое\"");

        BadRequestException e = assertThrows(BadRequestException.class, () -> service.importData(json(broken)));

        assertTrue(e.getMessage().contains("events[0].state"));
        assertTrue(e.getMessage().contains("events[0].eventDate"));
        assertTrue(e.getMessage().contains("events[0].annotation"));
        assertEquals(0, userRepository.count());
        assertEquals(0, eventRepository.count());
    }

    @Test
    void importRejectsBrokenReferences() throws Exception {
        String broken = VALID_JSON.replace("\"categoryId\":20", "\"categoryId\":999");

        BadRequestException e = assertThrows(BadRequestException.class, () -> service.importData(json(broken)));

        assertTrue(e.getMessage().contains("events[0].categoryId"));
        assertEquals(0, eventRepository.count());
    }

    @Test
    void importRejectsWrongFormat() throws Exception {
        assertThrows(BadRequestException.class, () -> service.importData(json("{\"foo\":1}")));
        assertThrows(BadRequestException.class, () -> service.importData(json("[]")));
    }

    @Test
    void exportContainsRelationsAndRespectsSelection() {
        User user = userRepository.save(User.builder().name("Пётр").email("petr@mail.by").build());
        Category category = categoryRepository.save(Category.builder().name("Спорт").build());
        Event event = eventRepository.save(Event.builder()
                .title("Пробежка").annotation("Утренняя пробежка в парке.").description("Бежим пять километров в спокойном темпе.")
                .category(category).initiator(user).eventDate(LocalDateTime.now().plusDays(3))
                .location(Location.builder().lat(53.9f).lon(27.5f).build())
                .paid(false).participantLimit(0).requestModeration(false)
                .state(EventState.PUBLISHED).confirmedRequests(0).views(0L)
                .createdOn(LocalDateTime.now()).build());

        Map<String, Object> all = service.export(new ExportRequest(
                List.of("users", "categories", "events"), null));
        assertEquals("ewm-data", all.get("format"));
        assertEquals(1, ((List<?>) all.get("users")).size());
        assertEquals(1, ((List<?>) all.get("events")).size());
        assertNull(all.get("requests"));

        Map<String, Object> selected = service.export(new ExportRequest(
                List.of("events"), Map.of("events", List.of(event.getId()))));
        List<?> rows = (List<?>) selected.get("events");
        assertEquals(1, rows.size());
        Map<?, ?> row = (Map<?, ?>) rows.get(0);
        assertEquals(category.getId(), row.get("categoryId"));
        assertEquals(user.getId(), row.get("initiatorId"));

        Map<String, Object> none = service.export(new ExportRequest(
                List.of("events"), Map.of("events", List.of(999999L))));
        assertEquals(0, ((List<?>) none.get("events")).size());
    }

    @Test
    void importResolvesReferencesAgainstDatabaseWhenEntityNotInFile() throws Exception {
        service.importData(json(VALID_JSON));
        Event existing = eventRepository.findAll().get(0);
        String onlyNewEvent = "{\"format\":\"ewm-data\",\"version\":1,"
                + "\"events\":[{\"id\":31,\"title\":\"Ещё один квиз по истории\",\"annotation\":\"Продолжение серии интеллектуальных игр.\","
                + "\"description\":\"Вторая игра цикла: новые вопросы и новые команды.\","
                + "\"categoryId\":" + existing.getCategory().getId()
                + ",\"initiatorId\":" + existing.getInitiator().getId()
                + ",\"eventDate\":\"2026-12-27 19:00:00\","
                + "\"location\":{\"lat\":53.9,\"lon\":27.5},\"paid\":false,\"participantLimit\":0,"
                + "\"requestModeration\":false,\"state\":\"PENDING\"}]}";

        ImportResult result = service.importData(json(onlyNewEvent));

        assertEquals(1, result.getImported().get("events"));
        assertEquals(2, eventRepository.count());
    }
}
