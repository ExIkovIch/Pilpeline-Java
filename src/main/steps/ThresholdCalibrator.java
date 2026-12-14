package steps;

import core.Column;
import core.Dataset;
import core.NumericColumn;
import metrics.AnomalyMetrics;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public final class ThresholdCalibrator {

    public static final int INJECTED = 7;
    private static final double MIN_THRESHOLD = 1.0;
    private static final double MAX_THRESHOLD = 1.5;
    private static final double STEP = 0.1;

    private ThresholdCalibrator() {
    }

    public record Row(double threshold, double precision, double recall, double f1, int flagged) {
    }

    public record Result(double threshold, List<Row> rows) {
        public Result {
            rows = List.copyOf(rows);
        }
    }

    public static Result calibrate(Dataset features, int k, long seed) {
        boolean[] known = new boolean[features.size()];
        Dataset mutated = inject(features, known, seed);

        Pipeline pipeline = new Pipeline(List.of(
                new ImputationStep(Map.of()),
                new FeatureEncoderStep(),
                new ScalingStep(),
                new AnomalyDetectionStep(k, 0.0)));
        Dataset scored = pipeline.fit(mutated).run(mutated).dataset();
        double[] scores = ((NumericColumn) scored.column(AnomalyDetectionStep.SCORE_COLUMN)).toArray();

        List<Row> rows = new ArrayList<>();
        double bestThreshold = MIN_THRESHOLD;
        double bestF1 = -1.0;
        for (double threshold = MIN_THRESHOLD; threshold <= MAX_THRESHOLD + 1e-9; threshold += STEP) {
            AnomalyMetrics.Result result = AnomalyMetrics.evaluate(known, scores, threshold);
            rows.add(new Row(round(threshold), result.precision(), result.recall(),
                    result.f1(), result.flagged()));
            if (result.f1() > bestF1 + 1e-12
                    || (Math.abs(result.f1() - bestF1) <= 1e-12 && threshold < bestThreshold)) {
                bestF1 = result.f1();
                bestThreshold = threshold;
            }
        }
        return new Result(round(bestThreshold), rows);
    }

    private static Dataset inject(Dataset features, boolean[] known, long seed) {
        Random random = new Random(seed);
        Set<Integer> chosen = new LinkedHashSet<>();
        while (chosen.size() < Math.min(INJECTED, features.size())) {
            chosen.add(random.nextInt(features.size()));
        }
        for (int index : chosen) {
            known[index] = true;
        }

        List<Column> columns = new ArrayList<>(features.width());
        for (Column column : features.columns()) {
            if (column instanceof NumericColumn numeric && shift(column.name()) != 0.0) {
                double[] values = numeric.toArray();
                for (int index : chosen) {
                    values[index] += shift(column.name());
                }
                columns.add(Column.numeric(column.name(), values));
            } else {
                columns.add(column);
            }
        }
        return Dataset.of(columns, features.recordIds());
    }

    private static double shift(String columnName) {
        return switch (columnName) {
            case "bill_length_mm" -> 30.0;
            case "bill_depth_mm" -> 12.0;
            case "flipper_length_mm" -> 80.0;
            case "body_mass_g" -> 3500.0;
            default -> 0.0;
        };
    }

    private static double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
