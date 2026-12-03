package com.rescue.sim;

import com.rescue.sim.Agent.Role;
import com.rescue.sim.Grid.T;
import com.rescue.sim.Pathfinder.Algo;
import java.util.*;

/** Simulation engine: fire spread, task prioritisation, multi-agent movement, cell reservation, metrics. */
public class Simulation {
    public static class Victim {
        public final Pos pos; public final int severity;
        public boolean assigned, rescued, dead;
        public Victim(Pos pos, int severity) { this.pos = pos; this.severity = severity; }
    }

    public Grid grid;
    public List<Agent> agents = new ArrayList<>();
    public List<Victim> victims = new ArrayList<>();
    public Algo algo = Algo.ASTAR;
    public int tick, rescued, evacuated, casualties, conflicts, replans, nodesExpanded;
    public double fireSpreadProb = 0.35;           // chance per fire neighbour every 3 ticks
    private int nextId = 1, idle = 0;
    private final Random rnd = new Random();

    // snapshot taken when the run starts, so Reset restores the initial scenario
    public Grid startGrid; public List<Agent> startAgents; public List<Victim> startVictims;
    public final int rows, cols;

    public Simulation(int rows, int cols) { this.rows = rows; this.cols = cols; grid = new Grid(rows, cols); }

    // ---------- scenario editing ----------
    public void paint(Pos p, T t) {
        removeEntities(p);
        grid.set(p, t);
    }
    public void removeEntities(Pos p) {
        agents.removeIf(a -> a.pos.equals(p));
        victims.removeIf(v -> v.pos.equals(p));
    }
    public void addAgent(Role role, Pos p) {
        if (!grid.passable(p) || agents.stream().anyMatch(a -> a.pos.equals(p))) return;
        agents.add(new Agent(nextId++, role, p));
    }
    public void addVictim(Pos p) {
        if (!grid.passable(p) || victims.stream().anyMatch(v -> v.pos.equals(p))) return;
        victims.add(new Victim(p, 1 + rnd.nextInt(3)));
    }
    public void randomScenario() {
        grid = new Grid(rows, cols); agents.clear(); victims.clear(); nextId = 1; resetStats(); startGrid = null;
        for (int i = 0; i < rows * cols * 0.14; i++) grid.set(new Pos(rnd.nextInt(rows), rnd.nextInt(cols)), T.WALL);
        grid.set(new Pos(0, cols / 2), T.EXIT); grid.set(new Pos(rows - 1, cols / 3), T.EXIT); grid.set(new Pos(rows / 2, cols - 1), T.EXIT);
        for (int i = 0; i < 2; i++) grid.set(new Pos(2 + rnd.nextInt(rows - 4), 2 + rnd.nextInt(cols - 4)), T.FIRE);
        for (int i = 0; i < 10; i++) addAgent(Role.CIVILIAN, randomFree());
        for (int i = 0; i < 3; i++) addAgent(Role.RESCUER, randomFree());
        for (int i = 0; i < 5; i++) addVictim(randomFree());
    }
    private Pos randomFree() {
        List<Pos> exits = grid.exits();
        for (int i = 0; i < 1000; i++) {
            Pos p = new Pos(rnd.nextInt(rows), rnd.nextInt(cols));
            if (grid.get(p) == T.FREE && agents.stream().noneMatch(a -> a.pos.equals(p)) && victims.stream().noneMatch(v -> v.pos.equals(p))) {
                if (exits.isEmpty() || Pathfinder.best(Algo.BFS, grid, p, exits) != null) return p;
            }
        }
        return new Pos(1, 1);
    }
    private void resetStats() { idle = 0; tick = rescued = evacuated = casualties = conflicts = replans = nodesExpanded = 0; }

    // ---------- run control ----------
    public void snapshot() {
        startGrid = grid.copy();
        startAgents = new ArrayList<>(); for (Agent a : agents) startAgents.add(a.copy());
        startVictims = new ArrayList<>(); for (Victim v : victims) startVictims.add(new Victim(v.pos, v.severity));
    }
    public void reset() {
        if (startGrid == null) return;
        grid = startGrid.copy();
        agents = new ArrayList<>(); for (Agent a : startAgents) agents.add(a.copy());
        victims = new ArrayList<>(); for (Victim v : startVictims) victims.add(new Victim(v.pos, v.severity));
        resetStats();
    }
    public boolean finished() {
        if (tick == 0) return false;
        boolean evacDone = agents.stream().filter(a -> a.role == Role.CIVILIAN).allMatch(a -> a.done || !a.alive);
        boolean victimsDone = victims.stream().allMatch(v -> v.rescued || v.dead);
        boolean rescuersDone = agents.stream().filter(a -> a.role == Role.RESCUER).allMatch(a -> a.done || !a.alive);
        if (evacDone && victimsDone && rescuersDone) return true;
        boolean noReachableVictims = victims.stream().noneMatch(v -> !v.rescued && !v.dead && isReachable(v));
        if (evacDone && noReachableVictims && rescuersDone) return true;
        return idle >= 40;
    }
    private boolean isReachable(Victim v) {
        if (!grid.passable(v.pos)) return false;
        for (Agent a : agents) {
            if (a.role == Role.RESCUER && a.alive && !a.done) {
                if (Pathfinder.find(algo, grid, a.pos, v.pos) != null) return true;
            }
        }
        return false;
    }
    public long totalCivilians() { return agents.stream().filter(a -> a.role == Role.CIVILIAN).count(); }

    // ---------- one simulation step ----------
    public void tick() {
        if (tick == 0 && startGrid == null) snapshot();
        tick++;
        if (tick % 3 == 0) spreadFire();

        for (Agent a : agents) if (a.alive && !a.done && grid.get(a.pos) == T.FIRE) {
            a.alive = false; casualties++;
            if (a.target != null && !a.carrying) a.target.assigned = false;
            if (a.carrying) { a.target.dead = true; casualties++; }
            a.path.clear();
        }
        for (Victim v : victims) if (!v.dead && !v.rescued && grid.get(v.pos) == T.FIRE) { v.dead = true; casualties++; }

        // Invalidate any route that now cuts across fire or walls
        for (Agent a : agents) {
            if (a.alive && !a.done && !a.path.isEmpty()) {
                if (a.path.stream().anyMatch(p -> !grid.passable(p))) {
                    a.path.clear();
                    plan(a);
                }
            }
        }

        Set<Pos> occupied = new HashSet<>();
        Map<Pos, Agent> agentAt = new HashMap<>();
        for (Agent a : agents) if (a.alive && !a.done && grid.get(a.pos) != T.EXIT) {
            occupied.add(a.pos);
            agentAt.put(a.pos, a);
        }

        int before = Objects.hash(agents.stream().map(a -> a.pos).toList()) + rescued + evacuated;
        for (Agent a : agents) if (a.alive && !a.done) step(a, occupied, agentAt);
        int after = Objects.hash(agents.stream().map(a -> a.pos).toList()) + rescued + evacuated;
        idle = (before == after) ? idle + 1 : 0;
    }

    private void spreadFire() {
        List<Pos> ignite = new ArrayList<>();
        for (int r = 0; r < grid.rows; r++) for (int c = 0; c < grid.cols; c++) {
            Pos p = new Pos(r, c);
            if (grid.get(p) != T.FREE) continue;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int rr = r + d[0], cc = c + d[1];
                if (grid.in(rr, cc) && grid.get(new Pos(rr, cc)) == T.FIRE && rnd.nextDouble() < fireSpreadProb / 4) { ignite.add(p); break; }
            }
        }
        for (Pos p : ignite) grid.set(p, T.FIRE);
    }

    private int priority(Agent a) {
        if (a.carrying) return 100;
        if (a.role == Role.RESCUER && a.target != null) return 80;
        if (a.role == Role.CIVILIAN) return 50;
        return 20;
    }

    private List<Pos> planDetour(Agent a, Set<Pos> occupied) {
        List<Pos> goals;
        if (a.role == Role.CIVILIAN || a.carrying) goals = grid.exits();
        else if (a.target != null) goals = List.of(a.target.pos);
        else goals = grid.exits();

        Grid temp = grid.copy();
        for (Pos occ : occupied) {
            if (!occ.equals(a.pos) && !goals.contains(occ)) temp.set(occ, T.WALL);
        }
        List<Pos> detour = Pathfinder.best(algo, temp, a.pos, goals);
        nodesExpanded += Pathfinder.lastExpanded;
        replans++;
        return detour;
    }

    private Pos findYieldSpot(Agent a, Set<Pos> occupied, Pos blockedNext) {
        for (Pos n : grid.neighbors(a.pos)) {
            if (!occupied.contains(n) && !n.equals(blockedNext) && grid.get(n) != T.FIRE && !grid.nearFire(n)) return n;
        }
        for (Pos n : grid.neighbors(a.pos)) {
            if (!occupied.contains(n) && !n.equals(blockedNext) && grid.get(n) != T.FIRE) return n;
        }
        return null;
    }

    private void step(Agent a, Set<Pos> occupied, Map<Pos, Agent> agentAt) {
        if (a.role == Role.RESCUER && a.target == null) assign(a);
        if (a.path.isEmpty()) {
            arrival(a);
            if (a.done) { occupied.remove(a.pos); agentAt.remove(a.pos); return; }
            if (a.path.isEmpty()) plan(a);
        }
        if (a.path.isEmpty()) return;

        Pos next = a.path.peek();
        if (occupied.contains(next)) {
            conflicts++;
            a.waitCount++;
            Agent other = agentAt.get(next);

            // Replan a detour around occupied positions if blocked
            if (a.waitCount >= 1) {
                List<Pos> detour = planDetour(a, occupied);
                if (detour != null && !detour.isEmpty() && !occupied.contains(detour.get(0))) {
                    a.path.clear();
                    a.path.addAll(detour);
                    next = a.path.peek();
                    a.waitCount = 0;
                }
            }

            // If still blocked: lower priority agent yields to break deadlock
            if (occupied.contains(next)) {
                if (other != null && priority(a) <= priority(other)) {
                    Pos side = findYieldSpot(a, occupied, next);
                    if (side != null) {
                        occupied.remove(a.pos);
                        agentAt.remove(a.pos);
                        a.pos = side;
                        if (grid.get(a.pos) != T.EXIT) {
                            occupied.add(a.pos);
                            agentAt.put(a.pos, a);
                        }
                        a.path.clear();
                        a.waitCount = 0;
                        return;
                    }
                }
                return;
            }
        }

        occupied.remove(a.pos);
        agentAt.remove(a.pos);
        a.pos = a.path.poll();
        a.waitCount = 0;
        if (grid.get(a.pos) != T.EXIT) {
            occupied.add(a.pos);
            agentAt.put(a.pos, a);
        }
        if (a.path.isEmpty()) arrival(a);
    }

    private void arrival(Agent a) {
        if (a.role == Role.CIVILIAN) {
            if (grid.get(a.pos) == T.EXIT) { a.done = true; evacuated++; }
        } else if (a.role == Role.RESCUER) {
            if (a.target != null) {
                if (!a.carrying && a.pos.equals(a.target.pos)) {
                    a.carrying = true;
                    plan(a);
                } else if (a.carrying && grid.get(a.pos) == T.EXIT) {
                    a.target.rescued = true;
                    rescued++;
                    a.target = null;
                    a.carrying = false;
                    assign(a);
                    if (a.target == null) plan(a);
                }
            } else if (grid.get(a.pos) == T.EXIT && victims.stream().allMatch(v -> v.rescued || v.dead)) {
                a.done = true;
            }
        }
    }

    /** Task prioritisation: PriorityQueue ordered by severity (high first), then distance. */
    private void assign(Agent a) {
        if (a.target != null && a.target.dead) { a.target = null; a.carrying = false; a.path.clear(); }
        if (a.target != null) return;
        PriorityQueue<Victim> pq = new PriorityQueue<>(
            Comparator.<Victim>comparingInt(v -> -v.severity).thenComparingInt(v -> v.pos.manhattan(a.pos)));
        for (Victim v : victims) if (!v.assigned && !v.rescued && !v.dead) pq.add(v);

        while (!pq.isEmpty()) {
            Victim v = pq.poll();
            List<Pos> p = Pathfinder.find(algo, grid, a.pos, v.pos);
            if (p != null) {
                v.assigned = true;
                a.target = v;
                a.carrying = false;
                a.path.clear();
                a.path.addAll(p);
                nodesExpanded += Pathfinder.lastExpanded;
                replans++;
                return;
            }
        }
    }

    private void plan(Agent a) {
        List<Pos> goals;
        if (a.role == Role.CIVILIAN || a.carrying) goals = grid.exits();
        else if (a.target != null) goals = List.of(a.target.pos);
        else goals = grid.exits();

        List<Pos> p = Pathfinder.best(algo, grid, a.pos, goals);
        nodesExpanded += Pathfinder.lastExpanded;
        replans++;
        a.path.clear();
        if (p != null) {
            a.path.addAll(p);
        } else {
            if (a.role == Role.RESCUER && a.target != null && !a.carrying) {
                a.target.assigned = false;
                a.target = null;
                assign(a);
            }
        }
    }
}
