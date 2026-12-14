package steps;

import core.Column;
import core.ColumnType;
import core.Dataset;
import core.FeatureMetadata;
import core.FeatureStore;
import core.NumericColumn;
import core.PipelineException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ScalingStep implements PipelineStep {

    private FeatureStore featureStore = new FeatureStore();

    @Override
    public void attachFeatureStore(FeatureStore store) {
        this.featureStore = store;
    }

    @Override
    public String name() {
        return "scaling";
    }

    @Override
    public FittedStep fit(Dataset data) {
        Map<String, double[]> statistics = new LinkedHashMap<>();
        for (Column column : data.columns()) {
            if (column.type() != ColumnType.NUMERIC) {
                throw new PipelineException("ScalingStep: column '" + column.name()
                        + "' is not numeric; run encoding first");
            }
            NumericColumn numeric = (NumericColumn) column;
            double sum = 0.0;
            int present = 0;
            for (int i = 0; i < numeric.size(); i++) {
                if (numeric.isMissing(i)) {
                    throw new PipelineException("ScalingStep: missing value in column '"
                            + column.name() + "'; imputation must run first");
                }
                sum += numeric.get(i);
                present++;
            }
            double mean = sum / present;

            double sumSquares = 0.0;
            for (int i = 0; i < numeric.size(); i++) {
                double delta = numeric.get(i) - mean;
                sumSquares += delta * delta;
            }
            double std = present > 1 ? Math.sqrt(sumSquares / (present - 1)) : 0.0;
            boolean binary = isBinary(numeric);
            statistics.put(column.name(), new double[]{mean, std, binary ? 1.0 : 0.0});
            if (featureStore.get(column.name()) == null) {
                featureStore.record(FeatureMetadata.numericSource(column.name()));
            }
            featureStore.record(FeatureMetadata.scaled(column.name(), mean, std, !binary));
        }
        Map<String, double[]> frozen = Map.copyOf(statistics);
        return dataset -> apply(dataset, frozen);
    }

    private static Dataset apply(Dataset dataset, Map<String, double[]> statistics) {
        List<Column> columns = new ArrayList<>(dataset.width());
        for (Column column : dataset.columns()) {
            if (!(column instanceof NumericColumn numeric)) {
                throw new PipelineException("ScalingStep: column '" + column.name() + "' is not numeric");
            }
            double[] stats = statistics.get(column.name());
            if (stats == null) {
                throw new PipelineException("ScalingStep: no fitted statistics for column '" + column.name() + "'");
            }
            if (stats[2] == 1.0) {
                requireNoMissing(numeric);
                columns.add(column);
                continue;
            }

            double mean = stats[0];
            double std = stats[1];
            double[] scaled = new double[numeric.size()];
            for (int i = 0; i < numeric.size(); i++) {
                if (numeric.isMissing(i)) {
                    throw new PipelineException("ScalingStep: missing value in column '" + column.name() + "'");
                }
                scaled[i] = std == 0.0 ? 0.0 : (numeric.get(i) - mean) / std;
            }
            columns.add(Column.numeric(column.name(), scaled));
        }
        return Dataset.of(columns, dataset.recordIds());
    }

    private static boolean isBinary(NumericColumn column) {
        for (int i = 0; i < column.size(); i++) {
            double value = column.get(i);
            if (value != 0.0 && value != 1.0) {
                return false;
            }
        }
        return true;
    }

    private static void requireNoMissing(NumericColumn column) {
        for (int i = 0; i < column.size(); i++) {
            if (column.isMissing(i)) {
                throw new PipelineException("ScalingStep: missing value in column '" + column.name() + "'");
            }
        }
    }
}
