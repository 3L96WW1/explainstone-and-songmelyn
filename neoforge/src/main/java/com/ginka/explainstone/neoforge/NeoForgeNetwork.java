/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.ginka.explainstone.neoforge;

import com.ginka.explainstone.platform.Network;
import com.ginka.explainstone.speaker.SpeakerNetworking;
import com.ginka.explainstone.speaker.SpeakerPayloads;
import com.ginka.explainstone.trumpet.TrumpetNetworking;
import com.ginka.explainstone.trumpet.TrumpetPayloads;
import com.ginka.explainstone.voice.VoiceNetworking;
import com.ginka.explainstone.voice.VoicePayloads;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class NeoForgeNetwork implements Network {
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(SpeakerPayloads.Action.ID, SpeakerPayloads.Action.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        SpeakerNetworking.handleAction((ServerPlayer) context.player(), payload)));
        registrar.playToServer(SpeakerPayloads.ImportQuery.ID, SpeakerPayloads.ImportQuery.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        SpeakerNetworking.handleImportQuery((ServerPlayer) context.player(), payload)));
        registrar.playToServer(SpeakerPayloads.ImportChunk.ID, SpeakerPayloads.ImportChunk.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        SpeakerNetworking.handleImport((ServerPlayer) context.player(), payload)));
        registrar.playToServer(SpeakerPayloads.RequestAudio.ID, SpeakerPayloads.RequestAudio.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        SpeakerNetworking.handleRequest((ServerPlayer) context.player(), payload)));
        registrar.playToServer(SpeakerPayloads.CancelAudio.ID, SpeakerPayloads.CancelAudio.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        SpeakerNetworking.handleCancel((ServerPlayer) context.player(), payload)));
        registrar.playToServer(SpeakerPayloads.Resync.ID, SpeakerPayloads.Resync.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        SpeakerNetworking.onJoin((ServerPlayer) context.player())));
        registrar.playToServer(TrumpetPayloads.Action.ID, TrumpetPayloads.Action.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        TrumpetNetworking.handleAction((ServerPlayer) context.player(), payload)));
        registrar.playToServer(TrumpetPayloads.ImportQuery.ID, TrumpetPayloads.ImportQuery.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        TrumpetNetworking.handleImportQuery((ServerPlayer) context.player(), payload)));
        registrar.playToServer(TrumpetPayloads.ImportChunk.ID, TrumpetPayloads.ImportChunk.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        TrumpetNetworking.handleImport((ServerPlayer) context.player(), payload)));
        registrar.playToServer(TrumpetPayloads.Play.ID, TrumpetPayloads.Play.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        TrumpetNetworking.handleAction((ServerPlayer) context.player(),
                                new TrumpetPayloads.Action(payload.slot(), 2, payload.index()))));
        // S2C 包必须在两端都注册，否则独立服务端会因通道缺失拒绝连接。
        // 处理器只在客户端执行，客户端类引用只在执行时解析，不会在服务端加载。喵
        registrar.playToClient(SpeakerPayloads.AudioMeta.ID, SpeakerPayloads.AudioMeta.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                        com.ginka.explainstone.client.audio.SpeakerAudioCache.onAudioMeta(payload);
                }));
        registrar.playToClient(SpeakerPayloads.AudioChunk.ID, SpeakerPayloads.AudioChunk.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                        com.ginka.explainstone.client.audio.SpeakerAudioCache.onAudioChunk(payload);
                }));
        registrar.playToClient(SpeakerPayloads.ImportReply.ID, SpeakerPayloads.ImportReply.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                        com.ginka.explainstone.client.audio.SpeakerAudioCache.onImportReply(payload);
                }));
        registrar.playToClient(SpeakerPayloads.Broadcast.ID, SpeakerPayloads.Broadcast.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                        com.ginka.explainstone.client.audio.SpeakerAudioCache.onBroadcast(payload);
                }));
        registrar.playToClient(TrumpetPayloads.StateSync.ID, TrumpetPayloads.StateSync.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                        com.ginka.explainstone.client.TrumpetPanel.onStateSync(payload);
                }));
        registrar.playToClient(VoicePayloads.Frame.ID, VoicePayloads.Frame.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                        com.ginka.explainstone.voice.VoiceManager.onFrame(payload);
                }));
        registrar.playToClient(VoicePayloads.Speaking.ID, VoicePayloads.Speaking.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                        com.ginka.explainstone.voice.VoiceManager.onSpeaking(payload);
                }));
        registrar.playToServer(VoicePayloads.Chunk.ID, VoicePayloads.Chunk.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        VoiceNetworking.onChunk((ServerPlayer) context.player(), payload)));
    }

    @Override
    public void sendToServer(CustomPacketPayload payload) {
        ClientPacketDistributor.sendToServer(payload);
    }

    @Override
    public boolean canSendToServer(CustomPacketPayload.Type<?> id) {
        return true;
    }

    @Override
    public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }
}
