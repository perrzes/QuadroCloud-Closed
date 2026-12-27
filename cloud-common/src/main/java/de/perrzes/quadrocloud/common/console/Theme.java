package de.perrzes.quadrocloud.common.console;

import com.google.inject.Inject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

public final class Theme {
    public static final String DEFAULT_COLOR = "#FF7A1A";

    private static final int LOGO_WIDTH = 112;
    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final String RESET = "\u001B[0m";
    private static final List<String> LOGO =
            List.of(
                    "▄▀▀▀▄ █  █ ▄▀▀▄ █▀▀▄ █▀▀▄ ▄▀▀▄ ▄▀▀▀ █    ▄▀▀▄ █  █ █▀▀▄",
                    "█ ▄ █ █  █ █▄▄█ █  █ █▄▄▀ █  █ █    █    █  █ █  █ █  █",
                    "▀▄▄▀▄ ▀▄▄▀ █  █ █▄▄▀ █ ▀▄ ▀▄▄▀ ▀▄▄▄ █▄▄▄ ▀▄▄▀ ▀▄▄▀ █▄▄▀");

    private final String brand;

    @Inject
    public Theme() {
        this(DEFAULT_COLOR);
    }

    public Theme(String color) {
        String hex = color != null && HEX.matcher(color).matches() ? color : DEFAULT_COLOR;
        int rgb = Integer.parseInt(hex.substring(1), 16);
        this.brand =
                "\u001B[38;2;" + (rgb >> 16) + ";" + (rgb >> 8 & 255) + ";" + (rgb & 255) + "m";
    }

    public String brand(String text) {
        return brand + text + RESET;
    }

    public String bold(String text) {
        return "\u001B[1m" + brand + text + RESET;
    }

    public String muted(String text) {
        return "\u001B[90m" + text + RESET;
    }

    public String success(String text) {
        return "\u001B[92m" + text + RESET;
    }

    public String warning(String text) {
        return "\u001B[93m" + text + RESET;
    }

    public String error(String text) {
        return "\u001B[91m" + text + RESET;
    }

    public String prompt(String context) {
        return bold("QuadroCloud") + muted(context.isEmpty() ? "" : " " + context) + brand(" » ");
    }

    public List<String> banner(int width) {
        if (width >= LOGO_WIDTH) {
            try (InputStream in = Theme.class.getResourceAsStream("/logo.ans")) {
                if (in != null) {
                    return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
                }
            } catch (IOException ignored) {
            }
        }
        return LOGO.stream().map(line -> "  " + bold(line)).toList();
    }
}
