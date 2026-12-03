/*
 * explainstone —— 讲解石 / 颂美铃 / 广播发信器 / 特朗谱
 *
 * 作者 / Author : GINKA_3L96WW1
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0.
 */
package com.ginka.explainstone.trumpet;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * 特朗谱状态在物品上的存放位置。
 *
 * <p>1.20.1 没有物品组件，所以直接写进物品 NBT；对外仍然提供 get/set，
 * 调用方（{@link TrumpetStates}）不需要知道底层是组件还是 NBT。
 */
public final class TrumpetComponents {
    /** 1.20.1 的 NBT 键名。 */
    public static final String KEY = "explainstone:trumpet";

    private TrumpetComponents() {
    }

    /** 兼容旧调用点：1.20.1 不需要注册任何东西。 */
    public static void register() {
    }

    public static TrumpetState get(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return TrumpetState.EMPTY;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(KEY, 10)) {
            return TrumpetState.EMPTY;
        }
        return TrumpetState.fromNbt(tag.getCompound(KEY));
    }

    public static void set(ItemStack stack, TrumpetState state) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        stack.getOrCreateTag().put(KEY, state.toNbt());
    }
}
