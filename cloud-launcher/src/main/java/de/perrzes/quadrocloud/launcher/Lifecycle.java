package de.perrzes.quadrocloud.launcher;

import com.google.inject.Injector;
import de.perrzes.quadrocloud.common.console.Console;
import de.perrzes.quadrocloud.launcher.logging.TerminalLogAppender;

final class Lifecycle {
    private final Console console;
    private final Runnable shutdown;
    private boolean stopped;

    private Lifecycle(Console console, Runnable shutdown) {
        this.console = console;
        this.shutdown = shutdown;
    }

    static void run(Injector injector, Runnable startup, Runnable shutdown) {
        Console console = injector.getInstance(Console.class);
        console.open();
        TerminalLogAppender.attach(console);
        Lifecycle lifecycle = new Lifecycle(console, shutdown);
        Runtime.getRuntime().addShutdownHook(new Thread(lifecycle::stop, "shutdown"));
        try {
            startup.run();
            console.run();
        } finally {
            lifecycle.stop();
        }
    }

    private synchronized void stop() {
        if (stopped) {
            return;
        }
        stopped = true;
        console.exit();
        shutdown.run();
        TerminalLogAppender.attach(null);
        console.close();
    }
}
