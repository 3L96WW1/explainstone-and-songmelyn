/*
 * explainstone —— 讲解石 / 颂美铃 / 广播发信器
 *
 * 作者 / Author : GINKA_3L96WW1
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0.
 */
package com.ginka.explainstone;

import net.minecraft.world.level.block.state.BlockBehaviour;

/** 高级广播发信器：白色外壳，信号范围 1024 格。 */
public class AdvancedBroadcastTransmitterBlock extends BroadcastTransmitterBlock {
    /** 最大信号范围（格）。 */
    public static final int MAX_RANGE = 1024;
    /** 默认信号范围（格）。 */
    public static final int DEFAULT_RANGE = 1024;

    public AdvancedBroadcastTransmitterBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }
}
