package de.perrzes.quadrocloud.guard;

import io.netty.channel.Channel;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;
import net.kyori.adventure.key.Key;

final class ProxyOnly {
    private static final String HOLDER = "io.papermc.paper.network.ChannelInitializeListenerHolder";
    private static final String LISTENER = "io.papermc.paper.network.ChannelInitializeListener";

    private ProxyOnly() {}

    static void protect(Logger logger) {
        String secret = System.getenv("PAPER_VELOCITY_SECRET");
        if (secret == null || secret.isEmpty()) {
            return;
        }
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        try {
            Class<?> listenerType = Class.forName(LISTENER);
            Object listener =
                    Proxy.newProxyInstance(
                            listenerType.getClassLoader(),
                            new Class<?>[] {listenerType},
                            (self, method, arguments) -> invoke(self, method, arguments, key));
            Class.forName(HOLDER)
                    .getMethod("addListener", Key.class, listenerType)
                    .invoke(null, Key.key("quadrocloud", "proxy_only"), listener);
            logger.info("Only the proxy gets answers on the server port");
        } catch (ReflectiveOperationException e) {
            logger.severe("Cannot hide the server port from other programs: " + e);
        }
    }

    private static Object invoke(Object self, Method method, Object[] arguments, byte[] secret) {
        return switch (method.getName()) {
            case "afterInitChannel" -> {
                ((Channel) arguments[0])
                        .pipeline()
                        .addFirst("quadro_proxy_only", new ProxyOnlyHandler(secret));
                yield null;
            }
            case "equals" -> self == arguments[0];
            case "hashCode" -> System.identityHashCode(self);
            default -> "QuadroGuard proxy-only listener";
        };
    }
}
