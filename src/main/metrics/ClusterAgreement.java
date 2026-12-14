package metrics;

import java.util.HashMap;
import java.util.Map;

public final class ClusterAgreement {

    private ClusterAgreement() {
    }

    public static double adjustedRandIndex(int[] clusters, String[] truth) {
        if (clusters.length != truth.length) {
            throw new IllegalArgumentException("ClusterAgreement: arrays have different sizes");
        }
        int n = clusters.length;
        if (n < 2) {
            return Double.NaN;
        }
        int[] encodedTruth = encode(truth);

        Map<Long, Integer> contingency = new HashMap<>();
        Map<Integer, Integer> clusterSums = new HashMap<>();
        Map<Integer, Integer> truthSums = new HashMap<>();
        for (int i = 0; i < n; i++) {
            long key = ((long) clusters[i] << 32) | (encodedTruth[i] & 0xFFFFFFFFL);
            contingency.merge(key, 1, Integer::sum);
            clusterSums.merge(clusters[i], 1, Integer::sum);
            truthSums.merge(encodedTruth[i], 1, Integer::sum);
        }

        double pairs = chooseTwo(n);
        double sameBoth = 0.0;
        for (int count : contingency.values()) {
            sameBoth += chooseTwo(count);
        }
        double sameCluster = 0.0;
        for (int count : clusterSums.values()) {
            sameCluster += chooseTwo(count);
        }
        double sameTruth = 0.0;
        for (int count : truthSums.values()) {
            sameTruth += chooseTwo(count);
        }

        double expected = sameCluster * sameTruth / pairs;
        double maximum = 0.5 * (sameCluster + sameTruth);
        if (maximum == expected) {
            return 1.0;
        }
        return (sameBoth - expected) / (maximum - expected);
    }

    private static int[] encode(String[] values) {
        Map<String, Integer> codes = new HashMap<>();
        int[] encoded = new int[values.length];
        for (int i = 0; i < values.length; i++) {
            Integer code = codes.get(values[i]);
            if (code == null) {
                code = codes.size();
                codes.put(values[i], code);
            }
            encoded[i] = code;
        }
        return encoded;
    }

    private static double chooseTwo(int value) {
        return value * (value - 1) / 2.0;
    }
}
