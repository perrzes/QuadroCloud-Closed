package de.perrzes.quadrocloud.node.service;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

final class ServiceLog {
    private static final int HISTORY = 500;
    private static final int INITIAL_LINES = 30;
    private static final Pattern ANSI = Pattern.compile("\u001B\\[[0-9;]*m");

    private final ArrayDeque<String> history = new ArrayDeque<>();
    private long written;

    void consume(InputStream output, Path file, Consumer<String> listener) {
        try {
            Files.createDirectories(file.getParent());
            try (BufferedReader in =
                            new BufferedReader(
                                    new InputStreamReader(output, StandardCharsets.UTF_8));
                    BufferedWriter out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                String raw;
                while ((raw = in.readLine()) != null) {
                    String line = ANSI.matcher(raw).replaceAll("");
                    append(line);
                    listener.accept(line);
                    out.write(line);
                    out.newLine();
                    out.flush();
                }
            }
        } catch (IOException ignored) {
        }
    }

    synchronized List<String> tail() {
        return new ArrayList<>(history);
    }

    synchronized List<String> linesSince(long[] cursor) {
        long wanted =
                cursor[0] < 0 || cursor[0] > written
                        ? Math.min(INITIAL_LINES, history.size())
                        : Math.min(written - cursor[0], history.size());
        cursor[0] = written;
        List<String> all = new ArrayList<>(history);
        return new ArrayList<>(all.subList(all.size() - (int) wanted, all.size()));
    }

    private synchronized void append(String line) {
        history.addLast(line);
        written++;
        while (history.size() > HISTORY) {
            history.pollFirst();
        }
    }
}
