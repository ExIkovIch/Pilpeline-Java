import core.CategoricalColumn;
import core.Column;
import core.Dataset;
import core.FeatureStore;
import core.NumericColumn;
import core.PipelineConfig;
import core.PipelineException;
import io.CsvDataLoader;
import io.CsvWriter;
import metrics.ClusterAgreement;
import steps.AnomalyDetectionStep;
import steps.FeatureEncoderStep;
import steps.ImputationStep;
import steps.KruskalClustererStep;
import steps.Pipeline;
import steps.PipelineStep;
import steps.ScalingStep;
import steps.ThresholdCalibrator;
import viz.ChartExporter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class Main {

    private static final String DEFAULT_CSV = "data/penguins.csv";
    private static final String DEFAULT_CONFIG = "config/demo.properties";

    private Main() {
    }

    public static void main(String[] args) {
        try {
            run(args);
        } catch (PipelineException e) {
            System.err.println("ERROR: " + e.getMessage());
            System.exit(1);
        }
    }

    static void run(String[] args) {
        Path csv = Path.of(args.length > 0 ? args[0] : DEFAULT_CSV);
        Path configPath = Path.of(args.length > 1 ? args[1] : DEFAULT_CONFIG);
        PipelineConfig config = Files.exists(configPath)
                ? PipelineConfig.fromProperties(configPath)
                : PipelineConfig.defaults();

        System.out.println("Input:  " + csv.toAbsolutePath());
        System.out.println("Config: " + (Files.exists(configPath) ? configPath.toAbsolutePath() : "defaults"));

        Dataset full = new CsvDataLoader(config).load(csv);
        Dataset features = full.without(config.excludedFeatureColumns());
        System.out.println("Loaded: " + full.size() + " rows x " + full.width() + " columns");
        System.out.println("Features (" + features.width() + "): " + featureNames(features));

        FeatureStore featureStore = new FeatureStore();
        List<PipelineStep> preprocessingSteps = List.of(
                new ImputationStep(config.imputation()),
                new FeatureEncoderStep(),
                new ScalingStep());
        for (PipelineStep step : preprocessingSteps) {
            step.attachFeatureStore(featureStore);
        }
        Dataset prepared = new Pipeline(preprocessingSteps).fit(features).run(features).dataset();
        System.out.println("Prepared: " + prepared.width() + " numeric features");

        ThresholdCalibrator.Result calibration =
                ThresholdCalibrator.calibrate(features, config.anomalyK(), config.seed());
        System.out.printf(Locale.ROOT, "Calibrated threshold: %.1f%n", calibration.threshold());

        AnomalyDetectionStep anomalyStep =
                new AnomalyDetectionStep(config.anomalyK(), calibration.threshold());
        anomalyStep.attachFeatureStore(featureStore);
        Dataset withAnomalies = anomalyStep.fit(prepared).transform(prepared);

        KruskalClustererStep clusterStep =
                new KruskalClustererStep(config.clusterK(), config.targetClusters());
        clusterStep.attachFeatureStore(featureStore);
        Dataset processed = clusterStep.fit(withAnomalies).transform(withAnomalies);

        long anomalies = flagCount(processed);
        long clusters = clusterCount(processed);
        double ari = adjustedRandIndex(full, processed, config.targetColumn());

        Path resultPath = Path.of("output", "result.csv");
        Path featuresPath = Path.of("output", "features.csv");
        Path thresholdsPath = Path.of("output", "thresholds.csv");
        Path metricsPath = Path.of("output", "cluster_metrics.csv");
        Path chartDir = Path.of("output", "charts");

        CsvWriter.write(processed, resultPath);
        writeText(thresholdsPath, thresholdsCsv(calibration));
        writeText(metricsPath, clusterMetricsCsv(ari, clusters));

        ChartExporter.thresholdChart(
                thresholds(calibration), flagged(calibration), f1(calibration),
                calibration.threshold(), chartDir.resolve("thresholds.png"));
        ChartExporter.anomalyScatter(processed, chartDir.resolve("anomalies.png"));
        ChartExporter.clusterScatter(processed, chartDir.resolve("clusters.png"));
        writeText(featuresPath, featureStore.toCsv());

        System.out.println("Anomalies: " + anomalies + " of " + processed.size());
        System.out.println("Clusters:  " + clusters);
        System.out.printf(Locale.ROOT, "ARI: %.4f%n", ari);
        System.out.println("Wrote: " + resultPath.toAbsolutePath());
        System.out.println("Wrote: " + featuresPath.toAbsolutePath());
        System.out.println("Wrote: " + thresholdsPath.toAbsolutePath());
        System.out.println("Wrote: " + metricsPath.toAbsolutePath());
        System.out.println("Wrote: " + chartDir.resolve("thresholds.png").toAbsolutePath());
        System.out.println("Wrote: " + chartDir.resolve("anomalies.png").toAbsolutePath());
        System.out.println("Wrote: " + chartDir.resolve("clusters.png").toAbsolutePath());
    }

    private static String featureNames(Dataset dataset) {
        List<String> names = new ArrayList<>();
        for (Column column : dataset.columns()) {
            names.add(column.name());
        }
        return names.toString();
    }

    private static long flagCount(Dataset dataset) {
        NumericColumn flag = (NumericColumn) dataset.column(AnomalyDetectionStep.FLAG_COLUMN);
        long count = 0;
        for (int i = 0; i < flag.size(); i++) {
            if (flag.get(i) > 0.5) {
                count++;
            }
        }
        return count;
    }

    private static long clusterCount(Dataset dataset) {
        NumericColumn cluster = (NumericColumn) dataset.column(KruskalClustererStep.CLUSTER_COLUMN);
        Set<Double> ids = new HashSet<>();
        for (int i = 0; i < cluster.size(); i++) {
            if (cluster.get(i) >= 0) {
                ids.add(cluster.get(i));
            }
        }
        return ids.size();
    }

    private static double adjustedRandIndex(Dataset full, Dataset processed, String targetColumn) {
        if (targetColumn == null || !full.hasColumn(targetColumn)
                || !processed.hasColumn(KruskalClustererStep.CLUSTER_COLUMN)) {
            return Double.NaN;
        }
        Column target = full.column(targetColumn);
        NumericColumn cluster = (NumericColumn) processed.column(KruskalClustererStep.CLUSTER_COLUMN);

        int inliers = 0;
        for (int i = 0; i < cluster.size(); i++) {
            if (cluster.get(i) >= 0) {
                inliers++;
            }
        }
        int[] clusters = new int[inliers];
        String[] truth = new String[inliers];
        int position = 0;
        for (int i = 0; i < cluster.size(); i++) {
            if (cluster.get(i) >= 0) {
                clusters[position] = (int) cluster.get(i);
                truth[position] = valueAt(target, i);
                position++;
            }
        }
        return ClusterAgreement.adjustedRandIndex(clusters, truth);
    }

    private static String valueAt(Column column, int row) {
        if (column.isMissing(row)) {
            return "<missing>";
        }
        if (column instanceof CategoricalColumn categorical) {
            return categorical.get(row);
        }
        return Double.toString(((NumericColumn) column).get(row));
    }

    private static String thresholdsCsv(ThresholdCalibrator.Result calibration) {
        StringBuilder builder = new StringBuilder("threshold,precision,recall,f1,flagged\n");
        for (ThresholdCalibrator.Row row : calibration.rows()) {
            builder.append(String.format(Locale.ROOT, "%.1f,%.4f,%.4f,%.4f,%d%n",
                    row.threshold(), row.precision(), row.recall(), row.f1(), row.flagged()));
        }
        return builder.toString();
    }

    private static String clusterMetricsCsv(double ari, long clusters) {
        return String.format(Locale.ROOT, "metric,value%nari,%.4f%nclusters,%d%n",
                ari, clusters);
    }

    private static double[] thresholds(ThresholdCalibrator.Result calibration) {
        double[] values = new double[calibration.rows().size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = calibration.rows().get(i).threshold();
        }
        return values;
    }

    private static int[] flagged(ThresholdCalibrator.Result calibration) {
        int[] values = new int[calibration.rows().size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = calibration.rows().get(i).flagged();
        }
        return values;
    }

    private static double[] f1(ThresholdCalibrator.Result calibration) {
        double[] values = new double[calibration.rows().size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = calibration.rows().get(i).f1();
        }
        return values;
    }

    private static void writeText(Path path, String content) {
        try {
            Files.createDirectories(path.toAbsolutePath().getParent());
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new PipelineException("Main: cannot write " + path, e);
        }
    }
}
