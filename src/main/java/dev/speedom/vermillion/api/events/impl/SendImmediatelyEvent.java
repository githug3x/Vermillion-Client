package dev.speedom.vermillion.api.events.impl;

import dev.speedom.vermillion.api.events.Event;
import net.minecraft.network.packet.Packet;

/**
 * 在 ClientConnection.sendImmediately 真正发送数据包前触发，覆盖所有实际发出的客户端数据包。
 */
public class SendImmediatelyEvent extends PacketEvent {
    public SendImmediatelyEvent(Packet<?> packet) {
        super(packet, Event.Stage.Pre);
    }
}
