package de.perrzes.quadrocloud.shield.edge;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.DefaultFileRegion;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpResponse;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.LastHttpContent;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.handler.timeout.IdleStateHandler;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Singleton
final class PackDownloads {
    private static final Pattern PATH = Pattern.compile("/pack/([0-9a-f]{40})\\.zip");
    private static final int DOWNLOADS_PER_MINUTE = 6;
    private static final int MAX_TRACKED = 50_000;
    private static final int STALL_SECONDS = 60;

    private final PackSource packs;
    private final Clock clock;
    private final Map<InetAddress, Deque<Long>> recent = new ConcurrentHashMap<>();

    @Inject
    PackDownloads(PackSource packs, Clock clock) {
        this.packs = packs;
        this.clock = clock;
    }

    void serve(ChannelHandlerContext context, InetAddress client) {
        context.pipeline()
                .addLast(
                        new HttpServerCodec(),
                        new HttpObjectAggregator(4096),
                        new IdleStateHandler(true, 0, 0, STALL_SECONDS, TimeUnit.SECONDS),
                        new Handler(client));
    }

    private boolean admit(InetAddress client) {
        long now = clock.millis();
        if (recent.size() > MAX_TRACKED) {
            recent.clear();
        }
        Deque<Long> times = recent.computeIfAbsent(client, ignored -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && now - times.peekFirst() > 60_000) {
                times.pollFirst();
            }
            if (times.size() >= DOWNLOADS_PER_MINUTE) {
                return false;
            }
            times.addLast(now);
            return true;
        }
    }

    private final class Handler extends SimpleChannelInboundHandler<FullHttpRequest> {
        private final InetAddress client;
        private boolean answered;

        private Handler(InetAddress client) {
            this.client = client;
        }

        @Override
        protected void channelRead0(ChannelHandlerContext context, FullHttpRequest request) {
            Matcher matcher = PATH.matcher(request.uri());
            if (answered || !request.method().equals(HttpMethod.GET) || !matcher.matches()) {
                context.close();
                return;
            }
            Optional<Path> file = packs.file(matcher.group(1));
            if (file.isEmpty() || !admit(client)) {
                context.close();
                return;
            }
            answered = true;
            send(context, file.get());
        }

        @Override
        public void userEventTriggered(ChannelHandlerContext context, Object event) {
            if (event instanceof IdleStateEvent idle && idle.state() == IdleState.ALL_IDLE) {
                context.close();
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
            context.close();
        }

        private void send(ChannelHandlerContext context, Path file) {
            long size;
            try {
                size = Files.size(file);
            } catch (IOException e) {
                context.close();
                return;
            }
            HttpResponse response =
                    new DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK);
            response.headers()
                    .set(HttpHeaderNames.CONTENT_TYPE, "application/zip")
                    .set(HttpHeaderNames.CONTENT_LENGTH, size)
                    .set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
            context.write(response);
            context.write(new DefaultFileRegion(file.toFile(), 0, size));
            context.writeAndFlush(LastHttpContent.EMPTY_LAST_CONTENT)
                    .addListener(ChannelFutureListener.CLOSE);
        }
    }
}
