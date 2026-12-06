/*
 * explainstone —— 讲解石 / 颂美铃 / 广播发信器 / 特朗谱
 *
 * 作者 / Author : GINKA_3L96WW1
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.ginka.explainstone.trumpet;

import com.ginka.explainstone.speaker.PlayMode;
import com.ginka.explainstone.speaker.Track;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * 一把特朗谱的全部状态。
 *
 * <p>存在物品的 {@link com.ginka.explainstone.trumpet.TrumpetComponents} 上，所以每把物品
 * 都有一套独立的播放列表和频道设置——把两把特朗谱分别配成不同频道互不干扰。
 *
 * <p>这个 record 同时给 Codec（存档）和 StreamCodec（同步）用，两者必须保持一致，
 * 否则服务端改完客户端看到的还是旧值。
 */
public record TrumpetState(
        List<Track> tracks,
        int selected,
        PlayMode mode,
        int channel,
        boolean receiveMode,
        int volume,
        int audibleRange,
        int transmitRange,
        boolean speakerEnabled) {

    public static final TrumpetState EMPTY = new TrumpetState(
            List.of(), 0, PlayMode.SEQUENCE, 234, false, 100, 40, 512, true);

    /** 选中项夹到合法范围，列表为空时返回 0。 */
    public int resolvedSelected() {
        return this.tracks.isEmpty() ? 0 : Math.max(0, Math.min(this.tracks.size() - 1, this.selected));
    }

    public TrumpetState withTracks(List<Track> tracks) {
        return new TrumpetState(tracks, this.selected, this.mode, this.channel, this.receiveMode,
                this.volume, this.audibleRange, this.transmitRange, this.speakerEnabled);
    }

    public TrumpetState withSelected(int selected) {
        return new TrumpetState(this.tracks, selected, this.mode, this.channel, this.receiveMode,
                this.volume, this.audibleRange, this.transmitRange, this.speakerEnabled);
    }

    public TrumpetState withMode(PlayMode mode) {
        return new TrumpetState(this.tracks, this.selected, mode, this.channel, this.receiveMode,
                this.volume, this.audibleRange, this.transmitRange, this.speakerEnabled);
    }

    public TrumpetState withChannel(int channel) {
        return new TrumpetState(this.tracks, this.selected, this.mode, channel, this.receiveMode,
                this.volume, this.audibleRange, this.transmitRange, this.speakerEnabled);
    }

    public TrumpetState withReceiveMode(boolean receiveMode) {
        return new TrumpetState(this.tracks, this.selected, this.mode, this.channel, receiveMode,
                this.volume, this.audibleRange, this.transmitRange, this.speakerEnabled);
    }

    public TrumpetState withVolume(int volume) {
        return new TrumpetState(this.tracks, this.selected, this.mode, this.channel, this.receiveMode,
                volume, this.audibleRange, this.transmitRange, this.speakerEnabled);
    }

    public TrumpetState withAudibleRange(int audibleRange) {
        return new TrumpetState(this.tracks, this.selected, this.mode, this.channel, this.receiveMode,
                this.volume, audibleRange, this.transmitRange, this.speakerEnabled);
    }

    public TrumpetState withTransmitRange(int transmitRange) {
        return new TrumpetState(this.tracks, this.selected, this.mode, this.channel, this.receiveMode,
                this.volume, this.audibleRange, transmitRange, this.speakerEnabled);
    }

    public TrumpetState withSpeakerEnabled(boolean speakerEnabled) {
        return new TrumpetState(this.tracks, this.selected, this.mode, this.channel, this.receiveMode,
                this.volume, this.audibleRange, this.transmitRange, speakerEnabled);
    }

    // ---------------------------------------------------------------- 存档（NBT）

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Track track : this.tracks) {
            CompoundTag entry = new CompoundTag();
            entry.putString("label", track.label());
            entry.putString("id", track.id());
            list.add(entry);
        }
        tag.put("tracks", list);
        tag.putInt("selected", this.selected);
        tag.putString("mode", this.mode.asString());
        tag.putInt("channel", this.channel);
        tag.putBoolean("receiveMode", this.receiveMode);
        tag.putInt("volume", this.volume);
        tag.putInt("audibleRange", this.audibleRange);
        tag.putInt("transmitRange", this.transmitRange);
        tag.putBoolean("speakerEnabled", this.speakerEnabled);
        return tag;
    }

    public static TrumpetState fromNbt(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            return EMPTY;
        }
        List<Track> tracks = new ArrayList<>();
        ListTag list = tag.getList("tracks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            tracks.add(new Track(entry.getString("label"), entry.getString("id")));
        }
        return new TrumpetState(
                tracks,
                tag.getInt("selected"),
                PlayMode.byName(tag.getString("mode")),
                tag.getInt("channel"),
                tag.getBoolean("receiveMode"),
                tag.contains("volume") ? tag.getInt("volume") : 100,
                tag.contains("audibleRange") ? tag.getInt("audibleRange") : 40,
                tag.contains("transmitRange") ? tag.getInt("transmitRange") : 512,
                !tag.contains("speakerEnabled") || tag.getBoolean("speakerEnabled"));
    }

    // ---------------------------------------------------------------- 同步（网络）

    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.tracks.size());
        for (Track track : this.tracks) {
            buffer.writeUtf(track.label(), 32767);
            buffer.writeUtf(track.id(), 32767);
        }
        buffer.writeVarInt(this.selected);
        buffer.writeUtf(this.mode.asString(), 16);
        buffer.writeVarInt(this.channel);
        buffer.writeBoolean(this.receiveMode);
        buffer.writeVarInt(this.volume);
        buffer.writeVarInt(this.audibleRange);
        buffer.writeVarInt(this.transmitRange);
        buffer.writeBoolean(this.speakerEnabled);
    }

    public static TrumpetState read(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        List<Track> tracks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            tracks.add(new Track(buffer.readUtf(32767), buffer.readUtf(32767)));
        }
        return new TrumpetState(
                tracks,
                buffer.readVarInt(),
                PlayMode.byName(buffer.readUtf(16)),
                buffer.readVarInt(),
                buffer.readBoolean(),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readBoolean());
    }
}
