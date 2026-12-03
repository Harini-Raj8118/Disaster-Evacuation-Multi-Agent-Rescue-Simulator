package com.rescue.sim;

import java.util.*;

public class Agent {
    public enum Role { CIVILIAN, RESCUER }
    public final int id;
    public final Role role;
    public Pos pos;
    public final Deque<Pos> path = new ArrayDeque<>();
    public Simulation.Victim target;
    public boolean carrying, alive = true, done = false;
    public int waitCount = 0;

    public Agent(int id, Role role, Pos pos) { this.id = id; this.role = role; this.pos = pos; }
    public Agent copy() { return new Agent(id, role, pos); }
}
