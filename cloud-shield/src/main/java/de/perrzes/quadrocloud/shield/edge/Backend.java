package de.perrzes.quadrocloud.shield.edge;

import io.netty.channel.Channel;

record Backend(Upstream upstream, Channel channel) {}
