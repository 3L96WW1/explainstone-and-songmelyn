/*
 * explainstone —— 讲解石 / 颂美铃 / 广播发信器 / 特朗谱
 *
 * 作者 / Author : GINKA_3L96WW1
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0.
 */
package com.ginka.explainstone.voice;

import com.ginka.explainstone.speaker.SpeakerPayloads;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/**
 * 语音包。
 *
 * <p>每包就是一段 20ms 的 Opus 数据（约 200 字节），固定头只有序号与发送者，
 * 没有音频数据的冗余。走 Minecraft 自己的连接，不需要再实现一遍 UDP 重传。
 */
public final class VoicePayloads {
    private VoicePayloads() {
    }

    /** 客户端 → 服务端：我这一帧的声音。 */
    public record Chunk(int sequence, byte[] opus) implements SpeakerPayloads.Packet {
        @Override
        public SpeakerPayloads.Channel type() {
            return SpeakerPayloads.Channel.VOICE_CHUNK;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(this.sequence);
            buffer.writeByteArray(this.opus);
        }

        public static Chunk read(FriendlyByteBuf buffer) {
            return new Chunk(buffer.readVarInt(), buffer.readByteArray());
        }
    }

    /** 服务端 → 客户端：谁的这一帧。 */
    public record Frame(UUID sender, int sequence, byte[] opus) implements SpeakerPayloads.Packet {
        @Override
        public SpeakerPayloads.Channel type() {
            return SpeakerPayloads.Channel.VOICE_FRAME;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeUUID(this.sender);
            buffer.writeVarInt(this.sequence);
            buffer.writeByteArray(this.opus);
        }

        public static Frame read(FriendlyByteBuf buffer) {
            return new Frame(buffer.readUUID(), buffer.readVarInt(), buffer.readByteArray());
        }
    }

    /** 服务端 → 客户端：开麦状态变了（有人开始/停止说话），用来画左下角的麦克风图标。 */
    public record Speaking(UUID who, boolean speaking) implements SpeakerPayloads.Packet {
        @Override
        public SpeakerPayloads.Channel type() {
            return SpeakerPayloads.Channel.VOICE_SPEAKING;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeUUID(this.who);
            buffer.writeBoolean(this.speaking);
        }

        public static Speaking read(FriendlyByteBuf buffer) {
            return new Speaking(buffer.readUUID(), buffer.readBoolean());
        }
    }
}
