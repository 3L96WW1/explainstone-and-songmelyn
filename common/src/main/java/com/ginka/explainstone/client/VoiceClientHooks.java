/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0.
 */
package com.ginka.explainstone.client;

import com.ginka.explainstone.trumpet.TrumpetItem;
import com.ginka.explainstone.voice.VoiceKeybinds;
import com.ginka.explainstone.voice.VoiceManager;
import net.minecraft.client.Minecraft;

/** 客户端语音接线：键位、HUD、开界面回调。加载器各自调用一次。 */
public final class VoiceClientHooks {
    private VoiceClientHooks() {
    }

    /** 键盘/HUD 之外的公共初始化（两加载器都调）。 */
    public static void init() {
        TrumpetItem.setOpenScreen(() -> {
            int slot = heldSlot();
            if (slot < 0) {
                return;
            }
            Minecraft.getInstance().setScreen(new com.ginka.explainstone.client.TrumpetScreen(slot));
        });
        VoiceKeybinds.register();
    }

    /** 手上拿的特朗谱在哪个槽位；没拿返回 -1。 */
    public static int heldSlot() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return -1;
        }
        var inventory = client.player.getInventory();
        if (inventory.getItem(inventory.selected).getItem() instanceof TrumpetItem) {
            return inventory.selected;
        }
        if (client.player.getOffhandItem().getItem() instanceof TrumpetItem) {
            return 40;   // 副手槽固定 40
        }
        return -1;
    }

    /** 每 tick 处理「按住说话」。 */
    public static void tick(Minecraft client) {
        VoiceKeybinds.tick(client);
    }
}
