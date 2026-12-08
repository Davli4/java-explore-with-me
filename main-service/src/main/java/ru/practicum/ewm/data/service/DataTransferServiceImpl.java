package ru.practicum.ewm.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.category.model.Category;
import ru.practicum.ewm.category.repository.CategoryRepository;
import ru.practicum.ewm.comment.model.Comment;
import ru.practicum.ewm.comment.repository.CommentRepository;
import ru.practicum.ewm.compilation.model.Compilation;
import ru.practicum.ewm.compilation.repository.CompilationRepository;
import ru.practicum.ewm.data.dto.ExportRequest;
import ru.practicum.ewm.data.dto.ImportResult;
import ru.practicum.ewm.data.dto.RecordRow;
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
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataTransferServiceImpl implements DataTransferService {
    public static final List<String> ENTITIES =
            List.of("users", "categories", "events", "requests", "comments", "compilations");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final EventRepository eventRepository;
    private final RequestRepository requestRepository;
    private final CommentRepository commentRepository;
    private final CompilationRepository compilationRepository;

    @Override
    @Transactional(readOnly = true)
    public List<RecordRow> records(String entity) {
        checkEntity(entity);
        switch (entity) {
            case "users":
                return userRepository.findAll().stream()
                        .map(u -> new RecordRow(u.getId(), u.getName() + " (" + u.getEmail() + ")"))
                        .collect(Collectors.toList());
            case "categories":
                return categoryRepository.findAll().stream()
                        .map(c -> new RecordRow(c.getId(), c.getName()))
                        .collect(Collectors.toList());
            case "events":
                return eventRepository.findAll().stream()
                        .map(e -> new RecordRow(e.getId(), e.getTitle() + " — " + e.getEventDate().format(DATE_FORMAT)))
                        .collect(Collectors.toList());
            case "requests":
                return requestRepository.findAll().stream()
                        .map(r -> new RecordRow(r.getId(),
                                "«" + r.getEvent().getTitle() + "» — " + r.getRequester().getName()))
                        .collect(Collectors.toList());
            case "comments":
                return commentRepository.findAll().stream()
                        .map(c -> new RecordRow(c.getId(), c.getAuthor().getName() + ": "
                                + (c.getText().length() > 60 ? c.getText().substring(0, 60) + "…" : c.getText())))
                        .collect(Collectors.toList());
            default:
                return compilationRepository.findAll().stream()
                        .map(c -> new RecordRow(c.getId(), c.getTitle()))
                        .collect(Collectors.toList());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> export(ExportRequest request) {
        for (String entity : request.getEntities()) {
            checkEntity(entity);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("format", "ewm-data");
        result.put("version", 1);
        result.put("exportedAt", LocalDateTime.now().format(DATE_FORMAT));

        for (String entity : ENTITIES) {
            if (!request.getEntities().contains(entity)) {
                continue;
            }
            Set<Long> ids = selectedIds(request, entity);
            List<Map<String, Object>> rows = exportEntity(entity).stream()
                    .filter(row -> ids.isEmpty() || ids.contains(row.get("id")))
                    .collect(Collectors.toList());
            result.put(entity, rows);
        }
        return result;
    }

    private Set<Long> selectedIds(ExportRequest request, String entity) {
        if (request.getIds() == null || request.getIds().get(entity) == null) {
            return Set.of();
        }
        return new HashSet<>(request.getIds().get(entity));
    }

    private List<Map<String, Object>> exportEntity(String entity) {
        List<Map<String, Object>> rows = new ArrayList<>();
        switch (entity) {
            case "users":
                for (User u : userRepository.findAll()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", u.getId());
                    row.put("name", u.getName());
                    row.put("email", u.getEmail());
                    rows.add(row);
                }
                break;
            case "categories":
                for (Category c : categoryRepository.findAll()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", c.getId());
                    row.put("name", c.getName());
                    rows.add(row);
                }
                break;
            case "events":
                for (Event e : eventRepository.findAll()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", e.getId());
                    row.put("title", e.getTitle());
                    row.put("annotation", e.getAnnotation());
                    row.put("description", e.getDescription());
                    row.put("categoryId", e.getCategory().getId());
                    row.put("initiatorId", e.getInitiator().getId());
                    row.put("eventDate", e.getEventDate().format(DATE_FORMAT));
                    row.put("location", Map.of("lat", e.getLocation().getLat(), "lon", e.getLocation().getLon()));
                    row.put("paid", e.getPaid());
                    row.put("participantLimit", e.getParticipantLimit());
                    row.put("requestModeration", e.getRequestModeration());
                    row.put("state", e.getState().name());
                    row.put("confirmedRequests", e.getConfirmedRequests());
                    row.put("views", e.getViews());
                    row.put("createdOn", e.getCreatedOn().format(DATE_FORMAT));
                    row.put("publishedOn", e.getPublishedOn() == null ? null : e.getPublishedOn().format(DATE_FORMAT));
                    rows.add(row);
                }
                break;
            case "requests":
                for (Request r : requestRepository.findAll()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", r.getId());
                    row.put("eventId", r.getEvent().getId());
                    row.put("requesterId", r.getRequester().getId());
                    row.put("status", r.getStatus().name());
                    row.put("created", r.getCreated().format(DATE_FORMAT));
                    rows.add(row);
                }
                break;
            case "comments":
                for (Comment c : commentRepository.findAll()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", c.getId());
                    row.put("eventId", c.getEvent().getId());
                    row.put("authorId", c.getAuthor().getId());
                    row.put("text", c.getText());
                    row.put("createdOn", c.getCreatedOn().format(DATE_FORMAT));
                    row.put("updatedOn", c.getUpdatedOn() == null ? null : c.getUpdatedOn().format(DATE_FORMAT));
                    rows.add(row);
                }
                break;
            default:
                for (Compilation c : compilationRepository.findAll()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", c.getId());
                    row.put("title", c.getTitle());
                    row.put("pinned", c.getPinned());
                    row.put("eventIds", c.getEvents().stream().map(Event::getId).collect(Collectors.toList()));
                    rows.add(row);
                }
        }
        return rows;
    }

    @Override
    @Transactional
    public ImportResult importData(JsonNode root) {
        List<String> errors = new ArrayList<>();
        if (root == null || !root.isObject()) {
            throw new BadRequestException("Ожидается JSON-объект с данными экспорта");
        }
        if (!"ewm-data".equals(root.path("format").asText()) || root.path("version").asInt(-1) != 1) {
            throw new BadRequestException("Неизвестный формат файла: ожидается export «ewm-data» версии 1");
        }
        for (Iterator<String> it = root.fieldNames(); it.hasNext(); ) {
            String key = it.next();
            if (!List.of("format", "version", "exportedAt").contains(key) && !ENTITIES.contains(key)) {
                errors.add("Неизвестный раздел данных: " + key);
            }
        }
        for (String entity : ENTITIES) {
            if (root.has(entity) && !root.get(entity).isArray()) {
                errors.add(entity + ": ожидается массив записей");
            }
        }

        checkFileDuplicates(root, "users", "email", errors);
        checkFileDuplicates(root, "categories", "name", errors);
        for (String entity : ENTITIES) {
            if (!root.has(entity) || !root.get(entity).isArray()) {
                continue;
            }
            Set<Long> ids = new HashSet<>();
            JsonNode array = root.get(entity);
            for (int i = 0; i < array.size(); i++) {
                JsonNode node = array.get(i);
                String path = entity + "[" + i + "]";
                if (!node.isObject()) {
                    errors.add(path + ": ожидается объект записи");
                    continue;
                }
                Long id = reqId(node, "id", path, errors);
                if (id != null && !ids.add(id)) {
                    errors.add(path + ".id: дубликат id " + id + " внутри файла");
                }
                validateRecord(entity, node, path, root, errors);
            }
        }
        if (!errors.isEmpty()) {
            throw new BadRequestException(String.join("\n", errors));
        }

        Map<String, Integer> imported = new LinkedHashMap<>();
        Map<String, Integer> skipped = new LinkedHashMap<>();
        Map<Long, User> users = new HashMap<>();
        Map<Long, Category> categories = new HashMap<>();
        Map<Long, Event> events = new HashMap<>();

        Set<String> seenEmails = new HashSet<>();
        for (JsonNode node : array(root, "users")) {
            String email = node.get("email").asText();
            if (!seenEmails.add(email)) {
                continue;
            }
            Optional<User> existing = userRepository.findByEmail(email);
            if (existing.isPresent()) {
                users.put(node.get("id").asLong(), existing.get());
                skipped.merge("users", 1, Integer::sum);
            } else {
                User saved = userRepository.save(User.builder()
                        .name(node.get("name").asText())
                        .email(email)
                        .build());
                users.put(node.get("id").asLong(), saved);
                imported.merge("users", 1, Integer::sum);
            }
        }

        Set<String> seenCategories = new HashSet<>();
        for (JsonNode node : array(root, "categories")) {
            String name = node.get("name").asText();
            if (!seenCategories.add(name)) {
                continue;
            }
            Optional<Category> existing = categoryRepository.findByName(name);
            if (existing.isPresent()) {
                categories.put(node.get("id").asLong(), existing.get());
                skipped.merge("categories", 1, Integer::sum);
            } else {
                Category saved = categoryRepository.save(Category.builder().name(name).build());
                categories.put(node.get("id").asLong(), saved);
                imported.merge("categories", 1, Integer::sum);
            }
        }

        Map<String, Event> eventIndex = eventRepository.findAll().stream()
                .collect(Collectors.toMap(e -> e.getTitle() + "|" + e.getEventDate() + "|" + e.getInitiator().getId(),
                        e -> e, (a, b) -> a));
        for (JsonNode node : array(root, "events")) {
            Category category = resolveRef(node.get("categoryId").asLong(), "categories", root, categories,
                    categoryRepository);
            User initiator = resolveRef(node.get("initiatorId").asLong(), "users", root, users, userRepository);
            LocalDateTime eventDate = parseDate(node.get("eventDate").asText());
            String key = node.get("title").asText() + "|" + eventDate + "|" + initiator.getId();
            Event existing = eventIndex.get(key);
            if (existing != null) {
                events.put(node.get("id").asLong(), existing);
                skipped.merge("events", 1, Integer::sum);
                continue;
            }
            JsonNode loc = node.get("location");
            Event saved = eventRepository.save(Event.builder()
                    .title(node.get("title").asText())
                    .annotation(node.get("annotation").asText())
                    .description(node.get("description").asText())
                    .category(category)
                    .initiator(initiator)
                    .eventDate(eventDate)
                    .location(Location.builder()
                            .lat((float) loc.get("lat").asDouble())
                            .lon((float) loc.get("lon").asDouble())
                            .build())
                    .paid(node.get("paid").asBoolean())
                    .participantLimit(node.get("participantLimit").asInt())
                    .requestModeration(node.get("requestModeration").asBoolean())
                    .state(EventState.valueOf(node.get("state").asText()))
                    .confirmedRequests(node.path("confirmedRequests").asInt(0))
                    .views(node.path("views").asLong(0))
                    .createdOn(node.hasNonNull("createdOn") ? parseDate(node.get("createdOn").asText()) : LocalDateTime.now())
                    .publishedOn(node.hasNonNull("publishedOn") ? parseDate(node.get("publishedOn").asText()) : null)
                    .build());
            events.put(node.get("id").asLong(), saved);
            eventIndex.put(key, saved);
            imported.merge("events", 1, Integer::sum);
        }

        Set<String> requestKeys = requestRepository.findAll().stream()
                .map(r -> r.getEvent().getId() + "|" + r.getRequester().getId())
                .collect(Collectors.toSet());
        for (JsonNode node : array(root, "requests")) {
            Event event = resolveRef(node.get("eventId").asLong(), "events", root, events, eventRepository);
            User requester = resolveRef(node.get("requesterId").asLong(), "users", root, users, userRepository);
            if (!requestKeys.add(event.getId() + "|" + requester.getId())) {
                skipped.merge("requests", 1, Integer::sum);
                continue;
            }
            requestRepository.save(Request.builder()
                    .event(event)
                    .requester(requester)
                    .status(RequestStatus.valueOf(node.get("status").asText()))
                    .created(node.hasNonNull("created") ? parseDate(node.get("created").asText()) : LocalDateTime.now())
                    .build());
            imported.merge("requests", 1, Integer::sum);
        }

        Set<String> commentKeys = commentRepository.findAll().stream()
                .map(c -> c.getEvent().getId() + "|" + c.getAuthor().getId() + "|" + c.getText())
                .collect(Collectors.toSet());
        for (JsonNode node : array(root, "comments")) {
            Event event = resolveRef(node.get("eventId").asLong(), "events", root, events, eventRepository);
            User author = resolveRef(node.get("authorId").asLong(), "users", root, users, userRepository);
            String text = node.get("text").asText();
            if (!commentKeys.add(event.getId() + "|" + author.getId() + "|" + text)) {
                skipped.merge("comments", 1, Integer::sum);
                continue;
            }
            commentRepository.save(Comment.builder()
                    .event(event)
                    .author(author)
                    .text(text)
                    .createdOn(node.hasNonNull("createdOn") ? parseDate(node.get("createdOn").asText()) : LocalDateTime.now())
                    .updatedOn(node.hasNonNull("updatedOn") ? parseDate(node.get("updatedOn").asText()) : null)
                    .build());
            imported.merge("comments", 1, Integer::sum);
        }

        Set<String> compilationTitles = compilationRepository.findAll().stream()
                .map(Compilation::getTitle)
                .collect(Collectors.toSet());
        for (JsonNode node : array(root, "compilations")) {
            String title = node.get("title").asText();
            if (!compilationTitles.add(title)) {
                skipped.merge("compilations", 1, Integer::sum);
                continue;
            }
            List<Event> eventList = new ArrayList<>();
            for (JsonNode ref : node.path("eventIds")) {
                eventList.add(resolveRef(ref.asLong(), "events", root, events, eventRepository));
            }
            compilationRepository.save(Compilation.builder()
                    .title(title)
                    .pinned(node.get("pinned").asBoolean())
                    .events(eventList)
                    .build());
            imported.merge("compilations", 1, Integer::sum);
        }

        log.info("Импорт данных завершён: imported={}, skipped={}", imported, skipped);
        return new ImportResult(imported, skipped);
    }

    private void validateRecord(String entity, JsonNode node, String path, JsonNode root, List<String> errors) {
        switch (entity) {
            case "users":
                reqText(node, "name", 2, 250, path, errors);
                reqText(node, "email", 6, 254, path, errors);
                if (node.hasNonNull("email") && !node.get("email").asText().contains("@")) {
                    errors.add(path + ".email: некорректный email");
                }
                break;
            case "categories":
                reqText(node, "name", 1, 50, path, errors);
                break;
            case "events":
                reqText(node, "title", 3, 120, path, errors);
                reqText(node, "annotation", 20, 2000, path, errors);
                reqText(node, "description", 20, 7000, path, errors);
                reqDate(node, "eventDate", path, errors);
                reqRef(node, "categoryId", "categories", path, root, errors);
                reqRef(node, "initiatorId", "users", path, root, errors);
                reqBool(node, "paid", path, errors);
                reqBool(node, "requestModeration", path, errors);
                reqInt(node, "participantLimit", 0, path, errors);
                reqEnum(node, "state", EventState.values(), path, errors);
                optInt(node, "confirmedRequests", 0, path, errors);
                if (node.has("views") && (!node.get("views").isIntegralNumber() || node.get("views").asLong() < 0)) {
                    errors.add(path + ".views: ожидается целое число ≥ 0");
                }
                optDate(node, "createdOn", path, errors);
                optDate(node, "publishedOn", path, errors);
                JsonNode loc = node.get("location");
                if (loc == null || !loc.isObject() || !loc.hasNonNull("lat") || !loc.hasNonNull("lon")
                        || !loc.get("lat").isNumber() || !loc.get("lon").isNumber()) {
                    errors.add(path + ".location: ожидается объект с числовыми lat и lon");
                } else if (Math.abs(loc.get("lat").asDouble()) > 90 || Math.abs(loc.get("lon").asDouble()) > 180) {
                    errors.add(path + ".location: координаты вне допустимого диапазона");
                }
                break;
            case "requests":
                reqRef(node, "eventId", "events", path, root, errors);
                reqRef(node, "requesterId", "users", path, root, errors);
                reqEnum(node, "status", RequestStatus.values(), path, errors);
                optDate(node, "created", path, errors);
                break;
            case "comments":
                reqRef(node, "eventId", "events", path, root, errors);
                reqRef(node, "authorId", "users", path, root, errors);
                reqText(node, "text", 1, 2000, path, errors);
                optDate(node, "createdOn", path, errors);
                optDate(node, "updatedOn", path, errors);
                break;
            default:
                reqText(node, "title", 1, 50, path, errors);
                reqBool(node, "pinned", path, errors);
                if (node.has("eventIds")) {
                    if (!node.get("eventIds").isArray()) {
                        errors.add(path + ".eventIds: ожидается массив id событий");
                    } else {
                        for (JsonNode ref : node.get("eventIds")) {
                            if (!ref.isIntegralNumber() || !refExists(ref.asLong(), "events", root, eventRepository)) {
                                errors.add(path + ".eventIds: ссылка на несуществующее событие " + ref.asText());
                            }
                        }
                    }
                }
        }
    }

    private boolean refExists(long id, String target, JsonNode root,
                              org.springframework.data.jpa.repository.JpaRepository<?, Long> repository) {
        if (root.has(target) && root.get(target).isArray()) {
            for (JsonNode node : root.get(target)) {
                if (node.path("id").asLong() == id) {
                    return true;
                }
            }
            return false;
        }
        return repository.existsById(id);
    }

    @SuppressWarnings("unchecked")
    private <T> T resolveRef(long fileId, String target, JsonNode root, Map<Long, T> fileMap,
                             org.springframework.data.jpa.repository.JpaRepository<T, Long> repository) {
        if (root.has(target)) {
            return fileMap.get(fileId);
        }
        return repository.findById(fileId).orElseThrow();
    }

    private Iterable<JsonNode> array(JsonNode root, String entity) {
        return root.has(entity) && root.get(entity).isArray() ? root.get(entity) : List.of();
    }

    private LocalDateTime parseDate(String value) {
        return LocalDateTime.parse(value.replace('T', ' '), DATE_FORMAT);
    }

    private Long reqId(JsonNode node, String field, String path, List<String> errors) {
        JsonNode value = node.get(field);
        if (value == null || !value.isIntegralNumber() || value.asLong() <= 0) {
            errors.add(path + "." + field + ": ожидается положительный целый id");
            return null;
        }
        return value.asLong();
    }

    private void reqText(JsonNode node, String field, int min, int max, String path, List<String> errors) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual()) {
            errors.add(path + "." + field + ": обязательное текстовое поле");
            return;
        }
        int length = value.asText().trim().length();
        if (length < min || length > max) {
            errors.add(path + "." + field + ": длина должна быть от " + min + " до " + max + " символов");
        }
    }

    private void reqBool(JsonNode node, String field, String path, List<String> errors) {
        JsonNode value = node.get(field);
        if (value == null || !value.isBoolean()) {
            errors.add(path + "." + field + ": ожидается true или false");
        }
    }

    private void reqInt(JsonNode node, String field, int min, String path, List<String> errors) {
        JsonNode value = node.get(field);
        if (value == null || !value.isIntegralNumber() || value.asInt() < min) {
            errors.add(path + "." + field + ": ожидается целое число ≥ " + min);
        }
    }

    private void optInt(JsonNode node, String field, int min, String path, List<String> errors) {
        if (node.has(field) && (!node.get(field).isIntegralNumber() || node.get(field).asInt() < min)) {
            errors.add(path + "." + field + ": ожидается целое число ≥ " + min);
        }
    }

    private void reqDate(JsonNode node, String field, String path, List<String> errors) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual()) {
            errors.add(path + "." + field + ": обязательная дата в формате yyyy-MM-dd HH:mm:ss");
            return;
        }
        try {
            parseDate(value.asText());
        } catch (Exception e) {
            errors.add(path + "." + field + ": ожидается дата в формате yyyy-MM-dd HH:mm:ss");
        }
    }

    private void optDate(JsonNode node, String field, String path, List<String> errors) {
        if (node.hasNonNull(field)) {
            reqDate(node, field, path, errors);
        }
    }

    private void reqEnum(JsonNode node, String field, Enum<?>[] allowed, String path, List<String> errors) {
        JsonNode value = node.get(field);
        Set<String> names = Arrays.stream(allowed).map(Enum::name).collect(Collectors.toSet());
        if (value == null || !value.isTextual() || !names.contains(value.asText())) {
            errors.add(path + "." + field + ": недопустимое значение"
                    + (value != null && value.isTextual() ? " «" + value.asText() + "»" : "")
                    + ", ожидается одно из: " + String.join(", ", names));
        }
    }

    private void checkFileDuplicates(JsonNode root, String entity, String field, List<String> errors) {
        if (!root.has(entity) || !root.get(entity).isArray()) {
            return;
        }
        Set<String> seen = new HashSet<>();
        JsonNode array = root.get(entity);
        for (int i = 0; i < array.size(); i++) {
            JsonNode value = array.get(i).get(field);
            if (value != null && value.isTextual() && !seen.add(value.asText())) {
                errors.add(entity + "[" + i + "]." + field + ": дубликат значения «" + value.asText() + "» внутри файла");
            }
        }
    }

    private void reqRef(JsonNode node, String field, String target, String path, JsonNode root, List<String> errors) {
        JsonNode value = node.get(field);
        if (value == null || !value.isIntegralNumber() || value.asLong() <= 0) {
            errors.add(path + "." + field + ": обязательная ссылка на запись «" + target + "»");
            return;
        }
        org.springframework.data.jpa.repository.JpaRepository<?, Long> repository = repositoryFor(target);
        if (!refExists(value.asLong(), target, root, repository)) {
            errors.add(path + "." + field + ": " + target + " с id=" + value.asLong()
                    + (root.has(target) ? " отсутствует в файле" : " не найден в базе"));
        }
    }

    private org.springframework.data.jpa.repository.JpaRepository<?, Long> repositoryFor(String entity) {
        switch (entity) {
            case "users": return userRepository;
            case "categories": return categoryRepository;
            case "events": return eventRepository;
            case "requests": return requestRepository;
            case "comments": return commentRepository;
            default: return compilationRepository;
        }
    }

    private void checkEntity(String entity) {
        if (!ENTITIES.contains(entity)) {
            throw new BadRequestException("Неизвестная сущность: " + entity + ". Доступны: " + String.join(", ", ENTITIES));
        }
    }
}
