package com.mlc.mlcgames.clash.unit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 轻量级 XZ 空间分桶索引（用于 10v10 无上限高效索敌，严禁 world.getEntities()）。 */
public final class SpatialBucketIndex<T> {
    private final int bucketSize;
    private final Map<Long, List<T>> buckets = new HashMap<>();
    private final Map<T, Long> reverse = new HashMap<>();

    public SpatialBucketIndex(int bucketSize) {
        this.bucketSize = Math.max(2, bucketSize);
    }

    private long key(double x, double z) {
        int bx = Math.floorDiv((int) Math.floor(x), bucketSize);
        int bz = Math.floorDiv((int) Math.floor(z), bucketSize);
        return (((long) bx) << 32) | (bz & 0xffffffffL);
    }

    public void update(T item, double x, double z) {
        long newKey = key(x, z);
        Long oldKey = reverse.get(item);
        if (oldKey != null && oldKey == newKey) return;
        if (oldKey != null) {
            List<T> oldList = buckets.get(oldKey);
            if (oldList != null) {
                oldList.remove(item);
                if (oldList.isEmpty()) buckets.remove(oldKey);
            }
        }
        buckets.computeIfAbsent(newKey, k -> new ArrayList<>()).add(item);
        reverse.put(item, newKey);
    }

    public void remove(T item) {
        Long oldKey = reverse.remove(item);
        if (oldKey == null) return;
        List<T> oldList = buckets.get(oldKey);
        if (oldList != null) {
            oldList.remove(item);
            if (oldList.isEmpty()) buckets.remove(oldKey);
        }
    }

    public List<T> queryRadius(double x, double z, double radius) {
        int minBx = Math.floorDiv((int) Math.floor(x - radius), bucketSize);
        int maxBx = Math.floorDiv((int) Math.floor(x + radius), bucketSize);
        int minBz = Math.floorDiv((int) Math.floor(z - radius), bucketSize);
        int maxBz = Math.floorDiv((int) Math.floor(z + radius), bucketSize);
        List<T> result = new ArrayList<>();
        for (int bx = minBx; bx <= maxBx; bx++) {
            for (int bz = minBz; bz <= maxBz; bz++) {
                long k = (((long) bx) << 32) | (bz & 0xffffffffL);
                List<T> list = buckets.get(k);
                if (list != null) result.addAll(list);
            }
        }
        return result;
    }

    public void clear() {
        buckets.clear();
        reverse.clear();
    }
}
