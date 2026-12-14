package steps;

import core.Column;
import core.Dataset;
import core.FeatureMetadata;
import core.FeatureStore;
import core.NumericMatrix;
import core.PipelineException;
import structures.KdTree;
import structures.KnnResult;

public final class AnomalyDetectionStep implements PipelineStep {

    public static final String SCORE_COLUMN = "anomalyScore";
    public static final String FLAG_COLUMN = "isAnomaly";

    private final int k;
    private final double anomalyThreshold;
    private FeatureStore featureStore = new FeatureStore();

    public AnomalyDetectionStep(int k, double anomalyThreshold) {
        if (k < 1) {
            throw new PipelineException("AnomalyDetectionStep: k must be at least 1");
        }
        if (anomalyThreshold < 0.0) {
            throw new PipelineException("AnomalyDetectionStep: threshold must be non-negative");
        }
        this.k = k;
        this.anomalyThreshold = anomalyThreshold;
    }

    @Override
    public void attachFeatureStore(FeatureStore store) {
        this.featureStore = store;
    }

    @Override
    public String name() {
        return "anomaly-detection";
    }

    @Override
    public FittedStep fit(Dataset data) {
        double[][] points = NumericMatrix.of(data);
        KdTree tree = new KdTree(points);
        double[] scores = new double[points.length];

        for (int i = 0; i < points.length; i++) {
            KnnResult neighbours = tree.knn(points[i], Math.min(k + 1, points.length));
            int[] indices = neighbours.indices();
            double[] distances = neighbours.distances();
            double sum = 0.0;
            int used = 0;
            for (int j = 0; j < indices.length && used < k; j++) {
                if (indices[j] == i) {
                    continue;
                }
                sum += distances[j];
                used++;
            }
            scores[i] = used == 0 ? 0.0 : sum / used;
        }

        boolean[] flags = new boolean[scores.length];
        for (int i = 0; i < scores.length; i++) {
            flags[i] = scores[i] > anomalyThreshold;
        }
        featureStore.record(FeatureMetadata.derived(SCORE_COLUMN,
                "mean distance to k nearest neighbours"));
        featureStore.record(FeatureMetadata.derived(FLAG_COLUMN,
                "1 if score is above " + anomalyThreshold));
        return dataset -> attach(dataset, scores, flags);
    }

    private static Dataset attach(Dataset dataset, double[] scores, boolean[] flags) {
        if (scores.length != dataset.size() || flags.length != dataset.size()) {
            throw new PipelineException("AnomalyDetectionStep: fitted on " + scores.length
                    + " rows but got " + dataset.size());
        }
        double[] flagValues = new double[flags.length];
        for (int i = 0; i < flags.length; i++) {
            flagValues[i] = flags[i] ? 1.0 : 0.0;
        }
        return dataset
                .withColumn(Column.numeric(SCORE_COLUMN, scores))
                .withColumn(Column.numeric(FLAG_COLUMN, flagValues));
    }
}
