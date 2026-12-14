package core;

public sealed interface Column permits NumericColumn, CategoricalColumn {

    String name();

    ColumnType type();

    int size();

    boolean isMissing(int index);

    static Column numeric(String name, double[] values) {
        return new NumericColumn(name, values);
    }

    static Column categorical(String name, String[] values) {
        return new CategoricalColumn(name, values);
    }
}
