package structures;

public record KnnResult(int[] indices, double[] distances) {

    public KnnResult {
        indices = indices.clone();
        distances = distances.clone();
    }

    public int size() {
        return indices.length;
    }
}
