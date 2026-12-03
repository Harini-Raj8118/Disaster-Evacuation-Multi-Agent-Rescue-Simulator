package com.rescue.sim;

import java.util.*;

/** BFS, Dijkstra and A* on the Grid graph. Returns the path WITHOUT the start cell, or null if unreachable. */
public class Pathfinder {
    public enum Algo {
        ASTAR("A* (Heuristic)"),
        DIJKSTRA("Dijkstra (Weighted)"),
        BFS("BFS (Breadth-First)");

        private final String label;
        Algo(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }
    public static int lastExpanded = 0;

    private record Node(Pos p, double f) {}

    public static List<Pos> find(Algo algo, Grid g, Pos start, Pos goal) {
        lastExpanded = 0;
        if (start.equals(goal)) return new ArrayList<>();
        Map<Pos, Pos> prev = new HashMap<>();
        if (algo == Algo.BFS) {
            Deque<Pos> q = new ArrayDeque<>();
            Set<Pos> seen = new HashSet<>();
            q.add(start); seen.add(start);
            while (!q.isEmpty()) {
                Pos u = q.poll(); lastExpanded++;
                if (u.equals(goal)) return build(prev, start, goal);
                for (Pos v : g.neighbors(u)) if (seen.add(v)) { prev.put(v, u); q.add(v); }
            }
            return null;
        }
        Map<Pos, Double> dist = new HashMap<>();
        PriorityQueue<Node> pq = new PriorityQueue<>(Comparator.comparingDouble(Node::f));
        Set<Pos> closed = new HashSet<>();
        dist.put(start, 0.0);
        pq.add(new Node(start, h(algo, start, goal)));
        while (!pq.isEmpty()) {
            Pos u = pq.poll().p();
            if (!closed.add(u)) continue;
            lastExpanded++;
            if (u.equals(goal)) return build(prev, start, goal);
            for (Pos v : g.neighbors(u)) {
                double nd = dist.get(u) + g.cost(v);
                if (nd < dist.getOrDefault(v, Double.MAX_VALUE)) {
                    dist.put(v, nd); prev.put(v, u);
                    pq.add(new Node(v, nd + h(algo, v, goal)));
                }
            }
        }
        return null;
    }
    private static double h(Algo a, Pos p, Pos goal) { return a == Algo.ASTAR ? p.manhattan(goal) : 0; }

    private static List<Pos> build(Map<Pos, Pos> prev, Pos start, Pos goal) {
        LinkedList<Pos> path = new LinkedList<>();
        for (Pos p = goal; !p.equals(start); p = prev.get(p)) path.addFirst(p);
        return path;
    }
    /** Best path from start to any of the goals (shortest by cell count). */
    public static List<Pos> best(Algo algo, Grid g, Pos start, List<Pos> goals) {
        List<Pos> best = null; int expanded = 0;
        for (Pos goal : goals) {
            List<Pos> p = find(algo, g, start, goal);
            expanded += lastExpanded;
            if (p != null && (best == null || p.size() < best.size())) best = p;
        }
        lastExpanded = expanded;
        return best;
    }
}
