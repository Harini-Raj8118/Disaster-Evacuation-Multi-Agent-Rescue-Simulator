package com.rescue.sim;

import java.util.*;

/** The disaster map: a graph where each passable cell is a node. */
public class Grid {
    public enum T { FREE, WALL, FIRE, EXIT }
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    public final int rows, cols;
    private final T[][] cells;

    @SuppressWarnings("unchecked")
    public Grid(int rows, int cols) {
        this.rows = rows; this.cols = cols;
        cells = (T[][]) new T[rows][cols];
        for (T[] row : cells) Arrays.fill(row, T.FREE);
    }
    public Grid copy() {
        Grid g = new Grid(rows, cols);
        for (int r = 0; r < rows; r++) g.cells[r] = cells[r].clone();
        return g;
    }
    public boolean in(int r, int c) { return r >= 0 && c >= 0 && r < rows && c < cols; }
    public T get(Pos p) { return cells[p.r()][p.c()]; }
    public void set(Pos p, T t) { cells[p.r()][p.c()] = t; }
    public boolean passable(Pos p) {
        return in(p.r(), p.c()) && cells[p.r()][p.c()] != T.WALL && cells[p.r()][p.c()] != T.FIRE;
    }
    public List<Pos> neighbors(Pos p) {
        List<Pos> out = new ArrayList<>(4);
        for (int[] d : DIRS) {
            Pos n = new Pos(p.r() + d[0], p.c() + d[1]);
            if (passable(n)) out.add(n);
        }
        return out;
    }
    public boolean nearFire(Pos p) {
        for (int[] d : DIRS) {
            int r = p.r() + d[0], c = p.c() + d[1];
            if (in(r, c) && cells[r][c] == T.FIRE) return true;
        }
        return false;
    }
    /** Dijkstra / A* edge cost: cells next to fire are dangerous, so they cost significantly more. */
    public double cost(Pos p) { return nearFire(p) ? 15.0 : 1.0; }

    public List<Pos> exits() {
        List<Pos> out = new ArrayList<>();
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++)
            if (cells[r][c] == T.EXIT) out.add(new Pos(r, c));
        return out;
    }
    /** Safe zone: cells connected to an exit and at least 3 steps away from any fire. */
    public boolean[][] safeZone() {
        int[][] fd = new int[rows][cols];
        for (int[] row : fd) Arrays.fill(row, Integer.MAX_VALUE);
        Deque<Pos> q = new ArrayDeque<>();
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++)
            if (cells[r][c] == T.FIRE) { fd[r][c] = 0; q.add(new Pos(r, c)); }
        while (!q.isEmpty()) {
            Pos u = q.poll();
            for (int[] d : DIRS) {
                int r = u.r() + d[0], c = u.c() + d[1];
                if (in(r, c) && fd[r][c] == Integer.MAX_VALUE) { fd[r][c] = fd[u.r()][u.c()] + 1; q.add(new Pos(r, c)); }
            }
        }
        boolean[][] safe = new boolean[rows][cols];
        Deque<Pos> bq = new ArrayDeque<>(exits());
        Set<Pos> seen = new HashSet<>(bq);
        while (!bq.isEmpty()) {
            Pos u = bq.poll();
            if (fd[u.r()][u.c()] >= 3) safe[u.r()][u.c()] = true;
            for (Pos n : neighbors(u)) if (seen.add(n)) bq.add(n);
        }
        return safe;
    }
    public String serialize() {
        StringBuilder sb = new StringBuilder();
        for (T[] row : cells) {
            for (T t : row) sb.append(switch (t) { case FREE -> '.'; case WALL -> '#'; case FIRE -> 'F'; case EXIT -> 'E'; });
            sb.append('\n');
        }
        return sb.toString();
    }
}
