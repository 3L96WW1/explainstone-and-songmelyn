/*
 * explainstone —— 讲解石 / 颂美铃 / 广播发信器
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.ginka.explainstone.speaker;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Packet payloads shared by Fabric and Forge on 1.20.1. */
public final class SpeakerPayloads {
    public static final int ACTION_PLAY = 0;
    public static final int ACTION_STOP = 1;
    public static final int ACTION_CYCLE_MODE = 2;
    public static final int ACTION_TOGGLE_REDSTONE = 3;
    public static final int ACTION_SELECT = 4;
    public static final int ACTION_REMOVE_TRACK = 5;
    public static final int ACTION_PLAY_INDEX = 6;
    public static final int ACTION_SET_CHANNEL = 7;
    public static final int ACTION_TOGGLE_RECEIVE = 8;
    public static final int ACTION_SET_TIMER = 9;
    public static final int ACTION_TOGGLE_ENABLED = 10;
    public static final int ACTION_SET_TRANSMIT_RANGE = 11;
    public static final int ACTION_SET_AUDIBLE_RANGE = 12;
    public static final int ACTION_SET_VOLUME = 13;

    public static final int CHUNK_SIZE = 8000;

    public enum Channel {
        ACTION("speaker_action"),
        IMPORT("speaker_import"),
        REQUEST("speaker_request"),
        RESYNC("speaker_resync"),
        AUDIO("speaker_audio"),
        BROADCAST("speaker_broadcast"),
        IMPORT_QUERY("speaker_import_query"),
        IMPORT_REPLY("speaker_import_reply"),
        AUDIO_META("speaker_audio_meta"),
        CANCEL("speaker_cancel"),
        // 特朗谱（手持喇叭）
        TRUMPET_ACTION("trumpet_action"),
        TRUMPET_IMPORT_QUERY("trumpet_import_query"),
        TRUMPET_IMPORT_CHUNK("trumpet_import_chunk"),
        TRUMPET_PLAY("trumpet_play"),
        TRUMPET_STATE("trumpet_state"),
        // 语音
        VOICE_CHUNK("voice_chunk"),
        VOICE_FRAME("voice_frame"),
        VOICE_SPEAKING("voice_speaking");

        private final ResourceLocation id;

        Channel(String path) {
            this.id = new ResourceLocation("explainstone", path);
        }

        public ResourceLocation id() {
            return this.id;
        }
    }

    public interface Packet {
        Channel type();

        void write(FriendlyByteBuf buffer);
    }

    private SpeakerPayloads() {
    }

    public record Action(BlockPos pos, int action, int value) implements Packet {
        @Override
        public Channel type() {
            return Channel.ACTION;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeBlockPos(this.pos);
            buffer.writeVarInt(this.action);
            buffer.writeVarInt(this.value);
        }

        public static Action read(FriendlyByteBuf buffer) {
            return new Action(buffer.readBlockPos(), buffer.readVarInt(), buffer.readVarInt());
        }
    }

    public record ImportChunk(BlockPos pos, String label, String sha1, int index, int total, byte[] data)
            implements Packet {
        @Override
        public Channel type() {
            return Channel.IMPORT;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeBlockPos(this.pos);
            buffer.writeUtf(this.label);
            buffer.writeUtf(this.sha1);
            buffer.writeVarInt(this.index);
            buffer.writeVarInt(this.total);
            buffer.writeByteArray(this.data);
        }

        public static ImportChunk read(FriendlyByteBuf buffer) {
            return new ImportChunk(buffer.readBlockPos(), buffer.readUtf(), buffer.readUtf(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readByteArray());
        }
    }

    /** 请求音频；{@code fromChunk} 是客户端已有的下一个分片号，用于断点续传。 */
    public record RequestAudio(String sha1, int fromChunk) implements Packet {
        @Override
        public Channel type() {
            return Channel.REQUEST;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeUtf(this.sha1);
            buffer.writeVarInt(this.fromChunk);
        }

        public static RequestAudio read(FriendlyByteBuf buffer) {
            return new RequestAudio(buffer.readUtf(), buffer.readVarInt());
        }
    }

    public record Resync() implements Packet {
        @Override
        public Channel type() {
            return Channel.RESYNC;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
        }

        public static Resync read(FriendlyByteBuf buffer) {
            return new Resync();
        }
    }

    public record Broadcast(int channel, int mode, int index, boolean active, String tracks,
                            long session, int elapsedSeconds) implements Packet {
        @Override
        public Channel type() {
            return Channel.BROADCAST;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(this.channel);
            buffer.writeVarInt(this.mode);
            buffer.writeVarInt(this.index);
            buffer.writeBoolean(this.active);
            buffer.writeUtf(this.tracks);
            buffer.writeLong(this.session);
            buffer.writeVarInt(this.elapsedSeconds);
        }

        public static Broadcast read(FriendlyByteBuf buffer) {
            return new Broadcast(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readBoolean(), buffer.readUtf(), buffer.readLong(), buffer.readVarInt());
        }
    }

    /** 一个音频分片。总量与时长由 {@link AudioMeta} 先告知，这里只带序号，包体更小。 */
    public record AudioChunk(String sha1, int index, byte[] data) implements Packet {
        @Override
        public Channel type() {
            return Channel.AUDIO;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeUtf(this.sha1);
            buffer.writeVarInt(this.index);
            buffer.writeByteArray(this.data);
        }

        public static AudioChunk read(FriendlyByteBuf buffer) {
            return new AudioChunk(buffer.readUtf(), buffer.readVarInt(), buffer.readByteArray());
        }
    }

    /** 下发前的元信息：总分片数、字节数、时长（秒）。 */
    public record AudioMeta(String sha1, int total, int bytes, int seconds) implements Packet {
        @Override
        public Channel type() {
            return Channel.AUDIO_META;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeUtf(this.sha1);
            buffer.writeVarInt(this.total);
            buffer.writeVarInt(this.bytes);
            buffer.writeVarInt(this.seconds);
        }

        public static AudioMeta read(FriendlyByteBuf buffer) {
            return new AudioMeta(buffer.readUtf(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
        }
    }

    /**
     * 导入前先问一句服务端有没有这份数据（按 sha1）。
     * 服务端已有就不用再传，省掉整首歌的上传流量。
     */
    public record ImportQuery(BlockPos pos, String label, String sha1, int total) implements Packet {
        @Override
        public Channel type() {
            return Channel.IMPORT_QUERY;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeBlockPos(this.pos);
            buffer.writeUtf(this.label);
            buffer.writeUtf(this.sha1);
            buffer.writeVarInt(this.total);
        }

        public static ImportQuery read(FriendlyByteBuf buffer) {
            return new ImportQuery(buffer.readBlockPos(), buffer.readUtf(), buffer.readUtf(), buffer.readVarInt());
        }
    }

    /** 服务端回答：已经有（fromChunk = total，表示不用传）还是从第几片开始传。 */
    public record ImportReply(String sha1, int fromChunk) implements Packet {
        @Override
        public Channel type() {
            return Channel.IMPORT_REPLY;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeUtf(this.sha1);
            buffer.writeVarInt(this.fromChunk);
        }

        public static ImportReply read(FriendlyByteBuf buffer) {
            return new ImportReply(buffer.readUtf(), buffer.readVarInt());
        }
    }

    /** 停播/切歌时告诉服务端别再发了。 */
    public record CancelAudio(String sha1) implements Packet {
        @Override
        public Channel type() {
            return Channel.CANCEL;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeUtf(this.sha1);
        }

        public static CancelAudio read(FriendlyByteBuf buffer) {
            return new CancelAudio(buffer.readUtf());
        }
    }
}
