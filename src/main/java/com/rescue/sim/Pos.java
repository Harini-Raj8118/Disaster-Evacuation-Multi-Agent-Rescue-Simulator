package com.rescue.sim;

public record Pos(int r, int c) {
    public int manhattan(Pos o) { return Math.abs(r - o.r) + Math.abs(c - o.c); }
}
