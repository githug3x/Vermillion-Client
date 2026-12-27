package dev.speedom.vermillion.api.events.impl;

import dev.speedom.vermillion.api.events.Event;

/**
 * 原版方块描边渲染事件：在 WorldRenderer#drawBlockOutline 头部触发，可取消以隐藏原版描边。
 */
public class BlockOutlineEvent extends Event {
    private static final BlockOutlineEvent INSTANCE = new BlockOutlineEvent();

    private BlockOutlineEvent() {
    }

    public static BlockOutlineEvent get() {
        INSTANCE.setCancelled(false);
        return INSTANCE;
    }
}
