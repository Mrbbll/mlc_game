package com.mlc.mlcgames.clash.map;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** 按人数筛选候选地图（最多 3 张），管理大厅投票并按 weight 加权解决平票。 */
public final class MapSelector {
    private final List<MapTemplate> candidates = new ArrayList<>();
    private final Map<UUID, String> votes = new LinkedHashMap<>();

    public List<MapTemplate> pickAllEnabled(MapRegistry registry) {
        candidates.clear();
        votes.clear();
        List<MapTemplate> pool = new ArrayList<>(registry.enabledMaps());
        pool.sort(java.util.Comparator.comparing(MapTemplate::id, String.CASE_INSENSITIVE_ORDER));
        candidates.addAll(pool);
        return List.copyOf(candidates);
    }

    public List<MapTemplate> pickCandidates(MapRegistry registry, int playerCount, int maxChoices) {
        if (maxChoices <= 0) {
            return pickAllEnabled(registry);
        }
        candidates.clear();
        votes.clear();
        List<MapTemplate> pool = new ArrayList<>(registry.enabledMapsFor(playerCount));
        if (pool.isEmpty()) {
            pool.addAll(registry.enabledMaps());
        }
        int target = Math.min(maxChoices, pool.size());
        for (int i = 0; i < target; i++) {
            MapTemplate chosen = pickWeighted(pool);
            candidates.add(chosen);
            pool.remove(chosen);
        }
        return List.copyOf(candidates);
    }

    public List<MapTemplate> candidates() {
        return List.copyOf(candidates);
    }

    public boolean vote(UUID playerId, String mapId) {
        boolean exists = candidates.stream().anyMatch(m -> m.id().equalsIgnoreCase(mapId));
        if (!exists) return false;
        votes.put(playerId, mapId.toLowerCase());
        return true;
    }

    public int voteCount(String mapId) {
        String key = mapId.toLowerCase();
        int count = 0;
        for (String v : votes.values()) {
            if (key.equals(v)) count++;
        }
        return count;
    }

    public String playerVote(UUID playerId) {
        return votes.get(playerId);
    }

    public MapTemplate finalizeWinner() {
        if (candidates.isEmpty()) return null;
        int maxVotes = -1;
        List<MapTemplate> leaders = new ArrayList<>();
        for (MapTemplate m : candidates) {
            int c = voteCount(m.id());
            if (c > maxVotes) {
                maxVotes = c;
                leaders.clear();
                leaders.add(m);
            } else if (c == maxVotes) {
                leaders.add(m);
            }
        }
        return leaders.size() == 1 ? leaders.getFirst() : pickWeighted(leaders);
    }

    public void clear() {
        candidates.clear();
        votes.clear();
    }

    private MapTemplate pickWeighted(List<MapTemplate> pool) {
        int total = 0;
        for (MapTemplate m : pool) total += Math.max(1, m.matchmaking().weight());
        int roll = ThreadLocalRandom.current().nextInt(total);
        int acc = 0;
        for (MapTemplate m : pool) {
            acc += Math.max(1, m.matchmaking().weight());
            if (roll < acc) return m;
        }
        return pool.getFirst();
    }
}
