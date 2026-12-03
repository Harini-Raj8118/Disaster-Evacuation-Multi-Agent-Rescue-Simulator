# Disaster Evacuation & Multi-Agent Rescue Simulator

Java 17+ | JavaFX 21 | embedded H2 database (JDBC) | Maven | BFS / Dijkstra / A*

Standalone desktop app: no database server or install needed. H2 runs inside the app.

## Run in VS Code
1. Install JDK 17 or newer and the **Extension Pack for Java** (VS Code will suggest it).
2. File > Open Folder > select this folder (the one with `pom.xml`). Wait for Maven to import dependencies (needs internet once).
3. Open `src/main/java/com/rescue/sim/Launcher.java` and click **Run** above `main`
   (or press F5 and pick "Run Disaster Rescue Sim").

Alternative from a terminal (needs Maven):
- `mvn javafx:run`
- or build one runnable jar: `mvn package` then `java -jar target/disaster-rescue-sim.jar`

## Using the app
- Pick a tool, click/drag on the grid to draw: Wall, Fire, Exit, Civilian, Rescuer, Victim (severity 1-3 random), Erase.
- Or press "Random scenario". Choose an algorithm, then Run / Step. Reset restores the starting map.
- Blue = civilians (evacuate), green = rescuers (carry victims to exits), squares = victims (number = severity).
- Green-tinted cells = safe zone. Lines = planned routes. Fire spreads; blocked routes are re-planned.

## Database (H2, embedded)
- "Save to DB" stores the scenario, agents, victims, resources, routes and run metrics. "History" shows recent runs and per-algorithm averages.
- The file is created automatically at `~/.rescue-sim/rescue_sim.mv.db` (your home folder). Tables are created on first use; there is no schema to import.
- To use another location set env var `RESCUE_DB_PATH` (path without the `.mv.db` extension).
- Only one copy of the app can open the database file at a time.

## Concepts
- Graph: grid cells are nodes, 4-neighbour edges. Dijkstra/A* edge cost is 5 next to fire, else 1.
- Priority queue: rescuers pick victims by severity, then distance.
- Collision detection + cell reservation: an occupied next cell makes the agent wait (counted as a conflict).
- Metrics: ticks, evacuated, rescued, casualties, conflicts, re-routes, nodes expanded.
