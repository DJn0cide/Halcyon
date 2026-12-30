package net.vulkanmod.halcyon.rt;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Builds shaders before they are needed, one after the other on a thread of its own. A large one takes seconds, and the render thread that builds it when the player first dives
 * makes the game stand still for as long. What is needed now never waits for its turn: the render thread builds it itself when the other has not begun with it.
 * {@link PipelineStats#built} says in the log when the game still stood still.
 */
final class ShaderAhead {
    private static final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Halcyon shaders");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private ShaderAhead() {}

    /** Something to build once, by whoever comes first. */
    static final class Job<T> implements Runnable {
        private Supplier<T> make;
        private boolean begun, done;
        private T made;
        private RuntimeException error;

        Job(Supplier<T> make) { this.make = make; }

        Job<T> ahead() { worker.execute(this); return this; }

        @Override public void run() {
            synchronized (this) { if (begun) return; begun = true; }
            T t = null;
            RuntimeException e = null;
            try { t = make.get(); } catch (RuntimeException x) { e = x; } catch (Throwable x) { e = new RuntimeException(x); }
            synchronized (this) { made = t; error = e; make = null; done = true; notifyAll(); }
        }

        synchronized boolean ready() { return done; }

        /** Built here if nobody has begun; waits for the other thread if it is at it. */
        T get(String what) {
            run();
            synchronized (this) {
                if (!done) {
                    long since = System.nanoTime();
                    await();
                    PipelineStats.built(what + ", which was still being built ahead", since);
                }
                if (error != null) throw error;
                return made;
            }
        }

        /** To throw away: what was built, null if nothing. Not begun: it never will be. */
        synchronized T drop() {
            if (!begun) { begun = done = true; make = null; }
            await();
            return made;
        }

        private void await() {
            boolean interrupted = false;
            while (!done) try { wait(); } catch (InterruptedException e) { interrupted = true; }
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    /** A pass that may be needed later or never: built ahead when asked to, else when first used. Of the render thread. */
    static final class Stage {
        private final String what;
        private final Supplier<ImageStage> make;
        private Job<ImageStage> job;

        Stage(String what, Supplier<ImageStage> make) { this.what = what; this.make = make; }

        void ahead() { if (job == null) job = new Job<>(make).ahead(); }
        ImageStage get() {
            if (job == null) job = new Job<>(make);
            return job.get(what);
        }
        void close() {
            if (job == null) return;
            ImageStage s = job.drop();
            if (s != null) s.close();
            job = null;
        }
    }
}
