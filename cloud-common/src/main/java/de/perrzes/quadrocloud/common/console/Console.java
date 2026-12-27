package de.perrzes.quadrocloud.common.console;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import org.jline.reader.Candidate;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.ParsedLine;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.AttributedString;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class Console implements ConsoleOutput {
    private static final Logger LOGGER = LoggerFactory.getLogger(Console.class);

    private final Map<String, ConsoleCommand> commands = new TreeMap<>();
    private final CountDownLatch closed = new CountDownLatch(1);
    private final Theme theme;
    private Terminal terminal;
    private volatile LineReader reader;
    private volatile ConsoleScreen screen;
    private volatile boolean running = true;

    @Inject
    public Console(Set<ConsoleCommand> commands, Theme theme) {
        this.theme = theme;
        commands.forEach(command -> this.commands.put(command.name(), command));
    }

    public Theme theme() {
        return theme;
    }

    public void open() {
        try {
            terminal = TerminalBuilder.builder().system(true).dumb(true).build();
            reader =
                    LineReaderBuilder.builder()
                            .terminal(terminal)
                            .completer((r, line, candidates) -> complete(line, candidates))
                            .build();
        } catch (IOException e) {
            LOGGER.error("Console unavailable", e);
        }
        printBanner();
    }

    private void printBanner() {
        int width = terminal == null ? 0 : terminal.getWidth();
        print("");
        List<String> banner = theme.banner(width);
        if (terminal == null) {
            banner.forEach(this::print);
        } else {
            banner.forEach(terminal.writer()::println);
            terminal.flush();
        }
        print("");
        print(
                "  "
                        + theme.bold("QuadroCloud")
                        + theme.muted("  1.0.0  ·  'help' shows all commands"));
        print("");
    }

    public void run() {
        LineReader current = reader;
        if (current == null) {
            awaitExit();
            return;
        }
        readLines(current);
    }

    public void close() {
        reader = null;
        try {
            if (terminal != null) {
                terminal.close();
            }
        } catch (IOException e) {
            LOGGER.debug("Cannot close the terminal", e);
        }
    }

    @Override
    public void print(String line) {
        LineReader current = reader;
        if (current != null) {
            current.printAbove(AttributedString.fromAnsi(line));
        } else {
            System.out.println(line);
        }
    }

    @Override
    public void attach(ConsoleScreen next) {
        detach();
        screen = next;
    }

    @Override
    public void exit() {
        running = false;
        closed.countDown();
    }

    private void readLines(LineReader lineReader) {
        while (running) {
            try {
                handle(lineReader.readLine(theme.prompt(screen == null ? "" : "screen")).strip());
            } catch (UserInterruptException e) {
                if (screen == null) {
                    exit();
                }
                detach();
            } catch (EndOfFileException e) {
                awaitExit();
                return;
            }
        }
    }

    private void handle(String line) {
        ConsoleScreen current = screen;
        if (current != null) {
            if (line.isEmpty()) {
                detach();
            } else {
                current.input(line);
            }
            return;
        }
        if (line.isEmpty()) {
            return;
        }
        List<String> words = List.of(line.split("\\s+"));
        String name = words.get(0).toLowerCase(Locale.ROOT);
        if (name.equals("help")) {
            printHelp();
            return;
        }
        ConsoleCommand command = commands.get(name);
        if (command == null) {
            print(theme.error("Unknown command.") + " Type 'help'.");
            return;
        }
        try {
            command.execute(words.subList(1, words.size()), this);
        } catch (IllegalArgumentException e) {
            print(e.getMessage());
        } catch (RuntimeException e) {
            LOGGER.error("Command '{}' failed", name, e);
        }
    }

    private void printHelp() {
        print("");
        commands.values()
                .forEach(command ->
                        print(
                                "  "
                                        + theme.brand(String.format("%-34s", command.usage()))
                                        + theme.muted(command.description())));
        print("");
    }

    private void complete(ParsedLine line, List<Candidate> candidates) {
        if (line.wordIndex() == 0) {
            commands.keySet().forEach(name -> candidates.add(new Candidate(name)));
            return;
        }
        ConsoleCommand command = commands.get(line.words().get(0));
        if (command != null) {
            command.complete(line.words().subList(1, line.wordIndex() + 1))
                    .forEach(value -> candidates.add(new Candidate(value)));
        }
    }

    private void detach() {
        ConsoleScreen current = screen;
        if (current != null) {
            screen = null;
            current.close();
        }
    }

    private void awaitExit() {
        try {
            closed.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
