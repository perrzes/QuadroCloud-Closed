package de.perrzes.quadrocloud.node.service;

import com.google.inject.Inject;
import com.google.inject.assistedinject.Assisted;
import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;
import de.perrzes.quadrocloud.api.cluster.ServiceReport;
import de.perrzes.quadrocloud.api.group.GroupDefinition;
import de.perrzes.quadrocloud.api.service.ServiceState;
import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.common.minecraft.ServerListPing;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.node.NodeSettings;
import de.perrzes.quadrocloud.node.prepare.LaunchPlan;
import de.perrzes.quadrocloud.node.prepare.ServicePreparer;
import de.perrzes.quadrocloud.node.prepare.crossplay.CrossplayInstaller;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ManagedService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ManagedService.class);
    private static final int FIRST_PROXY_PORT = 25577;
    private static final int FIRST_PUBLIC_PORT = 25565;
    private static final int FIRST_SERVER_PORT = 30000;
    private static final int FIRST_BEDROCK_PORT = 19200;
    private static final long START_TIMEOUT_MILLIS = Duration.ofMinutes(10).toMillis();
    private static final long READY_WITHOUT_MARKER_MILLIS = 60_000;
    private static final long STALL_TIMEOUT_MILLIS = 90_000;
    private static final int MAX_FAILED_PINGS = 30;
    private static final int STOP_TIMEOUT_SECONDS = 90;

    private final ServiceAssignment assignment;
    private final GroupDefinition group;
    private final ServicePreparer preparer;
    private final PortAllocator ports;
    private final WarmUpGate warmUpGate;
    private final ServiceDirectories directories;
    private final NodeSettings node;
    private final CrossplayInstaller crossplay;
    private final ServiceLog log = new ServiceLog();

    private volatile ServiceState state = ServiceState.PREPARING;
    private volatile Process process;
    private volatile boolean stopRequested;
    private volatile boolean readyMarkerSeen;
    private volatile String host = "";
    private volatile int port;
    private volatile int bedrockPort;
    private InetSocketAddress bedrockListen;
    private volatile int players;
    private volatile int cpuPercent;
    private volatile String detail = "";

    @Inject
    ManagedService(
            @Assisted ServiceAssignment assignment,
            ServicePreparer preparer,
            PortAllocator ports,
            WarmUpGate warmUpGate,
            ServiceDirectories directories,
            NodeSettings node,
            CrossplayInstaller crossplay) {
        this.assignment = assignment;
        this.group = assignment.group();
        this.preparer = preparer;
        this.ports = ports;
        this.warmUpGate = warmUpGate;
        this.directories = directories;
        this.node = node;
        this.crossplay = crossplay;
    }

    public ServiceAssignment assignment() {
        return assignment;
    }

    public boolean isFinished() {
        return state.isFinished();
    }

    public ServiceReport report() {
        return new ServiceReport(
                assignment.id(),
                group.name(),
                assignment.generation(),
                state,
                host,
                port,
                bedrockPort,
                players,
                cpuPercent,
                detail);
    }

    public List<String> logSince(long[] cursor) {
        return log.linesSince(cursor);
    }

    public void start() {
        Thread.ofVirtual().name("service-" + assignment.id()).start(this::run);
    }

    public void stop() {
        synchronized (this) {
            if (stopRequested) {
                return;
            }
            stopRequested = true;
        }
        Thread.ofVirtual().start(this::shutdownProcess);
    }

    public void kill() {
        Process running = process;
        if (running != null) {
            running.destroyForcibly();
        }
    }

    public void send(String line) {
        Process running = process;
        if (running == null || !running.isAlive()) {
            return;
        }
        try {
            OutputStream out = running.getOutputStream();
            out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (IOException e) {
            LOGGER.warn("{}: cannot send command", assignment.id());
        }
    }

    private void run() {
        ServiceState result = ServiceState.CRASHED;
        try {
            result = launchAndWatch();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            detail = e.getMessage() == null ? e.toString() : e.getMessage();
            LOGGER.error("{} failed to start: {}", assignment.id(), detail);
            result = stopRequested ? ServiceState.STOPPED : ServiceState.CRASHED;
        } finally {
            terminate();
            cleanUp(result);
            ports.release(port);
            if (bedrockListen != null) {
                ports.release(bedrockListen.getPort());
            }
            bedrockPort = 0;
            players = 0;
            cpuPercent = 0;
            state = result;
            if (result == ServiceState.STOPPED) {
                LOGGER.info("{} stopped", assignment.id());
            } else {
                LOGGER.warn("{} crashed: {}", assignment.id(), detail);
            }
        }
    }

    private ServiceState launchAndWatch() throws IOException, InterruptedException {
        InetSocketAddress listen = allocateAddress();
        InetSocketAddress reachable = reachableAddress(listen);
        host = reachable.getHostString();
        port = listen.getPort();
        bedrockListen = allocateBedrockAddress(listen);
        LaunchPlan plan = preparer.prepare(assignment, listen, bedrockListen);
        bedrockPort = plan.bedrock() ? bedrockListen.getPort() : 0;
        try (WarmUpGate.Ticket ticket = warmUpGate.enter(plan.warmUpKey())) {
            ProcessBuilder builder =
                    new ProcessBuilder(plan.command())
                            .directory(plan.directory().toFile())
                            .redirectErrorStream(true);
            builder.environment().keySet().removeIf(key -> key.startsWith("QUADRO_"));
            builder.environment().putAll(plan.environment());
            builder.environment()
                    .put("QUADRO_PARENT_PID", Long.toString(ProcessHandle.current().pid()));
            Files.deleteIfExists(plan.directory().resolve(GuardStatus.FILE));
            synchronized (this) {
                if (stopRequested) {
                    return ServiceState.STOPPED;
                }
                process = builder.start();
                state = ServiceState.STARTING;
            }
            LOGGER.info(
                    "{} starting on {} ({}, {} MB)",
                    assignment.id(),
                    NetworkAddresses.format(listen),
                    group.software(),
                    group.memory());
            writeProcessFile(plan.directory());
            Thread reader =
                    Thread.ofVirtual()
                            .start(() ->
                                    log.consume(
                                            process.getInputStream(),
                                            directories.logFile(assignment.id()),
                                            this::inspect));
            watch(reachable, plan.directory(), ticket);
            reader.join(3000);
        }
        if (stopRequested) {
            return ServiceState.STOPPED;
        }
        if (detail.isEmpty()) {
            detail = "process exited with code " + process.exitValue();
        }
        return ServiceState.CRASHED;
    }

    private InetSocketAddress allocateAddress() throws IOException {
        boolean publicProxy = group.isProxy() && !assignment.behindEdge();
        String bindHost = group.isProxy() ? node.proxyBindAddress() : node.address();
        if (publicProxy) {
            bindHost = "0.0.0.0";
        }
        int first;
        if (group.proxy().port() > 0 && group.isProxy()) {
            first = group.proxy().port();
        } else if (group.isProxy()) {
            first = publicProxy ? FIRST_PUBLIC_PORT : FIRST_PROXY_PORT;
        } else {
            first = FIRST_SERVER_PORT;
        }
        return ports.allocate(bindHost, first);
    }

    private InetSocketAddress allocateBedrockAddress(InetSocketAddress listen) throws IOException {
        if (!group.isProxy() || !assignment.bedrock().enabled()) {
            return null;
        }
        int first =
                assignment.behindEdge() ? FIRST_BEDROCK_PORT : assignment.bedrock().publicPort();
        return ports.allocate(listen.getHostString(), first, true);
    }

    private static InetSocketAddress reachableAddress(InetSocketAddress listen) {
        return listen.getAddress().isAnyLocalAddress()
                ? new InetSocketAddress("127.0.0.1", listen.getPort())
                : listen;
    }

    private void inspect(String line) {
        if (line.contains("Done (")) {
            readyMarkerSeen = true;
        }
    }

    private void watch(InetSocketAddress address, Path directory, WarmUpGate.Ticket ticket)
            throws InterruptedException {
        long started = System.currentTimeMillis();
        long sampledAt = started;
        long runningSince = 0;
        Duration sampled = Duration.ZERO;
        int failedPings = 0;
        boolean pingable = group.isProxy() || !group.software().isPaperBased();
        while (!process.waitFor(state == ServiceState.STARTING ? 1 : 2, TimeUnit.SECONDS)) {
            long now = System.currentTimeMillis();
            Duration total = process.info().totalCpuDuration().orElse(Duration.ZERO);
            cpuPercent =
                    (int) (total.minus(sampled).toMillis() * 100 / Math.max(1, now - sampledAt));
            sampled = total;
            sampledAt = now;

            boolean reachable = pingable && ping(address);
            Optional<GuardStatus> guard = GuardStatus.read(directory);
            guard.ifPresent(status -> players = status.players());
            if (state == ServiceState.STARTING) {
                boolean late = now - started > READY_WITHOUT_MARKER_MILLIS;
                boolean ready =
                        pingable
                                ? reachable && (readyMarkerSeen || late)
                                : readyMarkerSeen || late && accepts(address);
                if (ready) {
                    state = ServiceState.RUNNING;
                    runningSince = now;
                    ticket.succeeded();
                    LOGGER.info("{} is running ({}s)", assignment.id(), (now - started) / 1000);
                } else if (now - started > START_TIMEOUT_MILLIS) {
                    detail = "start timed out";
                    process.destroyForcibly();
                }
            } else if (state == ServiceState.RUNNING) {
                failedPings = !pingable || reachable ? 0 : failedPings + 1;
                if (failedPings >= MAX_FAILED_PINGS) {
                    detail = "stopped responding";
                    process.destroyForcibly();
                } else if (guard.isPresent()) {
                    supervise(guard.get(), now, runningSince);
                }
            }
        }
    }

    private boolean ping(InetSocketAddress address) {
        boolean proxyProtocol = group.isProxy() && assignment.behindEdge();
        try {
            players = ServerListPing.ping(address, 2000, proxyProtocol).online();
            return true;
        } catch (IOException e) {
            LOGGER.debug("{} not reachable: {}", assignment.id(), e.getMessage());
            return false;
        }
    }

    private static boolean accepts(InetSocketAddress address) {
        try (Socket socket = new Socket()) {
            socket.connect(address, 2000);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private void supervise(GuardStatus status, long now, long runningSince) {
        if (status.stopping()) {
            return;
        }
        if (!status.restart().isEmpty()) {
            detail = "restarted by QuadroGuard: " + status.restart();
            LOGGER.warn("{}: {}", assignment.id(), detail);
            state = ServiceState.STOPPING;
            Thread.ofVirtual().start(this::shutdownProcess);
        } else if (now - Math.max(status.time(), runningSince) > STALL_TIMEOUT_MILLIS) {
            detail = "the server stopped ticking";
            process.destroyForcibly();
        }
    }

    private void shutdownProcess() {
        Process running = process;
        if (running == null || !running.isAlive()) {
            return;
        }
        state = ServiceState.STOPPING;
        send(group.isProxy() ? "shutdown" : "stop");
        try {
            if (!running.waitFor(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                LOGGER.warn("{} ignores the stop command, terminating", assignment.id());
                running.destroy();
                if (!running.waitFor(10, TimeUnit.SECONDS)) {
                    running.destroyForcibly();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void terminate() {
        Process running = process;
        if (running == null || !running.isAlive()) {
            return;
        }
        running.destroyForcibly();
        try {
            running.waitFor(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void writeProcessFile(Path directory) throws IOException {
        long startedAt = process.info().startInstant().map(Instant::toEpochMilli).orElse(0L);
        Files.writeString(
                directory.resolve(OrphanCleaner.PROCESS_FILE), process.pid() + " " + startedAt);
    }

    private void cleanUp(ServiceState result) {
        Path directory = directories.of(assignment);
        try {
            Files.deleteIfExists(directory.resolve(OrphanCleaner.PROCESS_FILE));
            if (result == ServiceState.CRASHED && process != null) {
                Path crashLog = directories.crashLog(assignment.id(), System.currentTimeMillis());
                Files.createDirectories(crashLog.getParent());
                Files.write(crashLog, log.tail(), StandardCharsets.UTF_8);
            }
            crossplay.save(assignment, directory);
            if (!group.persistent()) {
                FileOperations.deleteTree(directory);
            }
        } catch (IOException e) {
            LOGGER.warn("{}: cleanup failed: {}", assignment.id(), e.getMessage());
        }
    }
}
