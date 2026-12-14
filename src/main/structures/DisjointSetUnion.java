package structures;

public final class DisjointSetUnion {

    private final int[] parent;
    private final int[] rank;
    private int components;

    public DisjointSetUnion(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("DisjointSetUnion: size must be positive");
        }
        this.parent = new int[size];
        this.rank = new int[size];
        for (int i = 0; i < size; i++) {
            parent[i] = i;
        }
        this.components = size;
    }

    public int find(int value) {
        int root = value;
        while (parent[root] != root) {
            root = parent[root];
        }
        int current = value;
        while (parent[current] != root) {
            int next = parent[current];
            parent[current] = root;
            current = next;
        }
        return root;
    }

    public boolean union(int first, int second) {
        int rootFirst = find(first);
        int rootSecond = find(second);
        if (rootFirst == rootSecond) {
            return false;
        }
        if (rank[rootFirst] < rank[rootSecond]) {
            int swap = rootFirst;
            rootFirst = rootSecond;
            rootSecond = swap;
        }
        parent[rootSecond] = rootFirst;
        if (rank[rootFirst] == rank[rootSecond]) {
            rank[rootFirst]++;
        }
        components--;
        return true;
    }

    public boolean connected(int first, int second) {
        return find(first) == find(second);
    }

    public int components() {
        return components;
    }
}
