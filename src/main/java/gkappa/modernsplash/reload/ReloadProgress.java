package gkappa.modernsplash.reload;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import cpw.mods.fml.common.ProgressManager;
import cpw.mods.fml.common.ProgressManager.ProgressBar;

public class ReloadProgress {

    private final Map<Class<?>, Long> durations = new HashMap<>();
    private ProgressBar packs;
    private ProgressBar listeners;
    private Class<?> current;
    private long started;
    private long weight;
    private long completed;
    private long total;

    public synchronized void begin(ProgressBar packBar, List<?> reloadListeners) {
        packs = packBar;
        listeners = null;
        completed = 0;
        start(null);
        total = weight + 1;
        for (Object listener : reloadListeners) total += estimate(listener.getClass());
    }

    public synchronized void listeners(ProgressBar bar) {
        listeners = bar;
    }

    public synchronized void enter(Class<?> listener) {
        if (started != 0) finishStage();
        start(listener);
    }

    public synchronized void finishStage() {
        if (started == 0) return;
        durations.put(current, Math.max(1, System.nanoTime() - started));
        completed += weight;
        started = 0;
    }

    public synchronized float fraction() {
        if (total == 0) return 0;
        double partial = 0;
        if (started != 0) {
            // Interpolate only within the current task's budget, learned from previous real reloads.
            if (durations.containsKey(current)) {
                double elapsed = (System.nanoTime() - started) / (double) weight;
                partial = Math.min(0.97, -Math.expm1(-2 * elapsed));
            }
            partial = Math.max(partial, reportedSteps());
        }
        return (float) Math.min(0.999, (completed + partial * weight) / total);
    }

    private void start(Class<?> type) {
        current = type;
        weight = estimate(type);
        started = System.nanoTime();
    }

    private long estimate(Class<?> type) {
        return durations.getOrDefault(type, 20000000L);
    }

    private double reportedSteps() {
        if (listeners == null) {
            // Forge's last pack step includes all pre-listener hooks.
            return completedSteps(packs) / (double) Math.max(1, packs.getSteps()) * 0.1;
        }
        Iterator<ProgressBar> bars = ProgressManager.barIterator();
        while (bars.hasNext()) {
            if (bars.next() == listeners) {
                double fraction = 0;
                double scale = 1;
                while (bars.hasNext()) {
                    ProgressBar child = bars.next();
                    scale /= Math.max(1, child.getSteps());
                    fraction += completedSteps(child) * scale;
                }
                return fraction;
            }
        }
        return 0;
    }

    private static int completedSteps(ProgressBar bar) {
        // Forge announces a step before executing it.
        return Math.max(0, bar.getStep() - 1);
    }
}
