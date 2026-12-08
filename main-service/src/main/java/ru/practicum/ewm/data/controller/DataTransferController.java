package ru.practicum.ewm.data.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ru.practicum.ewm.data.dto.ExportRequest;
import ru.practicum.ewm.data.dto.ImportResult;
import ru.practicum.ewm.data.dto.RecordRow;
import ru.practicum.ewm.data.service.DataTransferService;
import ru.practicum.ewm.exception.BadRequestException;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/admin/data")
@RequiredArgsConstructor
public class DataTransferController {
    private final DataTransferService dataTransferService;
    private final ObjectMapper objectMapper;

    @GetMapping("/records")
    public List<RecordRow> records(@RequestParam String entity) {
        return dataTransferService.records(entity);
    }

    @PostMapping("/export")
    public ResponseEntity<byte[]> export(@Valid @RequestBody ExportRequest request) throws Exception {
        byte[] body = objectMapper.writerWithDefaultPrettyPrinter()
                .writeValueAsBytes(dataTransferService.export(request));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=ewm-data.json")
                .body(body);
    }

    @PostMapping("/import")
    public ImportResult importData(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            throw new BadRequestException("Файл пуст");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(file.getBytes());
        } catch (Exception e) {
            throw new BadRequestException("Файл не является корректным JSON");
        }
        return dataTransferService.importData(root);
    }
}
