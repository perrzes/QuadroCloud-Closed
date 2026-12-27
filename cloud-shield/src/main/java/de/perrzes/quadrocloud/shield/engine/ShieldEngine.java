package de.perrzes.quadrocloud.shield.engine;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.net.CidrSet;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.net.InetAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.LongAdder;

@Singleton
public final class ShieldEngine {
    private static final int PROTOCOL_STRIKE = 4;
    private static final String BANS_FILE = "shield-bans.txt";
    private static final String TRUSTED_FILE = "shield-trusted.txt";

    private final ShieldSettings settings;
    private final AttackDetector attackDetector;
    private final BanRegistry banRegistry;
    private final TrustRegistry trustRegistry;
    private final ConnectionLimiter limiter;
    private final LoginGuard loginGuard;
    private final ShieldStorage storage;
    private final CidrSet allowList;
    private volatile CidrSet blockList;
    private long blockListModified;
    private final LongAdder accepted = new LongAdder();
    private final LongAdder dropped = new LongAdder();
    private final LongAdder kicked = new LongAdder();

    @Inject
    public ShieldEngine(
            ShieldSettings settings,
            AttackDetector attackDetector,
            BanRegistry banRegistry,
            TrustRegistry trustRegistry,
            ConnectionLimiter limiter,
            LoginGuard loginGuard,
            ShieldStorage storage) {
        this.settings = settings;
        this.attackDetector = attackDetector;
        this.banRegistry = banRegistry;
        this.trustRegistry = trustRegistry;
        this.limiter = limiter;
        this.loginGuard = loginGuard;
        this.storage = storage;
        this.allowList = CidrSet.of(settings.allow());
        reloadBlockList();
        banRegistry.restore(storage.load(BANS_FILE));
        trustRegistry.restore(storage.load(TRUSTED_FILE));
    }

    public Decision onConnect(InetAddress address) {
        IpKey key = IpKey.of(address);
        boolean allowListed = allowList.contains(address);
        if (!allowListed) {
            if (banRegistry.isBanned(key) || blockList.contains(address)) {
                return drop("banned");
            }
            if (limiter.open() >= settings.maxConnections()) {
                return drop("full");
            }
            if (attackDetector.connectionsThisSecond() >= settings.maxNewConnectionsPerSecond()
                    && !trustRegistry.isTrusted(key)) {
                return drop("global rate limit");
            }
        }
        switch (limiter.tryAcquire(key, allowListed, trustRegistry.isTrusted(key))) {
            case RATE_LIMITED -> {
                banRegistry.strike(key, 1, "connection flood");
                return drop("rate limit");
            }
            case TOO_MANY -> {
                return drop("too many connections");
            }
            case SUBNET_LIMITED -> {
                return drop("subnet rate limit");
            }
            case ACCEPTED -> {
                accepted.increment();
                attackDetector.recordConnection();
            }
        }
        return Decision.allow();
    }

    public boolean isBlocked(InetAddress address) {
        return !allowList.contains(address)
                && (banRegistry.isBanned(IpKey.of(address)) || blockList.contains(address));
    }

    public boolean isAllowListed(InetAddress address) {
        return allowList.contains(address);
    }

    public void onClose(InetAddress address, Duration session, boolean played) {
        IpKey key = IpKey.of(address);
        limiter.release(key);
        if (played && session.toSeconds() >= settings.trustAfterSeconds()) {
            trustRegistry.trust(key);
        }
    }

    public Decision onLogin(InetAddress address, String name) {
        if (allowList.contains(address)) {
            return Decision.allow();
        }
        Decision decision;
        if (loginGuard.isValidName(name)) {
            decision = loginGuard.check(IpKey.of(address), name);
        } else {
            strike(address, "invalid name");
            decision = loginGuard.invalidName(name);
        }
        if (!decision.allowed()) {
            kicked.increment();
        }
        return decision;
    }

    public void strike(InetAddress address, String reason) {
        if (!allowList.contains(address)) {
            banRegistry.strike(IpKey.of(address), PROTOCOL_STRIKE, reason);
        }
    }

    public void ban(InetAddress address, Duration duration) {
        banRegistry.ban(IpKey.of(address), duration.toSeconds());
        persist();
    }

    public boolean unban(InetAddress address) {
        boolean removed = banRegistry.unban(IpKey.of(address));
        persist();
        return removed;
    }

    public List<String> bans() {
        return banRegistry.snapshot().keySet().stream().map(IpKey::toString).sorted().toList();
    }

    public boolean isUnderAttack() {
        return attackDetector.isUnderAttack();
    }

    public void forceAttack(Boolean mode) {
        attackDetector.force(mode);
    }

    public ShieldStats stats() {
        return new ShieldStats(
                limiter.open(),
                accepted.sum(),
                dropped.sum(),
                kicked.sum(),
                loginGuard.verifiedCount(),
                trustRegistry.count(),
                banRegistry.count(),
                attackDetector.isUnderAttack());
    }

    public void maintain() {
        if (storage.blockListModified() != blockListModified) {
            reloadBlockList();
        }
        limiter.prune();
        loginGuard.prune();
        banRegistry.prune();
        trustRegistry.prune();
        persist();
    }

    private void reloadBlockList() {
        blockListModified = storage.blockListModified();
        CidrSet ranges = CidrSet.of(settings.block());
        storage.loadBlockList(ranges);
        blockList = ranges;
    }

    public void persist() {
        storage.save(BANS_FILE, banRegistry.snapshot());
        storage.save(TRUSTED_FILE, trustRegistry.snapshot());
    }

    private Decision drop(String reason) {
        dropped.increment();
        return Decision.drop(reason);
    }
}
