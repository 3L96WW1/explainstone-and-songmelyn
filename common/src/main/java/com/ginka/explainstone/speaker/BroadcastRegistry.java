/*
 * explainstone —— 讲解石 / 颂美铃 / 广播发信器
 *
 * 作者 / Author : GINKA_3L96WW1
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.ginka.explainstone.speaker;

import com.ginka.explainstone.BroadcastTransmitterBlock;
import com.ginka.explainstone.Explainstone;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 服务端广播登记表：记录每个世界里正在广播的发信器，并把频道与曲目推给附近客户端。 */
public final class BroadcastRegistry {
    public static final double SIGNAL_RANGE = 512.0;

    private static final Map<ResourceKey<Level>, Map<BlockPos, Entry>> ACTIVE = new HashMap<>();
    /**
     * 每个玩家已经拿到过哪个频道的哪一版曲目表。
     *
     * <p>曲目表是广播包里最肥的部分（8 首约 660 字节），而它几乎从不变。
     * 记下「已经发过」之后，后续心跳只带频道、序号和播放进度，包体缩到 10 字节左右。
     */
    private static final Map<UUID, Map<Integer, Integer>> SENT = new HashMap<>();

    private BroadcastRegistry() {
    }

    private record Entry(int channel, List<Track> tracks, int tracksHash, int index, int mode, int range,
                         long session, long startGameTime) {
        Track current() {
            return this.index >= 0 && this.index < this.tracks.size() ? this.tracks.get(this.index) : null;
        }

        int elapsedSeconds(ServerLevel level) {
            return (int) Math.max(0L, (level.getGameTime() - this.startGameTime) / 20L);
        }
    }

    private static String encode(List<Track> tracks) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tracks.size(); i++) {
            if (i > 0) {
                sb.append('\u0002');
            }
            sb.append(tracks.get(i).label()).append('\u0001').append(tracks.get(i).id());
        }
        return sb.toString();
    }

    /** 曲目表的稳定指纹，用来判断「这个玩家是不是已经有这一版了」。 */
    private static int hash(List<Track> tracks) {
        return encode(tracks).hashCode();
    }

    public static void refresh(ServerLevel level, BlockPos pos, SpeakerBlockEntity be) {
        BlockState state = level.getBlockState(pos);
        boolean active = state.getBlock() instanceof BroadcastTransmitterBlock
                && state.getValue(BroadcastTransmitterBlock.PLAYING)
                && be.getSelectedTrack() != null;

        Map<BlockPos, Entry> map = ACTIVE.computeIfAbsent(level.dimension(), k -> new HashMap<>());
        int range = Math.max(32, Math.min(be.maxTransmitRange(), be.getTransmitRange()));
        Entry old = map.get(pos.immutable());
        List<Track> tracks = be.getTracks();
        int tracksHash = hash(tracks);
        // 曲目表没变就沿用同一个 session，客户端据此判断「还需要重传列表吗」
        boolean sameContent = old != null && old.channel() == be.getChannel() && old.tracksHash() == tracksHash;
        long session = sameContent ? old.session() : level.getGameTime();
        long startGameTime = old != null && old.session() == session ? old.startGameTime() : level.getGameTime();
        Entry entry = active
                ? new Entry(be.getChannel(), tracks, tracksHash, be.getSelected(), be.getMode().ordinal(), range,
                        session, startGameTime)
                : null;
        if (entry == null) {
            map.remove(pos.immutable());
        } else {
            map.put(pos.immutable(), entry);
        }

        // 换频道 / 停止播放：先把旧频道的停止消息推到全服，否则旧收信端会一直响。
        if (old != null && (entry == null || old.channel() != entry.channel())) {
            for (ServerPlayer player : level.players()) {
                send(player, old.channel(), null, level);
            }
        }
        if (entry == null) {
            for (ServerPlayer player : level.players()) {
                send(player, be.getChannel(), null, level);
            }
        } else {
            for (ServerPlayer player : level.players()) {
                if (player.blockPosition().closerThan(pos, range)) {
                    send(player, entry.channel(), entry, level);
                }
            }
        }
    }

    public static void forget(ServerLevel level, BlockPos pos) {
        Map<BlockPos, Entry> map = ACTIVE.get(level.dimension());
        if (map == null) {
            return;
        }
        Entry removed = map.remove(pos);
        if (removed == null) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            send(player, removed.channel(), null, level);
        }
    }

    public static void onJoin(ServerPlayer player) {
        // 重新登录后客户端是空的，必须重新把曲目表发一遍
        SENT.remove(player.getUUID());
        ServerLevel level = player.level();
        Map<BlockPos, Entry> map = ACTIVE.get(level.dimension());
        if (map == null) {
            return;
        }
        for (Map.Entry<BlockPos, Entry> e : map.entrySet()) {
            if (player.blockPosition().closerThan(e.getKey(), e.getValue().range())) {
                send(player, e.getValue().channel(), e.getValue(), level);
            }
        }
    }

    public static void stopAll(ServerLevel level) {
        Map<BlockPos, Entry> map = ACTIVE.remove(level.dimension());
        if (map == null) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (player.hasDisconnected()) {
                continue;
            }
            for (Entry entry : map.values()) {
                send(player, entry.channel(), null, level);
            }
        }
        SENT.clear();
    }

    /** 服务器关停时通知所有维度中的在线玩家停播，并清空全部广播状态。 */
    public static void stopAll(MinecraftServer server) {
        try {
            for (ServerLevel level : server.getAllLevels()) {
                stopAll(level);
            }
        } finally {
            reset();
        }
    }

    /** 清空所有广播静态状态（服务器关停完成后调用，避免单人切换存档残留旧世界记录）。 */
    public static void reset() {
        ACTIVE.clear();
        SENT.clear();
    }

    /** 玩家离开时清掉他的「已发过」记录，避免 UUID 复用时误判。 */
    public static void forgetPlayer(ServerPlayer player) {
        SENT.remove(player.getUUID());
    }

    /**
     * 服务端每 tick 推进广播：当前曲目播完就按播放模式换下一首。
     * 之前只有 refresh() 才会更新 index，所以广播永远停在第一首、放完就没声了。喵
     */
    public static void tick(MinecraftServer server) {
        for (Map.Entry<ResourceKey<Level>, Map<BlockPos, Entry>> dimension : ACTIVE.entrySet()) {
            ServerLevel level = server.getLevel(dimension.getKey());
            if (level == null) {
                continue;
            }
            Map<BlockPos, Entry> map = dimension.getValue();
            for (Map.Entry<BlockPos, Entry> entrySet : new java.util.ArrayList<>(map.entrySet())) {
                BlockPos pos = entrySet.getKey();
                Entry entry = entrySet.getValue();
                Track current = entry.current();
                if (current == null || entry.tracks().isEmpty()) {
                    continue;
                }
                int seconds = current.isFile() ? ServerAudioStore.seconds(current.sha1()) : 0;
                if (seconds <= 0 || entry.elapsedSeconds(level) < seconds) {
                    continue;
                }
                PlayMode mode = PlayMode.values()[Math.floorMod(entry.mode(), PlayMode.values().length)];
                int next = switch (mode) {
                    case REPEAT_ONE -> entry.index();
                    case SHUFFLE -> {
                        if (entry.tracks().size() <= 1) {
                            yield 0;
                        }
                        int candidate = level.getRandom().nextInt(entry.tracks().size() - 1);
                        yield candidate >= entry.index() ? candidate + 1 : candidate;
                    }
                    case LOOP -> (entry.index() + 1) % entry.tracks().size();
                    // 顺序：播到最后一首就停（-1 表示没有下一首）
                    case SEQUENCE -> entry.index() + 1 < entry.tracks().size() ? entry.index() + 1 : -1;
                };
                if (next < 0) {
                    // 顺序模式播完最后一首：撤掉广播并通知收信端停止
                    map.remove(pos);
                    for (ServerPlayer player : level.players()) {
                        send(player, entry.channel(), null, level);
                    }
                    BlockState stopState = level.getBlockState(pos);
                    if (stopState.getBlock() instanceof BroadcastTransmitterBlock
                            && stopState.getValue(BroadcastTransmitterBlock.PLAYING)) {
                        level.setBlock(pos, stopState.setValue(BroadcastTransmitterBlock.PLAYING, false), 3);
                    }
                    continue;
                }
                Entry updated = new Entry(entry.channel(), entry.tracks(), entry.tracksHash(), next,
                        entry.mode(), entry.range(), entry.session(), level.getGameTime());
                map.put(pos, updated);
                if (level.getBlockEntity(pos) instanceof SpeakerBlockEntity be) {
                    be.setSelected(next);
                }
                for (ServerPlayer player : level.players()) {
                    if (player.blockPosition().closerThan(pos, entry.range())) {
                        send(player, updated.channel(), updated, level);
                    }
                }
            }
        }
    }

    private static void send(ServerPlayer player, int channel, Entry entry, ServerLevel level) {
        if (entry == null) {
            Explainstone.network().sendToPlayer(player,
                    new SpeakerPayloads.Broadcast(channel, 0, 0, false, "", 0L, 0));
            Map<Integer, Integer> sent = SENT.get(player.getUUID());
            if (sent != null) {
                sent.remove(channel);
                if (sent.isEmpty()) {
                    SENT.remove(player.getUUID());
                }
            }
            return;
        }
        Map<Integer, Integer> sent = SENT.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
        Integer previous = sent.get(channel);
        // 只有曲目表版本变了才带上列表；否则空串，客户端沿用自己手上的
        boolean includeTracks = previous == null || previous != entry.tracksHash();
        if (includeTracks) {
            sent.put(channel, entry.tracksHash());
        }
        Explainstone.network().sendToPlayer(player, new SpeakerPayloads.Broadcast(
                entry.channel(), entry.mode(), entry.index(), true,
                includeTracks ? encode(entry.tracks()) : "",
                entry.session(), entry.elapsedSeconds(level)));
    }
}
