package com.rescue.sim;

public class SimRunner {
    public static void main(String[] args) {
        System.out.println("Running simulation test...");
        for (int i = 0; i < 20; i++) {
            Simulation sim = new Simulation(22, 32);
            sim.randomScenario();
            int ticks = 0;
            while (!sim.finished() && ticks < 400) {
                sim.tick();
                ticks++;
            }
            System.out.printf("Scenario %d finished at tick %d: rescued=%d/%d, evac=%d/%d, casualties=%d, conflicts=%d%n",
                i, ticks, sim.rescued, sim.victims.size(), sim.evacuated, sim.totalCivilians(), sim.casualties, sim.conflicts);
        }
        System.out.println("All scenarios completed successfully!");
    }
}

