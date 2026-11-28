package io.pproton.pvphelper.ui;

import arc.scene.ui.layout.*;
import arc.util.*;
import mindustry.ui.*;

import static mindustry.Vars.*;

/** Lookups for vanilla HUD elements, by the names {@code HudFragment} gives them. */
public class HudElements{

    /** The minimap widget itself. */
    public static @Nullable Minimap minimap(){
        //search inside the minimap block only, so no other HUD element named "minimap" can match
        Table block = minimapBlock();
        return block != null && block.find("minimap") instanceof Minimap map ? map : null;
    }

    /** The full-screen table that holds the minimap and the position label below it. */
    public static @Nullable Table minimapBlock(){
        if(ui == null || ui.hudGroup == null) return null;
        return ui.hudGroup.find("minimap/position") instanceof Table table ? table : null;
    }
}
