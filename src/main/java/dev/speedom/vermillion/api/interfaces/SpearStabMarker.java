package dev.speedom.vermillion.api.interfaces;

/**
 * 标记一个 PlayerActionC2SPacket 为长矛攻击。
 * 序列化时 action id 会被写成 7（新版服务端的长矛攻击动作）。
 */
public interface SpearStabMarker {
    void inx$markAsStab();

    boolean inx$isStab();
}
