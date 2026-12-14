package core;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class NumericMatrix {

    private NumericMatrix() {
    }

    public static double[][] of(Dataset dataset) {
        return of(dataset, Set.of());
    }

    public static double[][] of(Dataset dataset, Set<String> excluded) {
        List<Column> selected = new ArrayList<>();
        for (Column column : dataset.columns()) {
            if (!excluded.contains(column.name())) {
                selected.add(column);
            }
        }
        if (selected.isEmpty()) {
            throw new PipelineException("NumericMatrix: no columns selected");
        }
        double[][] matrix = new double[dataset.size()][selected.size()];
        for (int j = 0; j < selected.size(); j++) {
            Column column = selected.get(j);
            if (column.type() != ColumnType.NUMERIC) {
                throw new PipelineException("NumericMatrix: column '" + column.name()
                        + "' is not numeric; encode it first");
            }
            NumericColumn numeric = (NumericColumn) column;
            for (int i = 0; i < dataset.size(); i++) {
                if (numeric.isMissing(i)) {
                    throw new PipelineException("NumericMatrix: missing value in column '"
                            + column.name() + "'; impute it first");
                }
                matrix[i][j] = numeric.get(i);
            }
        }
        return matrix;
    }
}
