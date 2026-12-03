package com.rescue.sim;

import com.rescue.sim.Agent.Role;
import com.rescue.sim.Grid.T;
import com.rescue.sim.Pathfinder.Algo;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import javafx.util.Duration;
import java.util.List;

public class MainApp extends Application {
    static final int ROWS = 22, COLS = 32, CS = 26;
    private Simulation sim = new Simulation(ROWS, COLS);
    private final Canvas canvas = new Canvas(COLS * CS, ROWS * CS);
    private final ComboBox<String> tool = new ComboBox<>();
    private final ComboBox<Algo> algoBox = new ComboBox<>();
    private final CheckBox safeBox = new CheckBox("Show safe zone");
    private final CheckBox pathBox = new CheckBox("Show routes");
    private final Label stats = new Label();
    private final Button runBtn = new Button("Run");
    private Timeline timeline;

    @Override
    public void start(Stage stage) {
        tool.getItems().addAll("Wall", "Fire", "Exit", "Civilian", "Rescuer", "Victim", "Erase");
        tool.setValue("Wall");
        algoBox.getItems().addAll(Algo.values());
        algoBox.setValue(Algo.ASTAR);
        algoBox.setOnAction(e -> sim.algo = algoBox.getValue());
        safeBox.setSelected(true); pathBox.setSelected(true);
        safeBox.setOnAction(e -> draw()); pathBox.setOnAction(e -> draw());

        Button step = new Button("Step"), reset = new Button("Reset"), random = new Button("Random scenario"),
               clear = new Button("Clear map"), save = new Button("Save to DB"), hist = new Button("History");
        runBtn.setOnAction(e -> toggleRun());
        step.setOnAction(e -> tickOnce());
        reset.setOnAction(e -> { stopSim(); sim.reset(); draw(); });
        random.setOnAction(e -> { stopSim(); sim.randomScenario(); sim.algo = algoBox.getValue(); draw(); });
        clear.setOnAction(e -> { stopSim(); sim = new Simulation(ROWS, COLS); sim.algo = algoBox.getValue(); draw(); });
        save.setOnAction(e -> dbTask(() -> "Saved as scenario #" + Db.saveRun(sim, "Scenario " + System.currentTimeMillis())));
        hist.setOnAction(e -> dbTask(Db::history));

        HBox bar = new HBox(8, new Label("Tool:"), tool, new Label("Algorithm:"), algoBox, runBtn, step, reset,
                random, clear, save, hist, safeBox, pathBox);
        bar.setPadding(new Insets(8));
        bar.setStyle("-fx-background-color: #f5f5f7; -fx-border-color: #dcdce0; -fx-border-width: 0 0 1 0; -fx-alignment: center-left;");
        stats.setFont(Font.font("Monospaced", 13));
        stats.setPadding(new Insets(8));
        stats.setStyle("-fx-background-color: #f5f5f7; -fx-border-color: #dcdce0; -fx-border-width: 1 0 0 0; -fx-text-fill: #1a1a1a;");

        canvas.setOnMousePressed(this::paint);
        canvas.setOnMouseDragged(this::paint);

        timeline = new Timeline(new KeyFrame(Duration.millis(150), e -> tickOnce()));
        timeline.setCycleCount(Timeline.INDEFINITE);

        StackPane centerPane = new StackPane(canvas);
        centerPane.setPadding(new Insets(16));
        centerPane.setStyle("-fx-background-color: #1e1e24;");

        BorderPane root = new BorderPane(centerPane);
        root.setTop(bar); root.setBottom(stats);
        stage.setTitle("Disaster Evacuation & Multi-Agent Rescue Simulator");
        stage.setScene(new Scene(root));
        stage.show();
        draw();
    }

    private void toggleRun() {
        if (timeline.getStatus() == Timeline.Status.RUNNING) stopSim();
        else { sim.algo = algoBox.getValue(); timeline.play(); runBtn.setText("Pause"); }
    }
    private void stopSim() { timeline.stop(); runBtn.setText("Run"); }
    private void tickOnce() {
        sim.tick();
        if (sim.finished()) stopSim();
        draw();
    }

    private void paint(MouseEvent e) {
        if (sim.tick > 0) return;               // editing is only allowed before the run starts
        int c = (int) (e.getX() / CS), r = (int) (e.getY() / CS);
        if (!sim.grid.in(r, c)) return;
        Pos p = new Pos(r, c);
        sim.startGrid = null;                   // scenario changed -> new snapshot on next run
        switch (tool.getValue()) {
            case "Wall" -> sim.paint(p, T.WALL);
            case "Fire" -> sim.paint(p, T.FIRE);
            case "Exit" -> sim.paint(p, T.EXIT);
            case "Erase" -> sim.paint(p, T.FREE);
            case "Civilian" -> sim.addAgent(Role.CIVILIAN, p);
            case "Rescuer" -> sim.addAgent(Role.RESCUER, p);
            case "Victim" -> sim.addVictim(p);
        }
        draw();
    }

    private void dbTask(java.util.concurrent.Callable<String> job) {
        new Thread(() -> {
            String msg;
            try { msg = job.call(); } catch (Exception ex) { msg = "Database error: " + ex.getMessage() + "\n\nThe embedded H2 database is stored in ~/.rescue-sim/. Close any other running copy of this app and try again."; }
            String m = msg;
            javafx.application.Platform.runLater(() -> new Alert(Alert.AlertType.INFORMATION, m).showAndWait());
        }).start();
    }

    private void draw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        boolean[][] safe = safeBox.isSelected() ? sim.grid.safeZone() : null;
        for (int r = 0; r < ROWS; r++) for (int c = 0; c < COLS; c++) {
            Pos p = new Pos(r, c);
            Color col = switch (sim.grid.get(p)) {
                case FREE -> (safe != null && safe[r][c]) ? Color.web("#d8f0d2") : Color.web("#f4f4f0");
                case WALL -> Color.web("#4a4a52");
                case FIRE -> Color.web("#e8431c");
                case EXIT -> Color.web("#f2b705");
            };
            g.setFill(col); g.fillRect(c * CS, r * CS, CS, CS);
            g.setStroke(Color.web("#dcdcd6")); g.strokeRect(c * CS, r * CS, CS, CS);
            if (sim.grid.get(p) == T.EXIT) { g.setFill(Color.BLACK); g.fillText("EXIT", c * CS + 2, r * CS + CS / 2 + 4); }
        }
        if (pathBox.isSelected()) {
            for (Agent a : sim.agents) {
                if (!a.alive || a.done || a.path.isEmpty()) continue;
                g.setStroke(a.role == Role.RESCUER ? Color.web("#1b9e5a") : Color.web("#2f6fdb"));
                g.setLineWidth(2.0);
                double x = a.pos.c() * CS + CS / 2.0, y = a.pos.r() * CS + CS / 2.0;
                for (Pos q : a.path) {
                    if (!sim.grid.passable(q)) break;
                    double nx = q.c() * CS + CS / 2.0, ny = q.r() * CS + CS / 2.0;
                    g.strokeLine(x, y, nx, ny); x = nx; y = ny;
                }
                g.setLineWidth(1);
            }
        }
        for (Simulation.Victim v : sim.victims) {
            if (v.rescued) continue;
            g.setFill(v.dead ? Color.GRAY : switch (v.severity) { case 3 -> Color.web("#c2185b"); case 2 -> Color.web("#ef6c00"); default -> Color.web("#f9a825"); });
            g.fillRect(v.pos.c() * CS + 5, v.pos.r() * CS + 5, CS - 10, CS - 10);
            g.setFill(Color.WHITE); g.fillText(String.valueOf(v.severity), v.pos.c() * CS + CS / 2.0 - 3, v.pos.r() * CS + CS / 2.0 + 4);
        }
        for (Agent a : sim.agents) {
            if (a.done) continue;
            if (!a.alive) {
                double cx = a.pos.c() * CS + CS / 2.0;
                double cy = a.pos.r() * CS + CS / 2.0;
                g.setFill(Color.web("#616161"));
                g.fillOval(a.pos.c() * CS + 4, a.pos.r() * CS + 4, CS - 8, CS - 8);
                g.setStroke(Color.WHITE);
                g.setLineWidth(1.5);
                g.strokeLine(cx - 3, cy - 3, cx + 3, cy + 3);
                g.strokeLine(cx + 3, cy - 3, cx - 3, cy + 3);
                g.setLineWidth(1);
                continue;
            }
            Color base = a.role == Role.RESCUER ? Color.web("#1b9e5a") : Color.web("#2f6fdb");
            g.setFill(base);
            g.fillOval(a.pos.c() * CS + 4, a.pos.r() * CS + 4, CS - 8, CS - 8);
            if (a.carrying) { g.setStroke(Color.web("#c2185b")); g.setLineWidth(3); g.strokeOval(a.pos.c() * CS + 4, a.pos.r() * CS + 4, CS - 8, CS - 8); g.setLineWidth(1); }
        }
        long pending = sim.victims.stream().filter(v -> !v.rescued && !v.dead).count();
        String status = "";
        if (sim.finished()) {
            if (pending == 0 && sim.casualties == 0) status = " | COMPLETED (ALL SAVED)";
            else if (pending == 0) status = " | COMPLETED";
            else status = " | FINISHED (NO VIABLE ROUTE)";
        }
        stats.setText(String.format(
            "Tick %d | Evacuated %d/%d | Rescued %d/%d (pending %d) | Casualties %d | Conflicts avoided %d | Re-routes %d | Nodes expanded %d%s",
            sim.tick, sim.evacuated, sim.totalCivilians(), sim.rescued, sim.victims.size(), pending,
            sim.casualties, sim.conflicts, sim.replans, sim.nodesExpanded, status));
    }

    public static void main(String[] args) { launch(args); }
}
