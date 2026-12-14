package core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class Dataset {

    private final List<Column> columns;
    private final int[] recordIds;
    private final Map<String, Integer> indexByName;

    private Dataset(List<Column> columns, int[] recordIds) {
        if (columns.isEmpty()) {
            throw new PipelineException("Dataset: at least one column is required");
        }
        Objects.requireNonNull(recordIds, "recordIds");
        if (recordIds.length == 0) {
            throw new PipelineException("Dataset: at least one row is required");
        }
        int n = recordIds.length;
        Map<String, Integer> index = new LinkedHashMap<>();
        for (int i = 0; i < columns.size(); i++) {
            Column column = Objects.requireNonNull(columns.get(i), "column");
            if (column.size() != n) {
                throw new PipelineException("Dataset: column '" + column.name() + "' has "
                        + column.size() + " values, expected " + n);
            }
            if (index.putIfAbsent(column.name(), i) != null) {
                throw new PipelineException("Dataset: duplicate column name '" + column.name() + "'");
            }
        }
        Set<Integer> seen = new HashSet<>();
        for (int id : recordIds) {
            if (!seen.add(id)) {
                throw new PipelineException("Dataset: duplicate recordId " + id);
            }
        }
        this.columns = List.copyOf(columns);
        this.recordIds = recordIds.clone();
        this.indexByName = Map.copyOf(index);
    }

    public static Dataset of(List<Column> columns, int[] recordIds) {
        return new Dataset(new ArrayList<>(columns), recordIds.clone());
    }

    public static Dataset of(List<Column> columns) {
        if (columns.isEmpty()) {
            throw new PipelineException("Dataset: at least one column is required");
        }
        int n = columns.get(0).size();
        int[] ids = new int[n];
        for (int i = 0; i < n; i++) {
            ids[i] = i;
        }
        return new Dataset(new ArrayList<>(columns), ids);
    }

    public int size() {
        return recordIds.length;
    }

    public int width() {
        return columns.size();
    }

    public List<Column> columns() {
        return columns;
    }

    public Column column(int index) {
        return columns.get(index);
    }

    public Column column(String name) {
        Integer index = indexByName.get(name);
        if (index == null) {
            throw new PipelineException("Dataset: column not found: '" + name + "'");
        }
        return columns.get(index);
    }

    public boolean hasColumn(String name) {
        return indexByName.containsKey(name);
    }

    public int[] recordIds() {
        return recordIds.clone();
    }

    public int recordId(int row) {
        return recordIds[row];
    }

    public Dataset without(Collection<String> names) {
        Set<String> drop = new HashSet<>(names);
        List<Column> kept = columns.stream().filter(c -> !drop.contains(c.name())).toList();
        if (kept.isEmpty()) {
            throw new PipelineException("Dataset: all columns were excluded");
        }
        return new Dataset(kept, recordIds.clone());
    }

    public Dataset withColumn(Column column) {
        Objects.requireNonNull(column, "column");
        if (column.size() != size()) {
            throw new PipelineException("Dataset: column '" + column.name() + "' has "
                    + column.size() + " values, expected " + size());
        }
        if (hasColumn(column.name())) {
            throw new PipelineException("Dataset: column already exists: '" + column.name() + "'");
        }
        List<Column> extended = new ArrayList<>(columns);
        extended.add(column);
        return new Dataset(extended, recordIds.clone());
    }

    public void requireNoMissing() {
        for (Column column : columns) {
            int missing = 0;
            for (int i = 0; i < column.size(); i++) {
                if (column.isMissing(i)) {
                    missing++;
                }
            }
            if (missing > 0) {
                throw new PipelineException("Dataset: column '" + column.name()
                        + "' still has " + missing + " missing value(s) after imputation");
            }
        }
    }
}
