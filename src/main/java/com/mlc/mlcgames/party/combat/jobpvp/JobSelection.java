package com.mlc.mlcgames.party.combat.jobpvp;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Per-match choices. Only the game start callback grants equipment. */
final class JobSelection {
    private final List<String> jobs;
    private final String fallback;
    private final Map<UUID, String> choices = new HashMap<>();
    private final Set<UUID> confirmed = new HashSet<>();
    private int ticksLeft;
    private boolean closed;

    JobSelection(List<String> jobs, int seconds) {
        if (jobs.isEmpty() || seconds <= 0) throw new IllegalArgumentException("职业列表和选职时间无效");
        this.jobs = List.copyOf(jobs);
        fallback = jobs.contains("normal") ? "normal" : jobs.getFirst();
        ticksLeft = Math.multiplyExact(seconds, 20);
    }

    List<String> jobs() { return jobs; }
    String fallback() { return fallback; }
    String choice(UUID id) { return choices.get(id); }
    int secondsLeft() { return Math.ceilDiv(ticksLeft, 20); }
    boolean locked(UUID id) { return closed || confirmed.contains(id); }

    boolean preview(UUID id, String job) {
        if (locked(id) || !jobs.contains(job)) return false;
        choices.put(id, job);
        return true;
    }

    boolean confirm(UUID id) {
        return !closed && choices.containsKey(id) && confirmed.add(id);
    }

    boolean advance(Collection<UUID> participants) {
        if (closed) return true;
        if (--ticksLeft > 0 && !confirmed.containsAll(participants)) return false;
        for (UUID id : participants) choices.putIfAbsent(id, fallback);
        closed = true;
        return true;
    }
}
