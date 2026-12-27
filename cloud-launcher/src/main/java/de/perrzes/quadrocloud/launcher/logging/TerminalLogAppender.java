package de.perrzes.quadrocloud.launcher.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.AppenderBase;
import de.perrzes.quadrocloud.common.console.Console;
import de.perrzes.quadrocloud.common.console.Theme;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class TerminalLogAppender extends AppenderBase<ILoggingEvent> {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static volatile Console console;

    public static void attach(Console output) {
        console = output;
    }

    @Override
    protected void append(ILoggingEvent event) {
        Console current = console;
        String time = LocalTime.ofInstant(event.getInstant(), ZoneId.systemDefault()).format(TIME);
        String text = event.getFormattedMessage();
        if (event.getThrowableProxy() != null) {
            text += System.lineSeparator() + ThrowableProxyUtil.asString(event.getThrowableProxy());
        }
        if (current == null) {
            System.out.println(time + " " + event.getLevel() + " " + text);
            return;
        }
        Theme theme = current.theme();
        String marker;
        if (event.getLevel().isGreaterOrEqual(Level.ERROR)) {
            marker = theme.error("✖ ");
            text = theme.error(text);
        } else if (event.getLevel().isGreaterOrEqual(Level.WARN)) {
            marker = theme.warning("▲ ");
            text = theme.warning(text);
        } else {
            marker = theme.brand("● ");
        }
        current.print(" " + theme.muted(time) + "  " + marker + text);
    }
}
