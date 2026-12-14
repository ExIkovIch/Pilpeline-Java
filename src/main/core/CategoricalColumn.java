package core;

import java.util.Objects;

public final class CategoricalColumn implements Column {

    private final String name;
    private final String[] values;

    public CategoricalColumn(String name, String[] values) {
        this.name = Objects.requireNonNull(name, "name");
        Objects.requireNonNull(values, "values");
        this.values = values.clone();
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public ColumnType type() {
        return ColumnType.CATEGORICAL;
    }

    @Override
    public int size() {
        return values.length;
    }

    @Override
    public boolean isMissing(int index) {
        return values[index] == null;
    }

    public String get(int index) {
        return values[index];
    }

    public String[] toArray() {
        return values.clone();
    }
}
