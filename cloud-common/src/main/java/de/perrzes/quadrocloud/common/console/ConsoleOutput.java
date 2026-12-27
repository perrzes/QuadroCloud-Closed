package de.perrzes.quadrocloud.common.console;

public interface ConsoleOutput {
    void print(String line);

    void attach(ConsoleScreen screen);

    void exit();
}
