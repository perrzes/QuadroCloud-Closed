package de.perrzes.quadrocloud.node.software;

import de.perrzes.quadrocloud.api.group.GroupDefinition;
import java.util.ArrayList;
import java.util.List;

public final class JvmArguments {
    private static final List<String> AIKAR =
            List.of(
                    "-XX:+UseG1GC",
                    "-XX:+ParallelRefProcEnabled",
                    "-XX:MaxGCPauseMillis=200",
                    "-XX:+UnlockExperimentalVMOptions",
                    "-XX:+DisableExplicitGC",
                    "-XX:+AlwaysPreTouch",
                    "-XX:G1NewSizePercent=30",
                    "-XX:G1MaxNewSizePercent=40",
                    "-XX:G1HeapRegionSize=8M",
                    "-XX:G1ReservePercent=20",
                    "-XX:G1HeapWastePercent=5",
                    "-XX:G1MixedGCCountTarget=4",
                    "-XX:InitiatingHeapOccupancyPercent=15",
                    "-XX:G1MixedGCLiveThresholdPercent=90",
                    "-XX:G1RSetUpdatingPauseTimePercent=5",
                    "-XX:SurvivorRatio=32",
                    "-XX:+PerfDisableSharedMem",
                    "-XX:MaxTenuringThreshold=1");

    private static final List<String> PROXY =
            List.of(
                    "-XX:+UseG1GC",
                    "-XX:G1HeapRegionSize=4M",
                    "-XX:+UnlockExperimentalVMOptions",
                    "-XX:+ParallelRefProcEnabled",
                    "-XX:+AlwaysPreTouch",
                    "-XX:MaxInlineLevel=15");

    private static final List<String> ZGC =
            List.of(
                    "-XX:+UseZGC",
                    "-XX:+AlwaysPreTouch",
                    "-XX:+DisableExplicitGC",
                    "-XX:+PerfDisableSharedMem");

    private JvmArguments() {}

    public static List<String> build(GroupDefinition group, List<String> recommended) {
        List<String> arguments = new ArrayList<>();
        arguments.add("-Xms" + group.memory() + "M");
        arguments.add("-Xmx" + group.memory() + "M");
        arguments.add("-XX:+IgnoreUnrecognizedVMOptions");
        switch (group.jvm().profile()) {
            case RECOMMENDED ->
                    arguments.addAll(
                            group.isProxy() ? PROXY : recommended.isEmpty() ? AIKAR : recommended);
            case AIKAR -> arguments.addAll(AIKAR);
            case ZGC -> arguments.addAll(ZGC);
            case NONE -> {}
        }
        arguments.add("-Dfile.encoding=UTF-8");
        arguments.add("-Dstdout.encoding=UTF-8");
        arguments.add("-Dstderr.encoding=UTF-8");
        arguments.add("-Dterminal.jline=false");
        arguments.add("-Dterminal.ansi=false");
        arguments.add("-XX:+ExitOnOutOfMemoryError");
        arguments.addAll(group.jvm().extraArguments());
        return arguments;
    }
}
