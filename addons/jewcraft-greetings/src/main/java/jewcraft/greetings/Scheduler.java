package jewcraft.greetings;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.IntConsumer;

/** Runs small jobs a number of ticks later, on the server thread (20 ticks = 1 second). */
final class Scheduler {
    private Scheduler() {}
    private record Task(long due, Runnable job) {}
    private static long now;
    private static final List<Task> TASKS = new ArrayList<>();

    static void later(int ticks, Runnable job) { TASKS.add(new Task(now + Math.max(0, ticks), job)); }

    /** Calls step(0), step(1), ... every periodTicks until totalTicks have passed. */
    static void every(int startTicks, int periodTicks, int totalTicks, IntConsumer step) {
        int period = Math.max(1, periodTicks);
        for (int k = 0; k * period <= totalTicks; k++) {
            final int n = k;
            later(startTicks + k * period, () -> step.accept(n));
        }
    }

    static void tick() {
        now++;
        if (TASKS.isEmpty()) return;
        List<Task> due = new ArrayList<>();
        for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
            Task t = it.next();
            if (t.due <= now) { due.add(t); it.remove(); }
        }
        for (Task t : due) {
            try { t.job.run(); } catch (Throwable e) { LogUtils.getLogger().warn("[JewCraft Greetings] a greeting step failed", e); }
        }
    }

    static void clear() { TASKS.clear(); }
}
