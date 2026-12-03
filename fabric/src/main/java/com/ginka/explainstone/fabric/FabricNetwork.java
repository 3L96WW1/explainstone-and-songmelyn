/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.ginka.explainstone.fabric;

import com.ginka.explainstone.platform.Network;
import com.ginka.explainstone.speaker.SpeakerNetworking;
import com.ginka.explainstone.speaker.SpeakerPayloads;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public final class FabricNetwork implements Network {
    private static Network clientDelegate;

    public static void setClientDelegate(Network delegate) {
        clientDelegate = delegate;
    }

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.ACTION.id(),
                (server, player, handler, buffer, sender) -> {
                    SpeakerPayloads.Action payload = SpeakerPayloads.Action.read(buffer);
                    server.execute(() -> SpeakerNetworking.handleAction(player, payload));
                });
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.IMPORT.id(),
                (server, player, handler, buffer, sender) -> {
                    SpeakerPayloads.ImportChunk payload = SpeakerPayloads.ImportChunk.read(buffer);
                    server.execute(() -> SpeakerNetworking.handleImport(player, payload));
                });
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.REQUEST.id(),
                (server, player, handler, buffer, sender) -> {
                    SpeakerPayloads.RequestAudio payload = SpeakerPayloads.RequestAudio.read(buffer);
                    server.execute(() -> SpeakerNetworking.handleRequest(player, payload));
                });
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.IMPORT_QUERY.id(),
                (server, player, handler, buffer, sender) -> {
                    SpeakerPayloads.ImportQuery payload = SpeakerPayloads.ImportQuery.read(buffer);
                    server.execute(() -> SpeakerNetworking.handleImportQuery(player, payload));
                });
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.CANCEL.id(),
                (server, player, handler, buffer, sender) -> {
                    SpeakerPayloads.CancelAudio payload = SpeakerPayloads.CancelAudio.read(buffer);
                    server.execute(() -> SpeakerNetworking.handleCancel(player, payload));
                });
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.TRUMPET_ACTION.id(),
                (server, player, handler, buffer, sender) -> {
                    var payload = com.ginka.explainstone.trumpet.TrumpetPayloads.Action.read(buffer);
                    server.execute(() -> com.ginka.explainstone.trumpet.TrumpetNetworking.handleAction(player, payload));
                });
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.TRUMPET_IMPORT_QUERY.id(),
                (server, player, handler, buffer, sender) -> {
                    var payload = com.ginka.explainstone.trumpet.TrumpetPayloads.ImportQuery.read(buffer);
                    server.execute(() -> com.ginka.explainstone.trumpet.TrumpetNetworking.handleImportQuery(player, payload));
                });
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.TRUMPET_IMPORT_CHUNK.id(),
                (server, player, handler, buffer, sender) -> {
                    var payload = com.ginka.explainstone.trumpet.TrumpetPayloads.ImportChunk.read(buffer);
                    server.execute(() -> com.ginka.explainstone.trumpet.TrumpetNetworking.handleImport(player, payload));
                });
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.TRUMPET_PLAY.id(),
                (server, player, handler, buffer, sender) -> {
                    var payload = com.ginka.explainstone.trumpet.TrumpetPayloads.Play.read(buffer);
                    server.execute(() -> com.ginka.explainstone.trumpet.TrumpetNetworking.handleAction(player,
                            new com.ginka.explainstone.trumpet.TrumpetPayloads.Action(payload.slot(), 2, payload.index())));
                });
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.VOICE_CHUNK.id(),
                (server, player, handler, buffer, sender) -> {
                    var payload = com.ginka.explainstone.voice.VoicePayloads.Chunk.read(buffer);
                    server.execute(() -> com.ginka.explainstone.voice.VoiceNetworking.onChunk(player, payload));
                });
        ServerPlayNetworking.registerGlobalReceiver(SpeakerPayloads.Channel.RESYNC.id(),
                (server, player, handler, buffer, sender) -> {
                    SpeakerPayloads.Resync.read(buffer);
                    server.execute(() -> SpeakerNetworking.onJoin(player));
                });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> SpeakerNetworking.onJoin(handler.getPlayer())));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                server.execute(() -> SpeakerNetworking.onDisconnect(handler.getPlayer())));
        // 每 tick 按预算推进下发队列：老实现把整首歌塞进同一 tick，会顶住主线程
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(
                server -> {
                    SpeakerNetworking.tick(server);
                    com.ginka.explainstone.speaker.BroadcastRegistry.tick(server);
                });
        // 把旧版本存在存档里的音频搬到 config 下，否则老存档的歌会"消失"
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(
                com.ginka.explainstone.speaker.ServerAudioStore::migrateLegacy);
    }

    @Override
    public void sendToServer(SpeakerPayloads.Packet payload) {
        if (clientDelegate == null) {
            throw new UnsupportedOperationException("Client networking is not available on this side");
        }
        clientDelegate.sendToServer(payload);
    }

    @Override
    public boolean canSendToServer(SpeakerPayloads.Channel channel) {
        return clientDelegate != null && clientDelegate.canSendToServer(channel);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, SpeakerPayloads.Packet payload) {
        FriendlyByteBuf buffer = PacketByteBufs.create();
        payload.write(buffer);
        ServerPlayNetworking.send(player, payload.type().id(), buffer);
    }
}
