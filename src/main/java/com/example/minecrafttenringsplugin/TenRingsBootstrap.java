package com.example.minecrafttenringsplugin;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;

import java.nio.file.Path;

/** Runs while the server is starting, before any world is loaded. */
public final class TenRingsBootstrap implements PluginBootstrap {

    @Override
    public void bootstrap(BootstrapContext context) {
        Path data = context.getDataDirectory();
        OldJarGuard.check(data.getParent(), data, context.getLogger());
    }
}
