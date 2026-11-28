package io.pproton.pvphelper;

import arc.*;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.mod.*;

/**
 * PvP Helper — a client-side training aid for Mindustry PvP.
 *
 * The mod is marked {@code hidden} in mod.hjson, so it never affects multiplayer
 * compatibility and works on vanilla servers. Because of that it must never
 * register content (blocks, units, items...): everything it does is UI, overlays
 * and analysis on the local client.
 */
public class PvPHelper extends Mod{

    public PvPHelper(){
        Log.info("[PvP Helper] Loaded.");

        Events.on(ClientLoadEvent.class, e -> {
            //client is fully loaded; UI, settings and overlays will be set up here
        });
    }
}
