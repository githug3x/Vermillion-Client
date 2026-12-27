package dev.speedom.vermillion.api.events.impl;

import dev.speedom.vermillion.api.events.Event;
import dev.speedom.vermillion.mod.modules.Module;

public class ModuleToggleEvent extends Event {
    private final Module module;
    private final boolean state;

    public ModuleToggleEvent(Module module, boolean state) {
        this.module = module;
        this.state = state;
    }

    public Module getModule() {
        return this.module;
    }

    public boolean getState() {
        return this.state;
    }

    public boolean isEnabled() {
        return this.state;
    }
}
