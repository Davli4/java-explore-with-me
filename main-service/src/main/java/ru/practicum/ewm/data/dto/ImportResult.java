package ru.practicum.ewm.data.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ImportResult {
    private Map<String, Integer> imported;
    private Map<String, Integer> skipped;
}
