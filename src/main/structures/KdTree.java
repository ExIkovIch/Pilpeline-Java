package structures;

import java.util.Arrays;
import java.util.PriorityQueue;

public final class KdTree {

    private static final int LEAF_SIZE = 16;

    private final double[][] points;
    private final int dimensions;
    private final Node root;

    public KdTree(double[][] points) {
        if (points == null || points.length == 0) {
            throw new IllegalArgumentException("KdTree: at least one point is required");
        }
        this.dimensions = points[0].length;
        if (dimensions == 0) {
            throw new IllegalArgumentException("KdTree: points must have at least one dimension");
        }
        this.points = new double[points.length][];
        for (int i = 0; i < points.length; i++) {
            if (points[i].length != dimensions) {
                throw new IllegalArgumentException("KdTree: inconsistent point dimensionality at index " + i);
            }
            this.points[i] = points[i].clone();
        }

        int[] indices = new int[points.length];
        for (int i = 0; i < indices.length; i++) {
            indices[i] = i;
        }
        this.root = build(indices, 0, indices.length);
    }

    public int size() {
        return points.length;
    }

    public int dimensions() {
        return dimensions;
    }

    public KnnResult knn(double[] query, int k) {
        if (query.length != dimensions) {
            throw new IllegalArgumentException("KdTree: query has " + query.length
                    + " dimensions, expected " + dimensions);
        }
        int effective = Math.min(Math.max(k, 0), points.length);
        if (effective == 0) {
            return new KnnResult(new int[0], new double[0]);
        }

        PriorityQueue<Neighbor> heap = new PriorityQueue<>(effective + 1, (a, b) -> {
            int byDistance = Double.compare(b.distance, a.distance);
            return byDistance != 0 ? byDistance : Integer.compare(b.index, a.index);
        });
        search(root, query, effective, heap);

        Neighbor[] found = heap.toArray(new Neighbor[0]);
        Arrays.sort(found, (a, b) -> {
            int byDistance = Double.compare(a.distance, b.distance);
            return byDistance != 0 ? byDistance : Integer.compare(a.index, b.index);
        });
        int[] indices = new int[found.length];
        double[] distances = new double[found.length];
        for (int i = 0; i < found.length; i++) {
            indices[i] = found[i].index;
            distances[i] = found[i].distance;
        }
        return new KnnResult(indices, distances);
    }

    private Node build(int[] indices, int from, int to) {
        int count = to - from;
        if (count <= LEAF_SIZE) {
            return Node.leaf(Arrays.copyOfRange(indices, from, to));
        }
        int axis = widestAxis(indices, from, to);
        sortByAxis(indices, from, to, axis);
        int mid = (from + to) >>> 1;
        double split = points[indices[mid]][axis];
        Node left = build(indices, from, mid);
        Node right = build(indices, mid, to);
        return Node.split(axis, split, left, right);
    }

    private int widestAxis(int[] indices, int from, int to) {
        int bestAxis = 0;
        double bestSpread = -1.0;
        for (int axis = 0; axis < dimensions; axis++) {
            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            for (int i = from; i < to; i++) {
                double value = points[indices[i]][axis];
                if (value < min) {
                    min = value;
                }
                if (value > max) {
                    max = value;
                }
            }
            double spread = max - min;
            if (spread > bestSpread) {
                bestSpread = spread;
                bestAxis = axis;
            }
        }
        return bestAxis;
    }

    private void sortByAxis(int[] indices, int from, int to, int axis) {
        Integer[] boxed = new Integer[to - from];
        for (int i = from; i < to; i++) {
            boxed[i - from] = indices[i];
        }
        Arrays.sort(boxed, (a, b) -> {
            int byValue = Double.compare(points[a][axis], points[b][axis]);
            return byValue != 0 ? byValue : Integer.compare(a, b);
        });
        for (int i = from; i < to; i++) {
            indices[i] = boxed[i - from];
        }
    }

    private void search(Node node, double[] query, int k, PriorityQueue<Neighbor> heap) {
        if (node.leaf) {
            for (int index : node.indices) {
                offer(heap, new Neighbor(distance(query, points[index]), index), k);
            }
            return;
        }

        double difference = query[node.axis] - node.split;
        Node near = difference < 0 ? node.left : node.right;
        Node far = difference < 0 ? node.right : node.left;

        search(near, query, k, heap);

        double worst = heap.size() < k ? Double.POSITIVE_INFINITY : heap.peek().distance;
        if (difference * difference <= worst * worst) {
            search(far, query, k, heap);
        }
    }

    private static void offer(PriorityQueue<Neighbor> heap, Neighbor candidate, int k) {
        if (heap.size() < k) {
            heap.add(candidate);
        } else if (candidate.distance < heap.peek().distance) {
            heap.poll();
            heap.add(candidate);
        }
    }

    private double distance(double[] a, double[] b) {
        double sum = 0.0;
        for (int d = 0; d < dimensions; d++) {
            double diff = a[d] - b[d];
            sum += diff * diff;
        }
        return Math.sqrt(sum);
    }

    private record Neighbor(double distance, int index) {
    }

    private static final class Node {
        private final boolean leaf;
        private final int[] indices;
        private final int axis;
        private final double split;
        private final Node left;
        private final Node right;

        private Node(boolean leaf, int[] indices, int axis, double split, Node left, Node right) {
            this.leaf = leaf;
            this.indices = indices;
            this.axis = axis;
            this.split = split;
            this.left = left;
            this.right = right;
        }

        private static Node leaf(int[] indices) {
            return new Node(true, indices, -1, 0.0, null, null);
        }

        private static Node split(int axis, double split, Node left, Node right) {
            return new Node(false, null, axis, split, left, right);
        }
    }
}
