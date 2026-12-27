package de.perrzes.quadrocloud.controller.cluster;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.cluster.BedrockSetup;
import de.perrzes.quadrocloud.api.cluster.ConsoleInput;
import de.perrzes.quadrocloud.api.cluster.NodeHeartbeat;
import de.perrzes.quadrocloud.api.cluster.NodeInstructions;
import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;
import de.perrzes.quadrocloud.api.cluster.ServiceReport;
import de.perrzes.quadrocloud.api.group.GroupDefinition;
import de.perrzes.quadrocloud.api.proxy.BackendServer;
import de.perrzes.quadrocloud.api.proxy.ProxySyncRequest;
import de.perrzes.quadrocloud.api.proxy.ProxySyncResponse;
import de.perrzes.quadrocloud.api.service.ServiceState;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.controller.ControllerSettings;
import de.perrzes.quadrocloud.controller.database.DocumentDatabase;
import de.perrzes.quadrocloud.controller.group.GroupRegistry;
import de.perrzes.quadrocloud.controller.security.SecretStore;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class ClusterController {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClusterController.class);
    private static final long NODE_TIMEOUT_MILLIS = 15_000;
    private static final long SCALE_UP_COOLDOWN_MILLIS = 20_000;

    private final GroupRegistry groups;
    private final SecretStore secrets;
    private final DocumentDatabase database;
    private final NodeSelector selector;
    private final CrashGuard crashGuard;
    private final ClusterSettings settings;
    private final Clock clock;
    private final String controllerUrl;

    private final Map<String, NodeRecord> nodes = new TreeMap<>();
    private final Map<String, ServiceRecord> services = new TreeMap<>();
    private final Set<String> stoppedGroups = new HashSet<>();
    private final Set<String> unschedulable = new HashSet<>();
    private final Map<String, Long> lastScaleUp = new HashMap<>();
    private final Map<String, List<String>> pendingCommands = new HashMap<>();
    private final Map<String, List<Consumer<String>>> watchers = new HashMap<>();
    private ScheduledExecutorService scheduler;
    private long generation;
    private boolean shuttingDown;

    @Inject
    ClusterController(
            GroupRegistry groups,
            SecretStore secrets,
            NodeSelector selector,
            CrashGuard crashGuard,
            ClusterSettings settings,
            ControllerSettings controllerSettings,
            Clock clock,
            DocumentDatabase database) {
        this.database = database;
        this.groups = groups;
        this.secrets = secrets;
        this.selector = selector;
        this.crashGuard = crashGuard;
        this.settings = settings;
        this.clock = clock;
        this.controllerUrl =
                "http://"
                        + NetworkAddresses.format(
                                NetworkAddresses.parse(controllerSettings.bind(), 8585));
        this.generation = clock.millis();
    }

    public void start() {
        scheduler =
                Executors.newSingleThreadScheduledExecutor(
                        Thread.ofPlatform().name("reconciler").daemon().factory());
        scheduler.scheduleWithFixedDelay(this::reconcileSafely, 1, 1, TimeUnit.SECONDS);
    }

    public synchronized void shutdown() {
        shuttingDown = true;
        if (scheduler != null) {
            scheduler.shutdown();
        }
    }

    public NodeInstructions heartbeat(NodeHeartbeat heartbeat) {
        List<Runnable> deliveries = new ArrayList<>();
        NodeInstructions instructions = accept(heartbeat, deliveries);
        deliveries.forEach(Runnable::run);
        return instructions;
    }

    void reconcile() {
        List<Runnable> deliveries = new ArrayList<>();
        reconcile(deliveries);
        deliveries.forEach(Runnable::run);
    }

    public synchronized Optional<ProxySyncResponse> proxySync(ProxySyncRequest request) {
        ServiceRecord proxy = services.get(request.service());
        if (proxy == null) {
            return Optional.empty();
        }
        long now = clock.millis();
        services.values().stream()
                .filter(record -> !record.definition().isProxy())
                .forEach(record ->
                        record.observe(
                                proxy.id(), request.servers().getOrDefault(record.id(), 0), now));
        List<BackendServer> servers =
                services.values().stream()
                        .filter(record -> !record.definition().isProxy() && record.isRunning())
                        .filter(record -> reachable(proxy, record))
                        .map(record ->
                                new BackendServer(
                                        record.id(),
                                        record.group(),
                                        record.host(),
                                        record.port(),
                                        record.definition().lobby(),
                                        record.players(),
                                        record.definition().maxPlayers(),
                                        record.definition().minClientVersion()))
                        .toList();
        return Optional.of(new ProxySyncResponse(servers, maintenance(), null));
    }

    public boolean maintenance() {
        return database.get("cloud", "maintenance").map(Boolean::parseBoolean).orElse(false);
    }

    public void maintenance(boolean enabled) {
        database.put("cloud", "maintenance", Boolean.toString(enabled));
    }

    public synchronized List<InetSocketAddress> upstreams() {
        return services.values().stream()
                .filter(record -> record.definition().isProxy() && record.isRunning())
                .map(record -> new InetSocketAddress(record.host(), record.port()))
                .toList();
    }

    public synchronized List<InetSocketAddress> bedrockUpstreams() {
        return services.values().stream()
                .filter(record -> record.definition().isProxy() && record.isRunning())
                .filter(record -> record.bedrockPort() > 0)
                .map(record -> new InetSocketAddress(record.host(), record.bedrockPort()))
                .toList();
    }

    public synchronized String start(String groupName, int amount) {
        GroupDefinition group = requireGroup(groupName);
        String name = group.name();
        stoppedGroups.remove(name);
        crashGuard.reset(name);
        unschedulable.remove(name);
        long now = clock.millis();
        int active = (int) recordsOf(name).stream().filter(ServiceRecord::isActive).count();
        int wanted = amount > 0 ? amount : Math.max(1, group.scaling().min() - active);
        int possible = Math.min(wanted, group.scaling().max() - active);
        int started = 0;
        while (started < possible
                && schedule(group, active + started >= group.scaling().min(), now)) {
            started++;
        }
        if (started == 0) {
            return active >= group.scaling().max()
                    ? name + " already runs its maximum of " + group.scaling().max()
                    : "No node can start " + name;
        }
        return "Starting " + started + " x " + name;
    }

    public synchronized String stop(String target) {
        ServiceRecord record = services.get(target);
        if (record != null) {
            record.requestStop();
            GroupDefinition group = record.definition();
            boolean replaced = group.scaling().min() > 0 && !stoppedGroups.contains(group.name());
            return "Stopping "
                    + target
                    + (replaced
                            ? " (the group keeps its minimum, 'stop "
                                    + group.name()
                                    + "' stops all of it)"
                            : "");
        }
        String name = requireGroup(target).name();
        stoppedGroups.add(name);
        recordsOf(name).forEach(ServiceRecord::requestStop);
        return "Stopping group " + name + ", 'start " + name + "' starts it again";
    }

    public synchronized String restart(String target) {
        ServiceRecord record = services.get(target);
        if (record != null) {
            restart(record);
            return "Restarting " + target;
        }
        String name = requireGroup(target).name();
        List<ServiceRecord> active =
                recordsOf(name).stream().filter(ServiceRecord::isActive).toList();
        active.forEach(this::restart);
        return "Restarting " + active.size() + " service(s) of " + name;
    }

    public synchronized boolean execute(String service, String line) {
        ServiceRecord record = services.get(service);
        if (record == null
                || (record.state() != ServiceState.STARTING
                        && record.state() != ServiceState.RUNNING)) {
            return false;
        }
        pendingCommands.computeIfAbsent(service, ignored -> new ArrayList<>()).add(line);
        return true;
    }

    public synchronized Optional<Runnable> watch(String service, Consumer<String> listener) {
        if (!services.containsKey(service)) {
            return Optional.empty();
        }
        watchers.computeIfAbsent(service, ignored -> new ArrayList<>()).add(listener);
        return Optional.of(() -> unwatch(service, listener));
    }

    public void reload() throws IOException {
        groups.load();
        synchronized (this) {
            unschedulable.clear();
        }
    }

    public synchronized List<NodeStatus> nodeStatus() {
        return nodes.values().stream()
                .map(node ->
                        new NodeStatus(
                                node.name(),
                                node.address(),
                                NodeSelector.used(node, services.values()),
                                node.maxMemory(),
                                node.processors(),
                                (int)
                                        services.values().stream()
                                                .filter(s -> s.node().equals(node.name()))
                                                .count()))
                .toList();
    }

    public synchronized List<ServiceStatus> serviceStatus() {
        return services.values().stream()
                .map(record ->
                        new ServiceStatus(
                                record.id(),
                                record.group(),
                                record.node(),
                                record.stopRequested() ? ServiceState.STOPPING : record.state(),
                                record.host(),
                                record.port(),
                                record.players(),
                                record.definition().maxPlayers(),
                                record.cpuPercent(),
                                record.definition().memory()))
                .toList();
    }

    public synchronized List<GroupStatus> groupStatus() {
        long now = clock.millis();
        return groups.all().stream()
                .map(group ->
                        new GroupStatus(
                                group,
                                (int)
                                        recordsOf(group.name()).stream()
                                                .filter(ServiceRecord::isActive)
                                                .count(),
                                stoppedGroups.contains(group.name()),
                                crashGuard.isPaused(group.name(), now)))
                .toList();
    }

    public synchronized List<String> serviceIds() {
        return List.copyOf(services.keySet());
    }

    public List<String> groupNames() {
        return groups.all().stream().map(GroupDefinition::name).toList();
    }

    private synchronized NodeInstructions accept(
            NodeHeartbeat heartbeat, List<Runnable> deliveries) {
        long now = clock.millis();
        NodeRecord node =
                nodes.computeIfAbsent(
                        heartbeat.node(),
                        name -> {
                            LOGGER.info(
                                    "Node {} connected ({} MB, {} CPU threads)",
                                    name,
                                    heartbeat.maxMemory(),
                                    heartbeat.processors());
                            return new NodeRecord(name);
                        });
        node.update(heartbeat, now);

        Set<String> reported = new HashSet<>();
        for (ServiceReport report : heartbeat.services()) {
            reported.add(report.id());
            ServiceRecord record = services.get(report.id());
            if (record == null) {
                adopt(node.name(), report, now);
            } else if (record.node().equals(node.name())
                    && record.generation() == report.generation()) {
                update(record, report, now);
            }
        }
        heartbeat
                .logs()
                .forEach((id, lines) ->
                        watchers.getOrDefault(id, List.of())
                                .forEach(watcher -> deliveries.add(() -> lines.forEach(watcher))));
        services.values().stream()
                .filter(record -> record.node().equals(node.name()))
                .filter(record -> record.stopRequested() && !reported.contains(record.id()))
                .toList()
                .forEach(record -> remove(record, deliveries));
        return instructions(node);
    }

    private NodeInstructions instructions(NodeRecord node) {
        List<ServiceAssignment> assignments = new ArrayList<>();
        List<ConsoleInput> commands = new ArrayList<>();
        List<String> watched = new ArrayList<>();
        for (ServiceRecord record : services.values()) {
            if (!record.node().equals(node.name())) {
                continue;
            }
            if (!record.stopRequested()) {
                assignments.add(assignment(record));
            }
            List<String> queued = pendingCommands.remove(record.id());
            if (queued != null) {
                queued.forEach(line -> commands.add(new ConsoleInput(record.id(), line)));
            }
            if (watchers.containsKey(record.id())) {
                watched.add(record.id());
            }
        }
        assignments.sort(Comparator.comparingInt(a -> a.group().priority()));
        return new NodeInstructions(assignments, commands, watched);
    }

    private ServiceAssignment assignment(ServiceRecord record) {
        GroupDefinition group = record.definition();
        boolean proxy = group.isProxy();
        boolean onlineMode =
                groups.all().stream()
                        .filter(GroupDefinition::isProxy)
                        .allMatch(definition -> definition.proxy().onlineMode());
        return new ServiceAssignment(
                record.id(),
                group,
                record.generation(),
                secrets.forwardingSecret(),
                proxy ? secrets.proxyToken() : "",
                secrets.databaseToken(),
                controllerUrl,
                onlineMode,
                settings.behindEdge(),
                settings.eulaAccepted(),
                bedrock(group));
    }

    private BedrockSetup bedrock(GroupDefinition group) {
        boolean offered =
                settings.bedrockPort() > 0
                        && groups.all().stream()
                                .anyMatch(other -> other.isProxy() && other.proxy().bedrock());
        if (!offered || group.isProxy() && !group.proxy().bedrock()) {
            return BedrockSetup.DISABLED;
        }
        if (!group.isProxy()) {
            return new BedrockSetup(true, settings.bedrockPort(), List.of(), "");
        }
        List<String> advertise =
                settings.publicAddress().isBlank()
                        ? List.of()
                        : List.of(
                                NetworkAddresses.format(
                                        InetSocketAddress.createUnresolved(
                                                settings.publicAddress(), settings.bedrockPort())));
        return new BedrockSetup(true, settings.bedrockPort(), advertise, secrets.bedrockIdentity());
    }

    private void update(ServiceRecord record, ServiceReport report, long now) {
        record.apply(report, now);
        if (report.state().isFinished() && !record.stopRequested()) {
            record.requestStop();
            if (report.state() == ServiceState.CRASHED
                    && crashGuard.recordCrash(record.group(), now)) {
                LOGGER.warn(
                        "{} keeps crashing, no new instances for 5 minutes ('start {}' retries)",
                        record.group(),
                        record.group());
            }
        }
    }

    private void adopt(String node, ServiceReport report, long now) {
        if (report.state().isFinished() || report.state() == ServiceState.STOPPING) {
            return;
        }
        Optional<GroupDefinition> group = groups.find(report.group());
        String prefix = report.group() + "-";
        if (group.isEmpty() || !report.id().startsWith(prefix)) {
            return;
        }
        String suffix = report.id().substring(prefix.length());
        if (!suffix.matches("[1-9]\\d{0,4}")) {
            return;
        }
        ServiceRecord record =
                new ServiceRecord(
                        report.id(),
                        Integer.parseInt(suffix),
                        node,
                        group.get(),
                        report.generation(),
                        false,
                        now);
        record.apply(report, now);
        services.put(record.id(), record);
        LOGGER.info("Adopted running service {} from node {}", record.id(), node);
    }

    private void reconcileSafely() {
        try {
            reconcile();
        } catch (RuntimeException e) {
            LOGGER.error("Reconcile failed", e);
        }
    }

    private synchronized void reconcile(List<Runnable> deliveries) {
        if (shuttingDown) {
            return;
        }
        long now = clock.millis();
        dropSilentNodes(now, deliveries);
        services.values().stream()
                .filter(record -> groups.find(record.group()).isEmpty())
                .forEach(ServiceRecord::requestStop);
        if (nodes.isEmpty()) {
            return;
        }
        for (GroupDefinition group : groups.all()) {
            reconcile(group, now);
        }
    }

    private void reconcile(GroupDefinition group, long now) {
        String name = group.name();
        if (stoppedGroups.contains(name) || crashGuard.isPaused(name, now)) {
            return;
        }
        List<ServiceRecord> records = recordsOf(name);
        List<ServiceRecord> active = records.stream().filter(ServiceRecord::isActive).toList();
        int present = group.persistent() ? records.size() : active.size();
        if (present < group.scaling().min()) {
            for (int i = present; i < group.scaling().min(); i++) {
                if (!schedule(group, false, now)) {
                    return;
                }
            }
        } else if (!keepSpare(group, active, now) && !scaleUp(group, active, now)) {
            scaleDown(group, active, now);
        }
    }

    private boolean keepSpare(GroupDefinition group, List<ServiceRecord> active, long now) {
        if (active.size() >= group.scaling().max() || empty(active) >= group.scaling().spare()) {
            return false;
        }
        LOGGER.info("{} keeps {} instance(s) warm", group.name(), group.scaling().spare());
        return schedule(group, false, now);
    }

    private static long empty(List<ServiceRecord> records) {
        return records.stream().filter(record -> record.players() == 0).count();
    }

    private boolean scaleUp(GroupDefinition group, List<ServiceRecord> active, long now) {
        if (active.isEmpty()
                || active.size() >= group.scaling().max()
                || !active.stream().allMatch(ServiceRecord::isRunning)
                || now - lastScaleUp.getOrDefault(group.name(), 0L) < SCALE_UP_COOLDOWN_MILLIS) {
            return false;
        }
        long players = active.stream().mapToLong(ServiceRecord::players).sum();
        long capacity = (long) active.size() * group.maxPlayers();
        if (players * 100 < capacity * group.scaling().startAtPercent()) {
            return false;
        }
        LOGGER.info("{} is busy ({}/{}), adding an instance", group.name(), players, capacity);
        lastScaleUp.put(group.name(), now);
        return schedule(group, false, now);
    }

    private void scaleDown(GroupDefinition group, List<ServiceRecord> active, long now) {
        if (group.persistent()
                || active.size() <= group.scaling().min()
                || empty(active) <= group.scaling().spare()) {
            return;
        }
        long players = active.stream().mapToLong(ServiceRecord::players).sum();
        long remaining = (long) (active.size() - 1) * group.maxPlayers();
        if (players > 0 && players * 100 >= remaining * group.scaling().startAtPercent()) {
            return;
        }
        long idle = group.scaling().stopIdleSeconds() * 1000L;
        active.stream()
                .filter(record -> record.isRunning() && !record.manual())
                .filter(record -> record.players() == 0 && record.idleMillis(now) >= idle)
                .max(Comparator.comparingInt(ServiceRecord::index))
                .ifPresent(record -> {
                    LOGGER.info("{} is idle, stopping it", record.id());
                    record.requestStop();
                });
    }

    private boolean schedule(GroupDefinition group, boolean manual, long now) {
        Optional<NodeRecord> node = selector.select(group, nodes.values(), services.values());
        if (node.isEmpty()) {
            if (unschedulable.add(group.name())) {
                LOGGER.warn(
                        "No node can run {} ({} MB required)",
                        group.name(),
                        group.memory() + NodeSelector.MEMORY_OVERHEAD);
            }
            return false;
        }
        unschedulable.remove(group.name());
        Set<Integer> taken = new HashSet<>();
        recordsOf(group.name()).forEach(record -> taken.add(record.index()));
        int index = 1;
        while (taken.contains(index)) {
            index++;
        }
        ServiceRecord record =
                new ServiceRecord(
                        group.name() + "-" + index,
                        index,
                        node.get().name(),
                        group,
                        ++generation,
                        manual,
                        now);
        services.put(record.id(), record);
        LOGGER.info("{} scheduled on node {}", record.id(), record.node());
        return true;
    }

    private void restart(ServiceRecord record) {
        GroupDefinition definition = groups.find(record.group()).orElse(record.definition());
        record.restart(++generation, definition, clock.millis());
    }

    private void dropSilentNodes(long now, List<Runnable> deliveries) {
        List<NodeRecord> silent =
                nodes.values().stream()
                        .filter(node -> now - node.lastSeen() > NODE_TIMEOUT_MILLIS)
                        .toList();
        for (NodeRecord node : silent) {
            LOGGER.warn("Node {} stopped responding", node.name());
            nodes.remove(node.name());
            services.values().stream()
                    .filter(record -> record.node().equals(node.name()))
                    .toList()
                    .forEach(record -> remove(record, deliveries));
        }
    }

    private void remove(ServiceRecord record, List<Runnable> deliveries) {
        services.remove(record.id());
        services.values().forEach(other -> other.forget(record.id()));
        pendingCommands.remove(record.id());
        List<Consumer<String>> listeners = watchers.remove(record.id());
        if (listeners != null) {
            listeners.forEach(listener ->
                    deliveries.add(() -> listener.accept(record.id() + " has stopped")));
        }
    }

    private synchronized void unwatch(String service, Consumer<String> listener) {
        List<Consumer<String>> listeners = watchers.get(service);
        if (listeners != null && listeners.remove(listener) && listeners.isEmpty()) {
            watchers.remove(service);
        }
    }

    private List<ServiceRecord> recordsOf(String group) {
        return services.values().stream().filter(record -> record.group().equals(group)).toList();
    }

    private GroupDefinition requireGroup(String name) {
        return groups.find(name)
                .orElseThrow(
                        () -> new IllegalArgumentException("Unknown group or service: " + name));
    }

    private static boolean reachable(ServiceRecord proxy, ServiceRecord server) {
        return proxy.node().equals(server.node())
                || !new InetSocketAddress(server.host(), 0).getAddress().isLoopbackAddress();
    }
}
