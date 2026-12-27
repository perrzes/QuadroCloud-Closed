package de.perrzes.quadrocloud.velocity;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.player.ResourcePackInfo;
import de.perrzes.quadrocloud.api.proxy.ResourcePack;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;

@Singleton
public final class PackOffers {
    private static final UUID PACK_ID =
            UUID.nameUUIDFromBytes("quadrocloud-network-pack".getBytes(StandardCharsets.UTF_8));

    private final ProxyServer proxy;
    private volatile ResourcePack current;

    @Inject
    PackOffers(ProxyServer proxy) {
        this.proxy = proxy;
    }

    void update(ResourcePack pack) {
        if (Objects.equals(pack, current)) {
            return;
        }
        current = pack;
        proxy.getAllPlayers().forEach(this::offer);
    }

    void offer(Player player) {
        ResourcePack pack = current;
        if (pack == null || player.getUniqueId().getMostSignificantBits() == 0) {
            return;
        }
        ResourcePackInfo info =
                proxy.createResourcePackBuilder(pack.url())
                        .setId(PACK_ID)
                        .setHash(HexFormat.of().parseHex(pack.sha1()))
                        .setShouldForce(pack.required())
                        .setPrompt(Component.text("QuadroCloud Texturen", Branding.ORANGE))
                        .build();
        player.sendResourcePackOffer(info);
    }
}
