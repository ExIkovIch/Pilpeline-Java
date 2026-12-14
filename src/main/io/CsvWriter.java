package io;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import core.CategoricalColumn;
import core.Column;
import core.Dataset;
import core.NumericColumn;
import core.PipelineException;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class CsvWriter {

    private CsvWriter() {
    }

    public static void write(Dataset dataset, Path path) {
        Path parent = path.toAbsolutePath().getParent();
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            CSVFormat format = CSVFormat.DEFAULT.builder()
                    .setRecordSeparator("\r\n")
                    .build();
            try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8);
                 CSVPrinter printer = new CSVPrinter(writer, format)) {
                List<String> header = new ArrayList<>();
                for (Column column : dataset.columns()) {
                    header.add(column.name());
                }
                printer.printRecord(header);

                for (int row = 0; row < dataset.size(); row++) {
                    List<String> cells = new ArrayList<>(dataset.width());
                    for (Column column : dataset.columns()) {
                        cells.add(cell(column, row));
                    }
                    printer.printRecord(cells);
                }
            }
        } catch (IOException e) {
            throw new PipelineException("CsvWriter: cannot write " + path, e);
        }
    }

    private static String cell(Column column, int row) {
        if (column.isMissing(row)) {
            return "";
        }
        if (column instanceof NumericColumn numeric) {
            return Double.toString(numeric.get(row));
        }
        return ((CategoricalColumn) column).get(row);
    }
}
