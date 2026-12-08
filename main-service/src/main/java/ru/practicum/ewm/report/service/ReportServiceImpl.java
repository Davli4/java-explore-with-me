package ru.practicum.ewm.report.service;

import lombok.RequiredArgsConstructor;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblWidth;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.category.model.Category;
import ru.practicum.ewm.category.repository.CategoryRepository;
import ru.practicum.ewm.event.model.Event;
import ru.practicum.ewm.event.model.EventState;
import ru.practicum.ewm.event.repository.EventRepository;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.request.model.Request;
import ru.practicum.ewm.request.model.RequestStatus;
import ru.practicum.ewm.request.repository.RequestRepository;
import ru.practicum.ewm.user.model.User;
import ru.practicum.ewm.user.repository.UserRepository;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final Map<EventState, String> EVENT_STATE_LABELS = Map.of(
            EventState.PENDING, "На модерации",
            EventState.PUBLISHED, "Опубликовано",
            EventState.CANCELED, "Отменено");
    private static final Map<RequestStatus, String> REQUEST_STATUS_LABELS = Map.of(
            RequestStatus.PENDING, "Ожидает",
            RequestStatus.CONFIRMED, "Подтверждена",
            RequestStatus.REJECTED, "Отклонена",
            RequestStatus.CANCELED, "Отменена");

    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final RequestRepository requestRepository;
    private final CategoryRepository categoryRepository;

    @Override
    @Transactional(readOnly = true)
    public byte[] report(String type, LocalDateTime rangeStart, LocalDateTime rangeEnd) {
        if (rangeStart != null && rangeEnd != null && rangeStart.isAfter(rangeEnd)) {
            throw new BadRequestException("rangeStart must be before rangeEnd");
        }
        switch (type) {
            case "events": return eventsReport(rangeStart, rangeEnd);
            case "users": return usersReport();
            case "participation": return participationReport(rangeStart, rangeEnd);
            case "categories": return categoriesReport();
            default: throw new BadRequestException("Неизвестный тип отчёта: " + type
                    + ". Доступны: events, users, participation, categories");
        }
    }

    private byte[] eventsReport(LocalDateTime start, LocalDateTime end) {
        List<Event> events = eventRepository.findAll().stream()
                .filter(e -> inPeriod(e.getEventDate(), start, end))
                .sorted(Comparator.comparing(Event::getEventDate))
                .collect(java.util.stream.Collectors.toList());

        XWPFDocument doc = document("Отчёт по событиям", start, end);
        List<String[]> rows = new ArrayList<>();
        for (Event e : events) {
            rows.add(new String[]{
                    String.valueOf(e.getId()),
                    e.getTitle(),
                    e.getCategory().getName(),
                    e.getInitiator().getName(),
                    e.getEventDate().format(DATE_TIME),
                    EVENT_STATE_LABELS.getOrDefault(e.getState(), e.getState().name()),
                    e.getParticipantLimit() == 0 ? "без ограничений" : String.valueOf(e.getParticipantLimit()),
                    String.valueOf(e.getConfirmedRequests()),
                    String.valueOf(e.getViews())});
        }
        table(doc, new String[]{"ID", "Название", "Категория", "Организатор", "Дата", "Статус", "Лимит", "Подтверждено", "Просмотры"}, rows);

        long published = events.stream().filter(e -> e.getState() == EventState.PUBLISHED).count();
        long pending = events.stream().filter(e -> e.getState() == EventState.PENDING).count();
        long canceled = events.stream().filter(e -> e.getState() == EventState.CANCELED).count();
        long confirmed = events.stream().mapToLong(Event::getConfirmedRequests).sum();
        long views = events.stream().mapToLong(Event::getViews).sum();
        totals(doc, List.of(
                "Всего событий: " + events.size(),
                "Опубликовано: " + published + " · На модерации: " + pending + " · Отменено: " + canceled,
                "Подтверждённых заявок: " + confirmed,
                "Суммарное количество просмотров: " + views));
        return bytes(doc);
    }

    private byte[] usersReport() {
        List<User> users = userRepository.findAll();
        List<Event> events = eventRepository.findAll();
        List<Request> requests = requestRepository.findAll();

        XWPFDocument doc = document("Отчёт по пользователям", null, null);
        List<String[]> rows = new ArrayList<>();
        for (User u : users) {
            long organized = events.stream().filter(e -> e.getInitiator().getId().equals(u.getId())).count();
            long submitted = requests.stream().filter(r -> r.getRequester().getId().equals(u.getId())).count();
            long confirmed = requests.stream()
                    .filter(r -> r.getRequester().getId().equals(u.getId()) && r.getStatus() == RequestStatus.CONFIRMED)
                    .count();
            rows.add(new String[]{String.valueOf(u.getId()), u.getName(), u.getEmail(),
                    String.valueOf(organized), String.valueOf(submitted), String.valueOf(confirmed)});
        }
        table(doc, new String[]{"ID", "Имя", "Email", "Создано событий", "Подано заявок", "Подтверждено заявок"}, rows);
        totals(doc, List.of(
                "Всего пользователей: " + users.size(),
                "Всего событий: " + events.size(),
                "Всего заявок на участие: " + requests.size()));
        return bytes(doc);
    }

    private byte[] participationReport(LocalDateTime start, LocalDateTime end) {
        List<Request> requests = requestRepository.findAll().stream()
                .filter(r -> inPeriod(r.getCreated(), start, end))
                .sorted(Comparator.comparing(Request::getCreated))
                .collect(java.util.stream.Collectors.toList());

        XWPFDocument doc = document("Отчёт об участии в событиях", start, end);
        List<String[]> rows = new ArrayList<>();
        for (Request r : requests) {
            rows.add(new String[]{
                    String.valueOf(r.getId()),
                    r.getEvent().getTitle(),
                    r.getRequester().getName(),
                    r.getCreated().format(DATE_TIME),
                    REQUEST_STATUS_LABELS.getOrDefault(r.getStatus(), r.getStatus().name())});
        }
        table(doc, new String[]{"ID", "Событие", "Участник", "Подана", "Статус"}, rows);

        List<String> totals = new ArrayList<>();
        totals.add("Всего заявок: " + requests.size());
        for (RequestStatus status : RequestStatus.values()) {
            long count = requests.stream().filter(r -> r.getStatus() == status).count();
            totals.add(REQUEST_STATUS_LABELS.get(status) + ": " + count);
        }
        totals(doc, totals);
        return bytes(doc);
    }

    private byte[] categoriesReport() {
        List<Category> categories = categoryRepository.findAll();
        List<Event> events = eventRepository.findAll();

        XWPFDocument doc = document("Отчёт по категориям", null, null);
        List<String[]> rows = new ArrayList<>();
        for (Category c : categories) {
            List<Event> inCategory = events.stream()
                    .filter(e -> e.getCategory().getId().equals(c.getId()))
                    .collect(java.util.stream.Collectors.toList());
            long published = inCategory.stream().filter(e -> e.getState() == EventState.PUBLISHED).count();
            long confirmed = inCategory.stream().mapToLong(Event::getConfirmedRequests).sum();
            rows.add(new String[]{String.valueOf(c.getId()), c.getName(),
                    String.valueOf(inCategory.size()), String.valueOf(published), String.valueOf(confirmed)});
        }
        table(doc, new String[]{"ID", "Категория", "Событий", "Опубликовано", "Подтверждённых заявок"}, rows);
        totals(doc, List.of(
                "Всего категорий: " + categories.size(),
                "Всего событий: " + events.size()));
        return bytes(doc);
    }

    private boolean inPeriod(LocalDateTime value, LocalDateTime start, LocalDateTime end) {
        return (start == null || !value.isBefore(start)) && (end == null || !value.isAfter(end));
    }

    private XWPFDocument document(String title, LocalDateTime start, LocalDateTime end) {
        XWPFDocument doc = new XWPFDocument();

        XWPFParagraph titleParagraph = doc.createParagraph();
        titleParagraph.setSpacingAfter(120);
        XWPFRun titleRun = titleParagraph.createRun();
        titleRun.setText(title);
        titleRun.setBold(true);
        titleRun.setFontSize(18);
        titleRun.setFontFamily("Calibri");
        titleRun.setColor("312E81");

        XWPFParagraph info = doc.createParagraph();
        info.setSpacingAfter(240);
        XWPFRun infoRun = info.createRun();
        String period = start == null && end == null ? "все данные"
                : "с " + (start == null ? "начала" : start.format(DATE)) + " по " + (end == null ? "сегодня" : end.format(DATE));
        infoRun.setText("Система «Досуг вместе» · сформировано " + LocalDateTime.now().format(DATE_TIME) + " · период: " + period);
        infoRun.setFontSize(10);
        infoRun.setFontFamily("Calibri");
        infoRun.setColor("6B7280");

        XWPFFooter footer = doc.createFooter(HeaderFooterType.DEFAULT);
        XWPFParagraph footerParagraph = footer.createParagraph();
        footerParagraph.setAlignment(ParagraphAlignment.CENTER);
        XWPFRun footerRun = footerParagraph.createRun();
        footerRun.setText("Страница ");
        footerRun.setFontSize(9);
        footerRun.setFontFamily("Calibri");
        footerParagraph.getCTP().addNewFldSimple().setInstr("PAGE \\* MERGEFORMAT");
        return doc;
    }

    private void table(XWPFDocument doc, String[] headers, List<String[]> rows) {
        if (rows.isEmpty()) {
            XWPFParagraph empty = doc.createParagraph();
            XWPFRun run = empty.createRun();
            run.setText("Нет данных за выбранный период.");
            run.setItalic(true);
            run.setFontFamily("Calibri");
            run.setFontSize(11);
            return;
        }
        XWPFTable table = doc.createTable(rows.size() + 1, headers.length);
        CTTblPr tblPr = table.getCTTbl().getTblPr() != null ? table.getCTTbl().getTblPr() : table.getCTTbl().addNewTblPr();
        CTTblWidth width = tblPr.isSetTblW() ? tblPr.getTblW() : tblPr.addNewTblW();
        width.setType(STTblWidth.PCT);
        width.setW(BigInteger.valueOf(5000));

        XWPFTableRow headerRow = table.getRow(0);
        for (int i = 0; i < headers.length; i++) {
            XWPFTableCell cell = headerRow.getCell(i);
            CTTcPr tcPr = cell.getCTTc().isSetTcPr() ? cell.getCTTc().getTcPr() : cell.getCTTc().addNewTcPr();
            tcPr.addNewShd().setFill("E0E7FF");
            cellText(cell, headers[i], true);
        }
        for (int r = 0; r < rows.size(); r++) {
            XWPFTableRow row = table.getRow(r + 1);
            String[] values = rows.get(r);
            for (int i = 0; i < headers.length; i++) {
                cellText(row.getCell(i), i < values.length ? values[i] : "", false);
            }
        }
        doc.createParagraph().setSpacingAfter(120);
    }

    private void cellText(XWPFTableCell cell, String text, boolean bold) {
        XWPFParagraph paragraph = cell.getParagraphs().get(0);
        XWPFRun run = paragraph.createRun();
        run.setText(text);
        run.setFontFamily("Calibri");
        run.setFontSize(10);
        run.setBold(bold);
    }

    private void totals(XWPFDocument doc, List<String> lines) {
        XWPFParagraph heading = doc.createParagraph();
        heading.setSpacingBefore(120);
        XWPFRun headingRun = heading.createRun();
        headingRun.setText("Итоговые показатели");
        headingRun.setBold(true);
        headingRun.setFontSize(13);
        headingRun.setFontFamily("Calibri");
        for (String line : lines) {
            XWPFParagraph p = doc.createParagraph();
            XWPFRun run = p.createRun();
            run.setText(line);
            run.setFontSize(11);
            run.setFontFamily("Calibri");
        }
    }

    private byte[] bytes(XWPFDocument doc) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.write(out);
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось сформировать DOCX-документ", e);
        }
    }
}
