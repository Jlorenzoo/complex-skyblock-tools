package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

record EventHudPreference(boolean enabled, EventTimers.Mode display, boolean icon) {
    static final EventHudPreference DEFAULT = new EventHudPreference(true, EventTimers.Mode.ALWAYS, true);

    EventHudPreference {
        if (display == null || display == EventTimers.Mode.HIDDEN) display = EventTimers.Mode.ALWAYS;
    }

    EventTimers.Mode visibleMode() { return enabled ? display : EventTimers.Mode.HIDDEN; }
    EventHudPreference enabled(boolean value) { return new EventHudPreference(value, display, icon); }
    EventHudPreference display(EventTimers.Mode mode) { return new EventHudPreference(enabled, mode, icon); }
    EventHudPreference icon(boolean value) { return new EventHudPreference(enabled, display, value); }

    static EventHudPreference read(JsonObject e) {
        var mode = e.get("mode") instanceof JsonPrimitive p && p.isString()
                ? EventTimers.Mode.read(p.getAsString()) : EventTimers.Mode.ALWAYS;
        // v2.0.279 modeled Off as a display mode. Keep that event off after migrating.
        boolean enabled = e.get("enabled") instanceof JsonPrimitive p && p.isBoolean()
                ? p.getAsBoolean() : mode != EventTimers.Mode.HIDDEN;
        boolean icon = !(e.get("icon") instanceof JsonPrimitive p) || !p.isBoolean() || p.getAsBoolean();
        var display = e.get("display") instanceof JsonPrimitive p && p.isString()
                ? EventTimers.Mode.read(p.getAsString()) : mode;
        return new EventHudPreference(enabled, display, icon);
    }

    void write(JsonObject target) {
        target.addProperty("enabled", enabled);
        target.addProperty("mode", visibleMode().name());
        target.addProperty("display", display.name());
        target.addProperty("icon", icon);
    }
}
