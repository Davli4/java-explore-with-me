package ru.practicum.ewm.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import ru.practicum.ewm.data.dto.ExportRequest;
import ru.practicum.ewm.data.dto.ImportResult;
import ru.practicum.ewm.data.dto.RecordRow;

import java.util.List;
import java.util.Map;

public interface DataTransferService {
    List<RecordRow> records(String entity);

    Map<String, Object> export(ExportRequest request);

    ImportResult importData(JsonNode root);
}
