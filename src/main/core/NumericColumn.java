package core;

import java.util.Objects;

public final class NumericColumn implements Column {

    private final String name;
    private final double[] values;

    public NumericColumn(String name, double[] values) {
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
        return ColumnType.NUMERIC;
    }

    @Override
    public int size() {
        return values.length;
    }

    @Override
    public boolean isMissing(int index) {
        return Double.isNaN(values[index]);
    }

    public double get(int index) {
        return values[index];
    }

    public double[] toArray() {
        return values.clone();
    }
}
