/*
 * explainstone —— 讲解石 / 颂美铃 / 广播发信器 / 特朗谱
 *
 * 作者 / Author : GINKA_3L96WW1
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0.
 */
package com.ginka.explainstone.trumpet;

import com.ginka.explainstone.speaker.SpeakerPayloads;
import net.minecraft.network.FriendlyByteBuf;

/**
 * 特朗谱的网络包。
 *
 * <p>物品不像方块有坐标可以定位，所以这里用「玩家背包槽位号」作标识：
 * 界面打开时记下手上那格的槽位，后续所有操作都带着它，服务端据此改对应格子的物品。
 * 槽位变了（玩家换手、丢出物品）服务端会直接忽略，不会改错东西。
 */
public final class TrumpetPayloads {
    private TrumpetPayloads() {
    }

    /** 界面里的一次操作，语义与方块版的 SpeakerPayloads.Action 一致。 */
    public record Action(int slot, int action, int value) implements SpeakerPayloads.Packet {
        @Override
        public SpeakerPayloads.Channel type() {
            return SpeakerPayloads.Channel.TRUMPET_ACTION;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(this.slot);
            buffer.writeVarInt(this.action);
            buffer.writeVarInt(this.value);
        }

        public static Action read(FriendlyByteBuf buffer) {
            return new Action(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
        }
    }

    /** 导入前问服务端是否已有这份音频。 */
    public record ImportQuery(int slot, String label, String sha1, int total) implements SpeakerPayloads.Packet {
        @Override
        public SpeakerPayloads.Channel type() {
            return SpeakerPayloads.Channel.TRUMPET_IMPORT_QUERY;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(this.slot);
            buffer.writeUtf(this.label, 32767);
            buffer.writeUtf(this.sha1, 128);
            buffer.writeVarInt(this.total);
        }

        public static ImportQuery read(FriendlyByteBuf buffer) {
            return new ImportQuery(buffer.readVarInt(), buffer.readUtf(32767),
                    buffer.readUtf(128), buffer.readVarInt());
        }
    }

    /** 导入分片。 */
    public record ImportChunk(int slot, String label, String sha1, int index, int total, byte[] data)
            implements SpeakerPayloads.Packet {
        @Override
        public SpeakerPayloads.Channel type() {
            return SpeakerPayloads.Channel.TRUMPET_IMPORT_CHUNK;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(this.slot);
            buffer.writeUtf(this.label, 32767);
            buffer.writeUtf(this.sha1, 128);
            buffer.writeVarInt(this.index);
            buffer.writeVarInt(this.total);
            buffer.writeByteArray(this.data);
        }

        public static ImportChunk read(FriendlyByteBuf buffer) {
            return new ImportChunk(buffer.readVarInt(), buffer.readUtf(32767), buffer.readUtf(128),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readByteArray());
        }
    }

    /** 服务端 → 客户端：某把特朗谱的状态变了。 */
    public record StateSync(int slot, TrumpetState state) implements SpeakerPayloads.Packet {
        @Override
        public SpeakerPayloads.Channel type() {
            return SpeakerPayloads.Channel.TRUMPET_STATE;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(this.slot);
            this.state.write(buffer);
        }

        public static StateSync read(FriendlyByteBuf buffer) {
            return new StateSync(buffer.readVarInt(), TrumpetState.read(buffer));
        }
    }

    /** 客户端 → 服务端：点列表里某一首发声（等价于「选中 + 播放」）。 */
    public record Play(int slot, int index) implements SpeakerPayloads.Packet {
        @Override
        public SpeakerPayloads.Channel type() {
            return SpeakerPayloads.Channel.TRUMPET_PLAY;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(this.slot);
            buffer.writeVarInt(this.index);
        }

        public static Play read(FriendlyByteBuf buffer) {
            return new Play(buffer.readVarInt(), buffer.readVarInt());
        }
    }
}
