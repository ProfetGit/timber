package io.github.profetgit.vanillatimber.platform.forge;

import io.github.profetgit.vanillatimber.client.TimberClient;
import io.github.profetgit.vanillatimber.net.ChopCells;
import io.github.profetgit.vanillatimber.net.Settings;
import io.github.profetgit.vanillatimber.net.TreeFall;
import io.github.profetgit.vanillatimber.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.network.PacketDistributor;

// Forge client events into TimberClient; ForgeEntry calls it on the client only
final class ForgeClientEntry implements Platform.Client {
    private ForgeClientEntry() {
    }

    static void register() {
        TimberClient.init(new ForgeClientEntry());
        io.github.profetgit.vanillatimber.client.ChopModels.register(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus());
        net.minecraftforge.fml.ModLoadingContext.get().registerExtensionPoint(net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory.class,
            () -> new net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> io.github.profetgit.vanillatimber.client.ConfigHook.create(parent)));
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> TimberClient.joined());
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> TimberClient.left());
        MinecraftForge.EVENT_BUS.addListener((TickEvent.LevelTickEvent.Post e) -> {
            if (e.level instanceof ClientLevel level) TimberClient.levelTick(level);
        });
    }

    // the server only sends it when the channel is present, so this runs on a client only
    static void received(TreeFall msg) {
        TimberClient.received(msg);
    }

    static void received(Settings msg) {
        TimberClient.received(msg);
    }

    static void received(ChopCells msg) {
        TimberClient.received(msg);
    }

    // the channel covers both payloads
    @Override
    public boolean canSendToServer(CustomPacketPayload.Type<?> type) {
        ClientPacketListener c = Minecraft.getInstance().getConnection();
        return c != null && ForgeEntry.channel.isRemotePresent(c.getConnection());
    }

    @Override
    public void sendToServer(CustomPacketPayload payload) {
        ForgeEntry.channel.send(payload, PacketDistributor.SERVER.noArg());
    }
}
