package structures;

import java.util.Objects;

public final class ChainingHashTable<K, V> {

    private static final int DEFAULT_CAPACITY = 16;
    private static final double LOAD_FACTOR = 0.75;

    private Node<K, V>[] buckets;
    private int size;
    private int capacity;

    @SuppressWarnings("unchecked")
    public ChainingHashTable() {
        this.capacity = DEFAULT_CAPACITY;
        this.buckets = (Node<K, V>[]) new Node[DEFAULT_CAPACITY];
    }

    public V put(K key, V value) {
        int hash = hash(key);
        int index = index(hash, capacity);
        for (Node<K, V> node = buckets[index]; node != null; node = node.next) {
            if (node.hash == hash && Objects.equals(node.key, key)) {
                V previous = node.value;
                node.value = value;
                return previous;
            }
        }
        buckets[index] = new Node<>(hash, key, value, buckets[index]);
        size++;
        if (size > capacity * LOAD_FACTOR) {
            resize();
        }
        return null;
    }

    public V get(K key) {
        int hash = hash(key);
        for (Node<K, V> node = buckets[index(hash, capacity)]; node != null; node = node.next) {
            if (node.hash == hash && Objects.equals(node.key, key)) {
                return node.value;
            }
        }
        return null;
    }

    private void resize() {
        int newCapacity = capacity * 2;
        Node<K, V>[] resized = newArray(newCapacity);
        for (Node<K, V> head : buckets) {
            for (Node<K, V> node = head; node != null; ) {
                Node<K, V> next = node.next;
                int index = index(node.hash, newCapacity);
                node.next = resized[index];
                resized[index] = node;
                node = next;
            }
        }
        buckets = resized;
        capacity = newCapacity;
    }

    @SuppressWarnings("unchecked")
    private Node<K, V>[] newArray(int length) {
        return (Node<K, V>[]) new Node[length];
    }

    private static int hash(Object key) {
        int h = key == null ? 0 : key.hashCode();
        return h ^ (h >>> 16);
    }

    private static int index(int hash, int capacity) {
        return (hash & 0x7FFFFFFF) % capacity;
    }

    private static final class Node<K, V> {
        private final int hash;
        private final K key;
        private V value;
        private Node<K, V> next;

        private Node(int hash, K key, V value, Node<K, V> next) {
            this.hash = hash;
            this.key = key;
            this.value = value;
            this.next = next;
        }
    }
}
