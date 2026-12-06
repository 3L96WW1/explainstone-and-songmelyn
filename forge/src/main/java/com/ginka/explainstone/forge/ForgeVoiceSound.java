/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0.
 */
package com.ginka.explainstone.forge;

import com.ginka.explainstone.voice.VoiceSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Forge 1.20.1 的实时语音声源。 */
public final class ForgeVoiceSound extends VoiceSoundInstance {
    public ForgeVoiceSound(UUID sender, Player player) {
        super(sender, player);
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary soundBuffers, Sound sound, boolean looping) {
        return openStreamFor(sound);
    }
}
