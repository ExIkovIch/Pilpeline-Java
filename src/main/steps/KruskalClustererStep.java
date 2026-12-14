package steps;

import core.Column;
import core.Dataset;
import core.FeatureMetadata;
import core.FeatureStore;
import core.NumericColumn;
import core.NumericMatrix;
import core.PipelineException;
import structures.DisjointSetUnion;
import structures.KdTree;
import structures.KnnResult;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class KruskalClustererStep implements PipelineStep {

    public static final String CLUSTER_COLUMN = "clusterId";
    private static final Set<String> EXCLUDED = Set.of(
            AnomalyDetectionStep.SCORE_COLUMN,
            AnomalyDetectionStep.FLAG_COLUMN,
            CLUSTER_COLUMN);

    private final int k;
    private final int targetClusters;
    private FeatureStore featureStore = new FeatureStore();

    public KruskalClustererStep(int k, int targetClusters) {
        if (k < 1) {
            throw new PipelineException("KruskalClustererStep: k must be at least 1");
        }
        if (targetClusters < 1) {
            throw new PipelineException("KruskalClustererStep: targetClusters must be at least 1");
        }
        this.k = k;
        this.targetClusters = targetClusters;
    }

    @Override
    public void attachFeatureStore(FeatureStore store) {
        this.featureStore = store;
    }

    @Override
    public String name() {
        return "graph-clustering";
    }

    @Override
    public FittedStep fit(Dataset data) {
        return this::transform;
    }

    public Dataset transform(Dataset dataset) {
        double[][] points = NumericMatrix.of(dataset, EXCLUDED);
        boolean[] outliers = outlierMask(dataset);

        int[] inlierRows = new int[dataset.size()];
        int inliers = 0;
        for (int i = 0; i < dataset.size(); i++) {
            if (!outliers[i]) {
                inlierRows[inliers++] = i;
            }
        }
        int[] clusterIds = new int[dataset.size()];
        Arrays.fill(clusterIds, -1);

        if (inliers >= 2) {
            double[][] inlierPoints = new double[inliers][];
            for (int i = 0; i < inliers; i++) {
                inlierPoints[i] = points[inlierRows[i]];
            }
            int[] labels = cluster(inlierPoints, targetClusters);
            for (int i = 0; i < inliers; i++) {
                clusterIds[inlierRows[i]] = labels[i];
            }
        } else {
            System.err.println("KruskalClustererStep: fewer than 2 inliers, clustering skipped");
        }

        double[] values = new double[clusterIds.length];
        for (int i = 0; i < clusterIds.length; i++) {
            values[i] = clusterIds[i];
        }
        featureStore.record(FeatureMetadata.derived(CLUSTER_COLUMN,
                "graph component; -1 for anomalies"));
        return dataset.withColumn(Column.numeric(CLUSTER_COLUMN, values));
    }

    private static boolean[] outlierMask(Dataset dataset) {
        boolean[] mask = new boolean[dataset.size()];
        if (!dataset.hasColumn(AnomalyDetectionStep.FLAG_COLUMN)) {
            return mask;
        }
        NumericColumn flag = (NumericColumn) dataset.column(AnomalyDetectionStep.FLAG_COLUMN);
        for (int i = 0; i < mask.length; i++) {
            mask[i] = !flag.isMissing(i) && flag.get(i) > 0.5;
        }
        return mask;
    }

    private int[] cluster(double[][] points, int target) {
        int n = points.length;
        if (n < 2) {
            return new int[n];
        }

        KdTree tree = new KdTree(points);
        Set<Long> seen = new HashSet<>();
        List<Edge> edges = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            KnnResult neighbours = tree.knn(points[i], Math.min(k + 1, n));
            int[] indices = neighbours.indices();
            double[] distances = neighbours.distances();
            for (int t = 0; t < indices.length; t++) {
                int j = indices[t];
                if (j == i) {
                    continue;
                }
                int a = Math.min(i, j);
                int b = Math.max(i, j);
                long key = ((long) a << 32) | (b & 0xFFFFFFFFL);
                if (seen.add(key)) {
                    edges.add(new Edge(a, b, distances[t]));
                }
            }
        }
        edges.sort(Comparator.comparingDouble(Edge::weight)
                .thenComparingInt(Edge::a)
                .thenComparingInt(Edge::b));

        DisjointSetUnion dsu = new DisjointSetUnion(n);
        int components = n;
        for (Edge edge : edges) {
            if (components <= target) {
                break;
            }
            if (dsu.union(edge.a(), edge.b())) {
                components--;
            }
        }

        int[] labels = new int[n];
        Map<Integer, Integer> rootToCluster = new HashMap<>();
        int nextCluster = 1;
        for (int i = 0; i < n; i++) {
            int root = dsu.find(i);
            Integer cluster = rootToCluster.get(root);
            if (cluster == null) {
                cluster = nextCluster++;
                rootToCluster.put(root, cluster);
            }
            labels[i] = cluster;
        }
        return labels;
    }

    private record Edge(int a, int b, double weight) {
    }
}
