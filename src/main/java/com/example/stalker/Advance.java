package com.example.stalker;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Advancements have no vanilla trigger; the mod awards them itself. */
class Advance {
    /** Awards just this one, without the "you saw it" root. */
    static void only(ServerPlayer p, String id) {
        var one = p.server.getAdvancements().getAdvancement(new ResourceLocation(StalkerMod.ID, id));
        if (one != null) p.getAdvancements().award(one, "done");
    }

    static void take(ServerPlayer p, String id) {
        var one = p.server.getAdvancements().getAdvancement(new ResourceLocation(StalkerMod.ID, id));
        if (one != null) p.getAdvancements().revoke(one, "done");
    }

    static void give(ServerPlayer p, String id) {
        var all = p.server.getAdvancements();
        var root = all.getAdvancement(new ResourceLocation(StalkerMod.ID, "seen"));
        if (root != null) p.getAdvancements().award(root, "done");
        var one = all.getAdvancement(new ResourceLocation(StalkerMod.ID, id));
        if (one != null) p.getAdvancements().award(one, "done");
    }
}
