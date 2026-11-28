package io.pproton.pvphelper.features;

import arc.*;
import arc.util.*;
import io.pproton.pvphelper.ui.*;
import mindustry.ui.*;

/**
 * Scales the native HUD minimap.
 *
 * The vanilla {@link Minimap} is a table holding a single map element in a cell of a fixed
 * 140x140 size. We resize that cell instead of applying a transform, so the map stays sharp
 * and clicks / right-click panning keep mapping to the right world position.
 */
public class MinimapScale{
    public static final String setting = "pvphelper-minimap-scale";
    public static final int def = 100, min = 100, max = 500, step = 10;

    /** Size of the map element in vanilla {@code Minimap}, in unscaled UI units. */
    private static final float vanillaSize = 140f;

    private static boolean warned;

    public static void apply(){
        apply(Core.settings.getInt(setting, def));
    }

    /** @param percent minimap size relative to vanilla, 100 = vanilla. */
    public static void apply(int percent){
        Minimap map = HudElements.minimap();
        if(map == null || map.getCells().isEmpty()){
            if(!warned){
                Log.warn("[PvP Helper] HUD minimap not found; minimap scaling is disabled.");
                warned = true;
            }
            return;
        }

        map.getCells().first().size(vanillaSize * percent / 100f);
        map.invalidateHierarchy();
    }
}
