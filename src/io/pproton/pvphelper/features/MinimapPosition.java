package io.pproton.pvphelper.features;

import arc.*;
import io.pproton.pvphelper.ui.*;
import mindustry.game.EventType.*;

/**
 * Places the HUD minimap block (the minimap, the position label under it, and anything other
 * mods attach there) anywhere on screen. The default (1, 1) is the vanilla top-right corner.
 */
public class MinimapPosition{
    /** Settings keys: {@code pvphelper-minimap-x} / {@code pvphelper-minimap-y}. */
    public static final BlockPosition position = new BlockPosition("pvphelper-minimap", 1f, 1f);

    public static void init(){
        Events.run(Trigger.update, () -> {
            var block = HudElements.minimapBlock();
            if(block != null && HudElements.minimap() != null) position.apply(block);
        });
    }
}
