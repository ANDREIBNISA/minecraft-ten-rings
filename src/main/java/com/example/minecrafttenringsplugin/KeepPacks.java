package com.example.minecrafttenringsplugin;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.minecraft.network.protocol.common.ClientboundResourcePackPopPacket;

/**
 * Keeps every plugin's texture pack on. A plugin that sends its pack with setResourcePack first tells the game to
 * drop all other server packs, which takes away the rings' look. That one message is
 * left out; the plugin's own pack still arrives, next to the others. Taking off a single pack still works.
 */
final class KeepPacks extends ChannelOutboundHandlerAdapter {

    @Override
    public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) throws Exception {
        if (message instanceof ClientboundResourcePackPopPacket pop && pop.id().isEmpty()) {
            promise.trySuccess();
            return;
        }
        super.write(ctx, message, promise);
    }
}
