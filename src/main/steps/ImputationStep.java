package steps;

import core.CategoricalColumn;
import core.Column;
import core.ColumnType;
import core.Dataset;
import core.FeatureMetadata;
import core.FeatureStore;
import core.ImputationStrategy;
import core.NumericColumn;
import core.PipelineException;
import structures.ChainingHashTable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class ImputationStep implements PipelineStep {

    private final Map<String, ImputationStrategy> overrides;
    private FeatureStore featureStore = new FeatureStore();

    public ImputationStep(Map<String, ImputationStrategy> overrides) {
        this.overrides = Map.copyOf(overrides);
    }

    @Override
    public void attachFeatureStore(FeatureStore store) {
        this.featureStore = store;
    }

    @Override
    public String name() {
        return "imputation";
    }

    @Override
    public FittedStep fit(Dataset data) {
        Map<String, Object> fills = new LinkedHashMap<>();
        for (Column column : data.columns()) {
            if (!hasMissing(column)) {
                continue;
            }
            ImputationStrategy strategy = overrides.getOrDefault(column.name(), defaultStrategy(column.type()));
            Object fill = computeFill(column, strategy);
            fills.put(column.name(), fill);
            featureStore.record(FeatureMetadata.imputed(column.name(), column.type(), strategy, fill));
        }
        Map<String, Object> frozen = Map.copyOf(fills);
        return dataset -> apply(dataset, frozen);
    }

    private static ImputationStrategy defaultStrategy(ColumnType type) {
        return type == ColumnType.NUMERIC ? ImputationStrategy.MEDIAN : ImputationStrategy.CONSTANT;
    }

    private static Object computeFill(Column column, ImputationStrategy strategy) {
        if (column.type() == ColumnType.NUMERIC) {
            double[] present = presentNumbers((NumericColumn) column);
            if (present.length == 0) {
                throw new PipelineException("ImputationStep: column '" + column.name()
                        + "' has no values to learn from");
            }
            return switch (strategy) {
                case MEAN -> mean(present);
                case MEDIAN -> median(present);
                case MODE -> modeNumeric(present);
                case CONSTANT -> 0.0;
            };
        }

        String[] present = presentCategories((CategoricalColumn) column);
        if (present.length == 0) {
            throw new PipelineException("ImputationStep: column '" + column.name()
                    + "' has no values to learn from");
        }
        return switch (strategy) {
            case MODE -> modeCategorical(present);
            case CONSTANT -> "UNKNOWN";
            case MEAN, MEDIAN -> throw new PipelineException("ImputationStep: strategy " + strategy
                    + " is not applicable to categorical column '" + column.name() + "'");
        };
    }

    private static Dataset apply(Dataset dataset, Map<String, Object> fills) {
        List<Column> columns = new ArrayList<>(dataset.width());
        for (Column column : dataset.columns()) {
            Object fill = fills.get(column.name());
            columns.add(fill == null ? column : replace(column, fill));
        }
        Dataset result = Dataset.of(columns, dataset.recordIds());
        result.requireNoMissing();
        return result;
    }

    private static Column replace(Column column, Object fill) {
        if (column instanceof NumericColumn numeric) {
            double[] values = numeric.toArray();
            double replacement = (Double) fill;
            for (int i = 0; i < values.length; i++) {
                if (Double.isNaN(values[i])) {
                    values[i] = replacement;
                }
            }
            return Column.numeric(column.name(), values);
        }
        CategoricalColumn categorical = (CategoricalColumn) column;
        String[] values = categorical.toArray();
        String replacement = (String) fill;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == null) {
                values[i] = replacement;
            }
        }
        return Column.categorical(column.name(), values);
    }

    private static boolean hasMissing(Column column) {
        for (int i = 0; i < column.size(); i++) {
            if (column.isMissing(i)) {
                return true;
            }
        }
        return false;
    }

    private static double[] presentNumbers(NumericColumn column) {
        double[] buffer = new double[column.size()];
        int count = 0;
        for (int i = 0; i < column.size(); i++) {
            if (!column.isMissing(i)) {
                buffer[count++] = column.get(i);
            }
        }
        return Arrays.copyOf(buffer, count);
    }

    private static String[] presentCategories(CategoricalColumn column) {
        String[] buffer = new String[column.size()];
        int count = 0;
        for (int i = 0; i < column.size(); i++) {
            if (!column.isMissing(i)) {
                buffer[count++] = column.get(i);
            }
        }
        return Arrays.copyOf(buffer, count);
    }

    private static double mean(double[] values) {
        double sum = 0.0;
        for (double value : values) {
            sum += value;
        }
        return sum / values.length;
    }

    private static double median(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        int n = sorted.length;
        return n % 2 == 1 ? sorted[n / 2] : (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0;
    }

    private static double modeNumeric(double[] values) {
        TreeMap<Double, Integer> counts = new TreeMap<>();
        for (double value : values) {
            counts.merge(value, 1, Integer::sum);
        }
        double best = Double.NaN;
        int bestCount = -1;
        for (Map.Entry<Double, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > bestCount) {
                bestCount = entry.getValue();
                best = entry.getKey();
            }
        }
        return best;
    }

    private static String modeCategorical(String[] values) {
        ChainingHashTable<String, Integer> counts = new ChainingHashTable<>();
        for (String value : values) {
            Integer previous = counts.get(value);
            counts.put(value, previous == null ? 1 : previous + 1);
        }
        String best = null;
        int bestCount = -1;
        for (String value : values) {
            int count = counts.get(value);
            if (count > bestCount || (count == bestCount && (best == null || value.compareTo(best) < 0))) {
                bestCount = count;
                best = value;
            }
        }
        return best;
    }
}
