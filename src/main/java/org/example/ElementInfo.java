package org.example;

import java.util.List;

public record ElementInfo(String label, String html, List<Cand> all) {

    public record Cand(String strategy, String xpath, int matches) {}

    /** Only XPaths that matched exactly one element on the live page. */
    public List<Cand> unique() {
        return all.stream().filter(c -> c.matches() == 1).toList();
    }
}