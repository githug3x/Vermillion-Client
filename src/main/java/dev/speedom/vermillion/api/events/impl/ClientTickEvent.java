/*
 * Decompiled with CFR 0.152.
 */
package dev.speedom.vermillion.api.events.impl;

import dev.speedom.vermillion.api.events.Event;

public class ClientTickEvent
extends Event {
    private static final ClientTickEvent instance = new ClientTickEvent();

    private ClientTickEvent() {
    }

    public static ClientTickEvent get(Event.Stage stage) {
        ClientTickEvent.instance.stage = stage;
        return instance;
    }
}

