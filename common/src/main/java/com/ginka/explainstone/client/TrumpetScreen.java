/*
 * explainstone —— 讲解石 / 颂美铃 / 广播发信器 / 特朗谱
 *
 * 作者 / Author : GINKA_3L96WW1
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0.
 */
package com.ginka.explainstone.client;

import com.ginka.explainstone.Explainstone;
import com.ginka.explainstone.client.audio.AudioFilePicker;
import com.ginka.explainstone.client.audio.TrumpetAudio;
import com.ginka.explainstone.client.widget.IntSlider;
import com.ginka.explainstone.speaker.PlayMode;
import com.ginka.explainstone.speaker.SpeakerPayloads;
import com.ginka.explainstone.speaker.Track;
import com.ginka.explainstone.trumpet.TrumpetItem;
import com.ginka.explainstone.trumpet.TrumpetPayloads;
import com.ginka.explainstone.trumpet.TrumpetState;
import com.ginka.explainstone.trumpet.TrumpetStates;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** 特朗谱界面（1.20.1 版）。状态存在物品 NBT 上，用背包槽位定位。 */
public class TrumpetScreen extends Screen {
    private static final int PANEL_W = 300;
    private static final int ROW_H = 12;
    private static final int BTN_H = 18;

    private final int slot;
    private int left;
    private int top;
    private int listTop;
    private int listRows = 5;
    private int scroll;
    private Button modeButton;
    private Button enableButton;

    public TrumpetScreen(int slot) {
        super(Component.translatable("screen.explainstone.title.trumpet"));
        this.slot = slot;
    }

    private TrumpetState state() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return TrumpetState.EMPTY;
        }
        ItemStack stack = client.player.getInventory().getItem(this.slot);
        if (!(stack.getItem() instanceof TrumpetItem)) {
            return TrumpetState.EMPTY;
        }
        return TrumpetStates.get(stack);
    }

    private void send(int action, int value) {
        Explainstone.network().sendToServer(new TrumpetPayloads.Action(this.slot, action, value));
        this.refresh();
    }

    @Override
    protected void init() {
        this.left = (this.width - PANEL_W) / 2;
        int height = 230;
        this.top = Math.max(6, (this.height - height) / 2);
        int half = (PANEL_W - 8) / 2;
        int y = this.top + 22;

        this.addRenderableWidget(Button.builder(Component.translatable("screen.explainstone.button.play"),
                        b -> this.send(SpeakerPayloads.ACTION_PLAY, 0))
                .bounds(this.left, y, half, BTN_H).build());
        this.addRenderableWidget(Button.builder(Component.translatable("screen.explainstone.button.stop"),
                        b -> this.send(SpeakerPayloads.ACTION_STOP, 0))
                .bounds(this.left + half + 8, y, half, BTN_H).build());
        y += BTN_H + 4;

        this.listTop = y;
        this.listRows = Math.max(3, (this.top + height - 110 - this.listTop) / ROW_H);
        y = this.listTop + this.listRows * ROW_H + 4;

        this.modeButton = this.addRenderableWidget(Button.builder(Component.empty(),
                        b -> this.send(SpeakerPayloads.ACTION_CYCLE_MODE, 0))
                .bounds(this.left, y, half, BTN_H).build());
        this.enableButton = this.addRenderableWidget(Button.builder(Component.empty(),
                        b -> this.send(SpeakerPayloads.ACTION_TOGGLE_ENABLED, 0))
                .bounds(this.left + half + 8, y, half, BTN_H).build());
        y += BTN_H + 4;

        this.addRenderableWidget(Button.builder(Component.literal("-"),
                        b -> this.send(SpeakerPayloads.ACTION_SET_CHANNEL, Math.floorMod(this.state().channel() - 1, 1000)))
                .bounds(this.left + half + 8, y, 20, BTN_H).build());
        this.addRenderableWidget(Button.builder(Component.literal("+"),
                        b -> this.send(SpeakerPayloads.ACTION_SET_CHANNEL, Math.floorMod(this.state().channel() + 1, 1000)))
                .bounds(this.left + PANEL_W - 20, y, 20, BTN_H).build());
        y += BTN_H + 4;

        TrumpetState state = this.state();
        this.addRenderableWidget(new IntSlider(this.left, y, PANEL_W, BTN_H,
                Component.translatable("screen.explainstone.slider.volume").getString(), 0, 100, state.volume(),
                v -> this.send(SpeakerPayloads.ACTION_SET_VOLUME, v)));
        y += BTN_H + 2;
        this.addRenderableWidget(new IntSlider(this.left, y, PANEL_W, BTN_H,
                Component.translatable("screen.explainstone.slider.distance").getString(), 8, 48, state.audibleRange(),
                v -> this.send(SpeakerPayloads.ACTION_SET_AUDIBLE_RANGE, v)));
        y += BTN_H + 4;

        this.addRenderableWidget(Button.builder(Component.translatable("screen.explainstone.button.import"),
                        b -> this.pickFile()).bounds(this.left, y, half, BTN_H).build());
        this.addRenderableWidget(Button.builder(Component.translatable("screen.explainstone.button.remove"), b -> {
            TrumpetState current = this.state();
            if (!current.tracks().isEmpty()) {
                this.send(SpeakerPayloads.ACTION_REMOVE_TRACK, current.selected());
            }
        }).bounds(this.left + half + 8, y, half, BTN_H).build());

        this.refresh();
    }

    private void pickFile() {
        Minecraft client = Minecraft.getInstance();
        Path inbox = client.gameDirectory.toPath().resolve("config").resolve("explainstone").resolve("inbox");
        try {
            Files.createDirectories(inbox);
        } catch (Exception ignored) {
        }
        Thread thread = new Thread(() -> {
            String chosen = AudioFilePicker.pick(inbox, Component.translatable(
                    "screen.explainstone.button.import").getString());
            client.execute(() -> {
                if (chosen != null) {
                    TrumpetAudio.importFile(client, this.slot, Path.of(chosen));
                }
            });
        }, "explainstone-trumpet-import");
        thread.setDaemon(true);
        thread.start();
    }

    private void refresh() {
        TrumpetState state = this.state();
        if (this.modeButton != null) {
            this.modeButton.setMessage(Component.translatable("screen.explainstone.mode.label",
                    Component.translatable(switch (state.mode()) {
                        case REPEAT_ONE -> "screen.explainstone.mode.repeat_one";
                        case SHUFFLE -> "screen.explainstone.mode.shuffle";
                        default -> "screen.explainstone.mode.sequence";
                    })));
        }
        if (this.enableButton != null) {
            this.enableButton.setMessage(state.speakerEnabled()
                    ? Component.translatable("screen.explainstone.enable.on")
                    : Component.translatable("screen.explainstone.enable.off"));
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        TrumpetState state = this.state();
        graphics.fill(this.left - 8, this.top - 8, this.left + PANEL_W + 8, this.top + 230, 0x90000000);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, this.top - 2, 0xFFFFFF);

        List<Track> tracks = state.tracks();
        if (tracks.isEmpty()) {
            graphics.drawString(this.font, Component.translatable("screen.explainstone.list.empty"),
                    this.left + 4, this.listTop + 2, 0xA0A0A0, false);
        }
        for (int i = 0; i < Math.min(this.listRows, Math.max(0, tracks.size() - this.scroll)); i++) {
            int index = this.scroll + i;
            boolean selected = index == state.selected();
            graphics.drawString(this.font, (selected ? "▶ " : "   ") + tracks.get(index).label(),
                    this.left + 4, this.listTop + 2 + i * ROW_H, selected ? 0x9BE8C8 : 0xFFFFFF, false);
        }
        graphics.drawCenteredString(this.font, Component.literal("350." + String.format("%03d", state.channel())),
                this.left + 227, this.listTop + this.listRows * ROW_H - 10, 0xFFFFFF);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        TrumpetState state = this.state();
        if (mouseY >= this.listTop && mouseY < this.listTop + this.listRows * ROW_H
                && mouseX >= this.left && mouseX <= this.left + PANEL_W) {
            int index = this.scroll + (int) ((mouseY - this.listTop) / ROW_H);
            if (index >= 0 && index < state.tracks().size()) {
                Explainstone.network().sendToServer(new TrumpetPayloads.Play(this.slot, index));
                this.refresh();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int max = Math.max(0, this.state().tracks().size() - this.listRows);
        this.scroll = Math.max(0, Math.min(max, this.scroll + (delta < 0 ? 1 : -1)));
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        this.refresh();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
