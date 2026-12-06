/*
 * explainstone —— 讲解石 / 颂美铃 / 广播发信器（Minecraft 1.21.1 模组（Fabric + NeoForge））
 *
 *  作者 / Author : GINKA_3L96WW1
 *
 * 本文件由作者手工编写；贴图与模型由 tools/ 下的脚本程序化生成。
 * 保留此注释即可随意修改、分发。 喵
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.ginka.explainstone.client.audio;

import com.ginka.explainstone.Explainstone;
import com.ginka.explainstone.SpeakerBlock;
import com.ginka.explainstone.speaker.PlayMode;
import com.ginka.explainstone.speaker.SpeakerBlockEntity;
import com.ginka.explainstone.speaker.SpeakerPayloads;
import com.ginka.explainstone.speaker.Track;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Client-side playback coordinator. The actual OpenAL device/context belongs to
 * Minecraft's SoundEngine; each speaker is a streaming {@link SpeakerSoundInstance}.
 */
public final class SpeakerAudio {
    private static final Logger LOGGER = LoggerFactory.getLogger("explainstone-audio");
    private static final int SCAN_INTERVAL = 20;

    public interface SpeakerSoundFactory {
        SpeakerSoundInstance create(BlockPos pos, Track track, int audibleRange, int volume, double startOffsetSeconds);
    }

    private static final Map<BlockPos, Active> ACTIVE = new HashMap<>();
    private static final Map<Integer, BroadcastInfo> BROADCASTS = new HashMap<>();
    private static final Map<String, Long> LOCAL_START = new HashMap<>();
    private static final Set<String> REQUESTED = new HashSet<>();
    private static final List<java.util.function.Consumer<String>> AUDIO_LISTENERS = new ArrayList<>();
    private static final Random RANDOM = new Random();

    private static SpeakerSoundFactory factory;
    private static List<BlockPos> speakers = List.of();
    private static int tickCounter;
    private static long clock;
    private static boolean initialised;
    private static boolean warnedMissingFactory;

    private record BroadcastInfo(PlayMode mode, int index, List<Track> tracks, long session,
                                  int elapsedSeconds, long receivedClock) {
    }

    private static final class Active {
        private final SpeakerSoundInstance sound;
        private final Track track;
        private final int index;
        private final int selected;
        private final PlayMode mode;
        private final boolean receive;

        private Active(SpeakerSoundInstance sound, Track track, int index, int selected, PlayMode mode, boolean receive) {
            this.sound = sound;
            this.track = track;
            this.index = index;
            this.selected = selected;
            this.mode = mode;
            this.receive = receive;
        }
    }

    private SpeakerAudio() {
    }

    public static void setSoundFactory(SpeakerSoundFactory newFactory) {
        factory = newFactory;
    }

    /** 给特朗谱这类「非方块声源」复用同一套声音实现。 */
    public static SpeakerSoundInstance createSound(BlockPos pos, Track track, int audibleRange, int volume,
                                                   double startOffsetSeconds) {
        return factory == null ? null : factory.create(pos, track, audibleRange, volume, startOffsetSeconds);
    }

    /** 音频下载完成时通知所有监听者（特朗谱要借此重开还没起来的声音）。 */
    public static void addAudioListener(java.util.function.Consumer<String> listener) {
        AUDIO_LISTENERS.add(listener);
    }

    /** 某频道上广播的只读快照，给特朗谱的收信模式用。 */
    public record BroadcastView(List<Track> tracks, int index, double elapsed) {
    }

    public static BroadcastView broadcastView(int channel) {
        BroadcastInfo info = BROADCASTS.get(channel);
        if (info == null || info.tracks().isEmpty()) {
            return null;
        }
        int index = Math.max(0, Math.min(info.tracks().size() - 1, info.index()));
        return new BroadcastView(info.tracks(), index, broadcastElapsed(info));
    }

    public static void init() {
        initialised = true;
    }

    public static void shutdown() {
        stopAll();
        BROADCASTS.clear();
        LOCAL_START.clear();
        REQUESTED.clear();
        speakers = List.of();
        clock = 0L;
        tickCounter = 0;
        initialised = false;
    }

    public static void tick(Minecraft client) {
        if (!initialised) {
            init();
        }
        if (factory == null) {
            if (!warnedMissingFactory) {
                warnedMissingFactory = true;
                LOGGER.warn("Sound factory is not installed; speaker playback disabled");
            }
            return;
        }

        ClientLevel world = client.level;
        LocalPlayer player = client.player;
        if (world == null || player == null) {
            stopAll();
            BROADCASTS.clear();
            LOCAL_START.clear();
            speakers = List.of();
            return;
        }

        if (!client.isPaused()) {
            clock++;
        }
        if (tickCounter++ % SCAN_INTERVAL == 0) {
            scan(world, player.blockPosition());
        }

        SoundManager soundManager = client.getSoundManager();
        Set<BlockPos> seen = new HashSet<>();

        for (BlockPos pos : speakers) {
            if (!(world.getBlockEntity(pos) instanceof SpeakerBlockEntity be) || !be.isSpeakerEnabled()) {
                continue;
            }
            seen.add(pos);

            if (be.isReceiveMode()) {
                BroadcastInfo info = BROADCASTS.get(be.getChannel());
                // 超过 6 秒没收到心跳就当作信号已断（走出 512/1024 格后服务端不再推）喵
                if (info == null || info.tracks().isEmpty() || clock - info.receivedClock() > 120L) {
                    stop(pos);
                    continue;
                }
                int index = Math.max(0, Math.min(info.tracks().size() - 1, info.index()));
                Track track = info.tracks().get(index);
                double offset = broadcastElapsed(info);
                Active active = ACTIVE.get(pos);
                if (active == null || !active.receive || !active.track.equals(track)
                        || active.index != index || !isActive(active)) {
                    stop(pos);
                    play(soundManager, pos, track, index, index, PlayMode.SEQUENCE, true,
                            be.getAudibleRange(), be.getVolume(), offset);
                } else {
                    active.sound.update(be.getAudibleRange(), be.getVolume());
                }
                spawnNotes(world, pos);
            } else if (isPlaying(world, pos)) {
                List<Track> tracks = List.copyOf(be.getTracks());
                if (tracks.isEmpty()) {
                    stop(pos);
                    continue;
                }
                int selected = Math.max(0, Math.min(tracks.size() - 1, be.getSelected()));
                Track selectedTrack = tracks.get(selected);
                long localStart = LOCAL_START.computeIfAbsent(selectedTrack.id(), id -> clock);
                double localOffset = Math.max(0L, clock - localStart) / 20.0;
                Active active = ACTIVE.get(pos);
                if (active == null || active.receive || active.selected != selected) {
                    stop(pos);
                    play(soundManager, pos, selectedTrack, selected, selected, be.getMode(), false,
                            be.getAudibleRange(), be.getVolume(), localOffset);
                } else if (!isActive(active)) {
                    int next = switch (active.mode) {
                        case REPEAT_ONE -> active.index;
                        case SHUFFLE -> {
                            if (tracks.size() <= 1) {
                                yield 0;
                            }
                            // 用方块坐标+当前序号做种子，所有客户端选出同一首喵
                            int candidate = shufflePick(pos, tracks.size(), active.index);
                            yield candidate >= active.index ? candidate + 1 : candidate;
                        }
                        case LOOP -> (active.index + 1) % tracks.size();
                        // 顺序：播到最后一首就停
                        case SEQUENCE -> active.index + 1 < tracks.size() ? active.index + 1 : -1;
                    };
                    if (next < 0) {
                        stop(pos);
                        continue;
                    }
                    stop(pos);
                    Track nextTrack = tracks.get(next);
                    long start = LOCAL_START.computeIfAbsent(nextTrack.id(), id -> clock);
                    play(soundManager, pos, nextTrack, next, selected, active.mode, false,
                            be.getAudibleRange(), be.getVolume(), Math.max(0L, clock - start) / 20.0);
                } else {
                    active.sound.update(be.getAudibleRange(), be.getVolume());
                }
                spawnNotes(world, pos);
            } else {
                stop(pos);
            }
        }

        Iterator<Map.Entry<BlockPos, Active>> iterator = ACTIVE.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<BlockPos, Active> entry = iterator.next();
            if (!seen.contains(entry.getKey())) {
                entry.getValue().sound.stop();
                soundManager.stop(entry.getValue().sound);
                iterator.remove();
            }
        }

        LOCAL_START.keySet().removeIf(id -> ACTIVE.values().stream()
                .noneMatch(active -> !active.receive && active.track.id().equals(id)));

        if (clock % 40 == 0) {
            for (BlockPos pos : speakers) {
                if (world.getBlockEntity(pos) instanceof SpeakerBlockEntity be
                        && be.isReceiveMode()
                        && Explainstone.network().canSendToServer(SpeakerPayloads.Resync.ID)) {
                    BroadcastInfo info = BROADCASTS.get(be.getChannel());
                    if (info == null || clock - info.receivedClock() > 120L) {
                        Explainstone.network().sendToServer(new SpeakerPayloads.Resync());
                        LOGGER.info("request broadcast resync for ch={}", be.getChannel());
                        break;
                    }
                }
            }
        }
    }

    private static boolean isActive(Active active) {
        // Do not poll SoundManager.isActive here: a streaming sound is not active
        // until its asynchronous stream has been attached. Restarting on that gap
        // cancels every stream before it can play.
        return !active.sound.isStopped();
    }

    private static void play(SoundManager soundManager, BlockPos pos, Track track, int index, int selected,
                             PlayMode mode, boolean receive, int range, int volume, double startOffsetSeconds) {
        requestAudio(track);
        SpeakerSoundInstance sound = factory.create(pos, track, range, volume, startOffsetSeconds);
        ACTIVE.put(pos, new Active(sound, track, index, selected, mode, receive));
        try {
            soundManager.play(sound);
        } catch (RuntimeException error) {
            // 别的模组改过 SoundEngine 时不要让整个播放路径崩掉，记一条日志即可喵
            LOGGER.warn("播放失败 pos={} track={}", pos.toShortString(), track.id(), error);
            ACTIVE.remove(pos);
            return;
        }
        if (receive) {
            LOGGER.info("receive voice start pos={} track={}", pos.toShortString(), track.id());
        } else {
            LOGGER.info("local voice start pos={} track={}", pos.toShortString(), track);
        }
    }

    private static void stop(BlockPos pos) {
        Active active = ACTIVE.remove(pos);
        if (active != null) {
            active.sound.stop();
            Minecraft.getInstance().getSoundManager().stop(active.sound);
            if (!AudioSources.hasLocal(active.track)) {
                // 还没下载完就停播了，告诉服务端别再发了，省下剩下的流量
                cancelAudio(active.track);
            }
        }
    }

    private static void stopAll() {
        SoundManager soundManager = Minecraft.getInstance().getSoundManager();
        for (Active active : ACTIVE.values()) {
            active.sound.stop();
            soundManager.stop(active.sound);
            if (!AudioSources.hasLocal(active.track)) {
                cancelAudio(active.track);
            }
        }
        ACTIVE.clear();
    }

    private static void spawnNotes(ClientLevel world, BlockPos pos) {
        var random = world.getRandom();
        if (random.nextInt(5) != 0) {
            return;
        }
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 1.05;
        double z = pos.getZ() + 0.5;
        for (int i = 0; i < 2; i++) {
            world.addParticle(ParticleTypes.NOTE,
                    x + (random.nextDouble() - 0.5) * 0.6,
                    y,
                    z + (random.nextDouble() - 0.5) * 0.6,
                    random.nextDouble(), 0.0, 0.0);
        }
    }

    // ------------------------------------------------------------------ 扫描
    private static void scan(ClientLevel world, BlockPos center) {
        int radius = 64;
        int chunkRadius = (radius >> 4) + 1;
        int centerChunkX = center.getX() >> 4;
        int centerChunkZ = center.getZ() >> 4;
        int radiusSq = radius * radius;

        List<BlockPos> found = new ArrayList<>();
        for (int chunkX = centerChunkX - chunkRadius; chunkX <= centerChunkX + chunkRadius; chunkX++) {
            for (int chunkZ = centerChunkZ - chunkRadius; chunkZ <= centerChunkZ + chunkRadius; chunkZ++) {
                if (!world.hasChunk(chunkX, chunkZ)) {
                    continue;
                }
                LevelChunk chunk = world.getChunk(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (blockEntity instanceof SpeakerBlockEntity speaker) {
                        addSpeaker(world, center, radiusSq, speaker.getBlockPos().immutable(), found);
                    }
                }
            }
        }
        found.sort((a, b) -> Double.compare(a.distSqr(center), b.distSqr(center)));
        speakers = found;
    }

    private static void addSpeaker(ClientLevel world, BlockPos center, int radiusSq, BlockPos pos, List<BlockPos> out) {
        if (pos.distSqr(center) > radiusSq || out.contains(pos)
                || !(world.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker)
                || !speaker.isSpeakerEnabled()) {
            return;
        }
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof SpeakerBlock)) {
            return;
        }
        if (!speaker.isReceiveMode() && !state.getValue(SpeakerBlock.PLAYING)) {
            return;
        }
        double range = Math.max(8, Math.min(48, speaker.getAudibleRange()));
        if (pos.distSqr(center) <= range * range) {
            out.add(pos);
        }
    }

    private static boolean isPlaying(ClientLevel world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.getBlock() instanceof SpeakerBlock && state.getValue(SpeakerBlock.PLAYING);
    }

    /**
     * 按需向服务端索取音频。
     *
     * <p>老实现收到文件后就把标记删掉，于是同一首歌每次重播都会再下一整遍——
     * 实测 3 轮播放里 67% 的流量是这么白扔的。现在标记只表示「在传输中」，
     * 本地已有文件就直接不发请求。
     */
    public static void requestAudio(Track track) {
        if (!track.isFile()) {
            return;
        }
        String sha1 = track.sha1();
        if (AudioSources.hasLocal(sha1)) {
            return;
        }
        if (!REQUESTED.add(sha1)) {
            return;
        }
        if (Explainstone.network().canSendToServer(SpeakerPayloads.RequestAudio.ID)) {
            // 断点续传：把已经收到的分片数带上，重连后不必从头再来
            int fromChunk = SpeakerAudioCache.receivedChunks(sha1);
            Explainstone.network().sendToServer(new SpeakerPayloads.RequestAudio(sha1, fromChunk));
        }
    }

    public static void cancelAudio(Track track) {
        if (track == null || !track.isFile()) {
            return;
        }
        REQUESTED.remove(track.sha1());
        if (Explainstone.network().canSendToServer(SpeakerPayloads.CancelAudio.ID)) {
            Explainstone.network().sendToServer(new SpeakerPayloads.CancelAudio(track.sha1()));
        }
    }

    public static float[] progress(BlockPos pos) {
        Active active = ACTIVE.get(pos);
        return active == null ? null : active.sound.progress();
    }

    private static double broadcastElapsed(BroadcastInfo info) {
        return info.elapsedSeconds() + Math.max(0L, clock - info.receivedClock()) / 20.0;
    }

    public static float[] broadcastProgress(int channel) {
        BroadcastInfo info = BROADCASTS.get(channel);
        if (info == null || info.tracks().isEmpty()) {
            return null;
        }
        int index = Math.max(0, Math.min(info.tracks().size() - 1, info.index()));
        int duration = AudioSources.durationSeconds(info.tracks().get(index));
        if (duration <= 0) {
            return null;
        }
        double elapsed = broadcastElapsed(info);
        return new float[]{(float) (elapsed % duration), (float) duration};
    }

    public static void onBroadcast(SpeakerPayloads.Broadcast payload) {
        if (!payload.active()) {
            BROADCASTS.remove(payload.channel());
            LOGGER.info("broadcast ch={} stopped", payload.channel());
            return;
        }
        // 曲目表只在变化时才下发，空串表示「沿用你手上那份」
        List<Track> tracks;
        if (payload.tracks().isEmpty()) {
            BroadcastInfo previous = BROADCASTS.get(payload.channel());
            tracks = previous == null ? List.of() : previous.tracks();
        } else {
            List<Track> parsed = new ArrayList<>();
            for (String part : payload.tracks().split("\u0002")) {
                int sep = part.indexOf('\u0001');
                if (sep > 0) {
                    parsed.add(new Track(part.substring(0, sep), part.substring(sep + 1)));
                }
            }
            tracks = List.copyOf(parsed);
        }
        BROADCASTS.put(payload.channel(),
                new BroadcastInfo(PlayMode.byOrdinal(payload.mode()), payload.index(), tracks,
                        payload.session(), payload.elapsedSeconds(), clock));
        LOGGER.info("broadcast ch={} mode={} index={} tracks={}",
                payload.channel(), payload.mode(), payload.index(), tracks.size());
    }

    public static void onAudioReceived(String sha1) {
        REQUESTED.remove(sha1);
        for (java.util.function.Consumer<String> listener : AUDIO_LISTENERS) {
            listener.accept(sha1);
        }
        Iterator<Map.Entry<BlockPos, Active>> iterator = ACTIVE.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<BlockPos, Active> entry = iterator.next();
            if (entry.getValue().track.isFile() && entry.getValue().track.sha1().equals(sha1)
                    && !entry.getValue().sound.isStarted()) {
                entry.getValue().sound.stop();
                Minecraft.getInstance().getSoundManager().stop(entry.getValue().sound);
                iterator.remove();
            }
        }
    }

    /** 导入完成（服务端确认收到或本来就有），提示玩家并让界面刷新曲目表。 */
    public static void onImportDone(String sha1, String label) {
        REQUESTED.remove(sha1);
        SpeakerAudioCache.notifyImportOk(label);
    }

    /** 随机模式：确定性选曲，保证多端听到同一首喵 */
    private static int shufflePick(BlockPos pos, int size, int current) {
        if (size <= 1) {
            return 0;
        }
        long seed = pos.asLong() * 0x9E3779B97F4A7C15L + current * 0xBF58476D1CE4E5B9L;
        int candidate = (int) Math.floorMod(seed >>> 33, size - 1);
        return candidate >= current ? candidate + 1 : candidate;
    }
}
