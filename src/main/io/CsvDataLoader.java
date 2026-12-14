package io;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import core.Column;
import core.Dataset;
import core.PipelineConfig;
import core.PipelineException;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

public final class CsvDataLoader {

    private static final Pattern NUMBER =
            Pattern.compile("[-+]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][-+]?\\d+)?");
    private static final double NUMERIC_SHARE = 0.95;

    private final PipelineConfig config;

    public CsvDataLoader(PipelineConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    public Dataset load(Path path) {
        String text;
        try {
            text = Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new PipelineException("CsvDataLoader: cannot read " + path, e);
        }
        return parse(text, path.toString());
    }

    Dataset parse(String text, String source) {
        String content = text.startsWith("\uFEFF") ? text.substring(1) : text;
        if (content.isBlank()) {
            throw new PipelineException("CsvDataLoader: file is empty: " + source);
        }

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(config.delimiter())
                .setQuote('"')
                .setIgnoreEmptyLines(true)
                .setIgnoreSurroundingSpaces(true)
                .build();

        List<CSVRecord> records;
        try (CSVParser parser = CSVParser.parse(new StringReader(content), format)) {
            records = parser.getRecords();
        } catch (IOException e) {
            throw new PipelineException("CsvDataLoader: cannot parse " + source, e);
        }
        if (records.isEmpty()) {
            throw new PipelineException("CsvDataLoader: file is empty: " + source);
        }

        CSVRecord headerRecord = records.get(0);
        String[] header = buildHeader(headerRecord);
        int rowCount = records.size() - 1;
        if (rowCount == 0) {
            throw new PipelineException("CsvDataLoader: no data rows in " + source);
        }

        String[][] raw = new String[rowCount][header.length];
        for (int r = 0; r < rowCount; r++) {
            CSVRecord record = records.get(r + 1);
            if (record.size() != header.length) {
                throw new PipelineException("CsvDataLoader: line " + record.getRecordNumber()
                        + " has " + record.size() + " fields, expected " + header.length);
            }
            for (int c = 0; c < header.length; c++) {
                raw[r][c] = record.get(c);
            }
        }

        List<Column> columns = new ArrayList<>();
        for (int c = 0; c < header.length; c++) {
            Column column = buildColumn(header[c], raw, c, rowCount);
            if (column != null) {
                columns.add(column);
            }
        }
        if (columns.isEmpty()) {
            throw new PipelineException("CsvDataLoader: no usable columns in " + source);
        }

        int[] recordIds = new int[rowCount];
        for (int i = 0; i < rowCount; i++) {
            recordIds[i] = i;
        }
        return Dataset.of(columns, recordIds);
    }

    private String[] buildHeader(CSVRecord headerRecord) {
        String[] header = new String[headerRecord.size()];
        Map<String, Integer> seen = new HashMap<>();
        for (int i = 0; i < header.length; i++) {
            String name = headerRecord.get(i).trim();
            if (name.isEmpty()) {
                throw new PipelineException("CsvDataLoader: empty column name at position " + (i + 1));
            }
            int count = seen.merge(name, 1, Integer::sum);
            header[i] = count == 1 ? name : name + "_" + count;
        }
        if (header.length == 0) {
            throw new PipelineException("CsvDataLoader: header is empty");
        }
        return header;
    }

    private Column buildColumn(String name, String[][] raw, int index, int rowCount) {
        String[] values = new String[rowCount];
        int present = 0;
        int parsable = 0;

        for (int r = 0; r < rowCount; r++) {
            String value = raw[r][index];
            if (value == null) {
                continue;
            }
            String trimmed = value.trim();
            if (config.missingTokens().contains(trimmed)) {
                continue;
            }
            values[r] = trimmed;
            present++;
            String candidate = config.decimalComma() ? trimmed.replace(',', '.') : trimmed;
            if (NUMBER.matcher(candidate).matches()) {
                parsable++;
            }
        }

        if (present == 0) {
            System.err.println("CsvDataLoader: column '" + name + "' has no values and was dropped");
            return null;
        }

        if (parsable >= present * NUMERIC_SHARE) {
            double[] numeric = new double[rowCount];
            int coerced = 0;
            for (int r = 0; r < rowCount; r++) {
                if (values[r] == null) {
                    numeric[r] = Double.NaN;
                    continue;
                }
                Double parsed = parseNumber(values[r]);
                if (parsed == null) {
                    numeric[r] = Double.NaN;
                    coerced++;
                } else {
                    numeric[r] = parsed;
                }
            }
            if (coerced > 0) {
                System.err.println("CsvDataLoader: column '" + name + "' treated as numeric, "
                        + coerced + " value(s) could not be parsed and became missing");
            }
            return Column.numeric(name, numeric);
        }

        return Column.categorical(name, values);
    }

    private Double parseNumber(String value) {
        String normalized = config.decimalComma() ? value.replace(',', '.') : value;
        try {
            return Double.parseDouble(normalized);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
