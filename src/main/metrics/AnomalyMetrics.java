package metrics;

public final class AnomalyMetrics {

    private AnomalyMetrics() {
    }

    public record Result(double precision, double recall, double f1, int flagged) {
    }

    public static Result evaluate(boolean[] known, double[] scores, double threshold) {
        if (known.length != scores.length) {
            throw new IllegalArgumentException("AnomalyMetrics: arrays have different sizes");
        }
        int truePositives = 0;
        int falsePositives = 0;
        int falseNegatives = 0;

        for (int i = 0; i < scores.length; i++) {
            boolean predicted = scores[i] > threshold;
            if (predicted && known[i]) {
                truePositives++;
            } else if (predicted) {
                falsePositives++;
            } else if (known[i]) {
                falseNegatives++;
            }
        }

        double precision = truePositives + falsePositives == 0
                ? 0.0
                : truePositives / (double) (truePositives + falsePositives);
        double recall = truePositives + falseNegatives == 0
                ? 0.0
                : truePositives / (double) (truePositives + falseNegatives);
        double f1 = precision + recall == 0.0
                ? 0.0
                : 2.0 * precision * recall / (precision + recall);
        return new Result(precision, recall, f1, truePositives + falsePositives);
    }
}
