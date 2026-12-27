package com.example.minecrafttenringsplugin;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import net.kyori.adventure.key.Key;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Sends the texture pack to players over the normal Minecraft port, so nothing has to be uploaded and no extra port
 * has to be opened. Looks at the first bytes of every new connection: a web request is answered here, and
 * anything else is passed on to the game untouched.
 */
final class PackServer extends ChannelInboundHandlerAdapter {

    private static final Key LISTENER = Key.key(RingItem.NAMESPACE, "packs");
    private static final byte[] GET = "GET ".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_REQUEST = 8192;

    private final Map<String, byte[]> packs;
    private ByteBuf received;

    PackServer(Map<String, byte[]> packs) {
        this.packs = packs;
    }

    static void start(TexturePack pack, Logger logger) {
        Map<String, byte[]> packs = Map.of(path(pack), pack.bytes());
        // Before everything else, so the game never sees the web requests.
        ChannelInitializeListenerHolder.addListener(LISTENER, channel -> {
            channel.pipeline().addFirst("tenrings_pack", new PackServer(packs));
            // Right after the game's own handler, where messages aren't turned into bytes yet.
            channel.pipeline().addBefore("packet_handler", "tenrings_keep_packs", new KeepPacks());
        });
        logger.info("The texture is sent over the normal Minecraft port.");
    }

    static void stop() {
        ChannelInitializeListenerHolder.removeListener(LISTENER);
    }

    /** Named after the checksum, so a changed pack is never confused with an old one. */
    static String path(TexturePack pack) {
        return "/" + RingItem.NAMESPACE + "/" + pack.sha1() + ".zip";
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object message) {
        if (!(message instanceof ByteBuf data)) {
            ctx.fireChannelRead(message);
            return;
        }
        received = received == null ? data : Unpooled.wrappedBuffer(received, data);
        int length = received.readableBytes();
        for (int i = 0; i < Math.min(GET.length, length); i++) {
            if (received.getByte(received.readerIndex() + i) != GET[i]) {
                // Not a web request, so it's a Minecraft client.
                stepAside(ctx);
                return;
            }
        }
        if (length < GET.length) {
            return;
        }
        String request = received.toString(StandardCharsets.ISO_8859_1);
        if (request.contains("\r\n\r\n")) {
            if (request.startsWith("GET /" + RingItem.NAMESPACE + "/")) {
                answer(ctx, request);
            } else {
                // Another plugin may send its downloads the same way.
                stepAside(ctx);
            }
        } else if (length > MAX_REQUEST) {
            ctx.close();
        }
    }

    /** Leaves this connection to whatever comes next, for good. */
    private void stepAside(ChannelHandlerContext ctx) {
        ByteBuf all = received;
        received = null;
        ctx.pipeline().remove(this);
        ctx.fireChannelRead(all);
    }

    private void answer(ChannelHandlerContext ctx, String request) {
        received.release();
        received = null;
        Channel channel = ctx.channel();
        // The game drops connections that send nothing for 30 seconds, which would cut off slow downloads.
        if (channel.pipeline().get(ReadTimeoutHandler.class) != null) {
            channel.pipeline().remove(ReadTimeoutHandler.class);
        }
        var limit = ctx.executor().schedule(() -> channel.close(), 30, TimeUnit.MINUTES);
        channel.closeFuture().addListener(closed -> limit.cancel(false));
        channel.config().setAutoRead(false);

        String[] parts = request.split(" ", 3);
        byte[] pack = parts.length < 3 ? null : packs.get(parts[1]);
        byte[] body = pack == null ? new byte[0] : pack;
        String head = "HTTP/1.1 " + (pack == null ? "404 Not Found" : "200 OK") + "\r\n"
                + "Content-Type: application/zip\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n";
        ctx.writeAndFlush(Unpooled.wrappedBuffer(head.getBytes(StandardCharsets.US_ASCII), body))
                .addListener(ChannelFutureListener.CLOSE);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        if (received != null) {
            received.release();
            received = null;
        }
        ctx.fireChannelInactive();
    }
}
