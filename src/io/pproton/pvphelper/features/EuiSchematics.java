package io.pproton.pvphelper.features;

import arc.*;
import arc.scene.event.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import io.pproton.pvphelper.ui.*;
import mindustry.game.EventType.*;
import mindustry.mod.Mods.*;
import mindustry.ui.*;

import static mindustry.Vars.*;

/**
 * Compatibility with the Extended UI mod's schematics table, without touching its code.
 *
 * Extended UI adds that table as a new row of the vanilla minimap block, so it always hangs under
 * the minimap. When "pinned" (the default) we leave it there. When unpinned, we move the very same
 * table object into a full-screen table of our own, where it gets its own saved position. Extended
 * UI keeps its reference to the table and keeps rebuilding its contents; it never looks at the
 * table's parent again, so it doesn't notice. Pinning puts the table back into its original cell.
 */
public class EuiSchematics{
    public static final String pinSetting = "pvphelper-eui-schematics-pinned";
    public static final boolean pinDef = true;

    /** Settings keys: {@code pvphelper-eui-schematics-x} / {@code -y}. Used only while unpinned. */
    public static final BlockPosition position = new BlockPosition("pvphelper-eui-schematics", 1f, 1f);

    private static boolean present;
    private static @Nullable Table table, container;
    /** The table's original cell in the minimap block. Kept empty while unpinned, so pinning restores the exact layout. */
    private static @Nullable Cell<?> homeCell;
    /** False until the first frame the table is handled; before that, an unpinned table uses its saved position. */
    private static boolean started;

    /** Whether Extended UI is installed and enabled. */
    public static boolean present(){
        return present;
    }

    /** Extended UI's schematics table, once found. */
    public static @Nullable Table table(){
        return table;
    }

    /** Our full-screen table that holds the schematics table while it is unpinned. */
    public static @Nullable Table container(){
        return container;
    }

    /** Whether the table is currently unpinned and shown on its own. */
    public static boolean detached(){
        return table != null && container != null && table.parent == container;
    }

    public static boolean pinned(){
        return Core.settings.getBool(pinSetting, pinDef);
    }

    public static void setPinned(boolean pinned){
        Core.settings.put(pinSetting, pinned);
    }

    public static void init(){
        LoadedMod mod = mods.getMod("extended-ui");
        present = mod != null && mod.enabled();
        if(!present) return;

        container = new Table();
        container.name = "pvphelper/eui-schematics";
        container.setFillParent(true);
        container.touchable = Touchable.childrenOnly;
        container.visible(() -> ui.hudfrag.shown());
        //below the chat, like the rest of the HUD, so full-screen layers placed before the chat (Minimap Control) cover it
        if(ui.chatfrag.parent == ui.hudGroup){
            ui.hudGroup.addChildBefore(ui.chatfrag, container);
        }else{
            ui.hudGroup.addChild(container);
        }

        Events.run(Trigger.update, EuiSchematics::update);
    }

    private static void update(){
        Table block = HudElements.minimapBlock();
        if(block == null || container == null) return;

        //Extended UI creates its table on its own first update, so keep looking until it shows up
        if(table == null && !find(block)) return;

        boolean pin = pinned();
        if(pin && table.parent != block){
            homeCell.setElement(table);
            block.invalidateHierarchy();
            container.clearChildren();
        }else if(!pin && table.parent == block){
            //unpinned while playing: leave the table exactly where it is on screen
            float left = BlockPosition.stageX(table), top = BlockPosition.stageY(table) + table.getHeight();

            homeCell.clearElement();
            block.invalidateHierarchy();
            container.clearChildren();
            container.add(table);

            //outside a game the HUD isn't laid out, so those coordinates are meaningless; keep the saved position
            if(started && state.isGame()) position.setFromStage(container, left, top);
        }
        started = true;

        if(table.parent == container) position.apply(container);
    }

    /** Looks for Extended UI's table in the minimap block: a {@code Styles.black3} table that isn't vanilla. */
    private static boolean find(Table block){
        for(Cell<?> cell : block.getCells()){
            if(cell.get() instanceof Table candidate && !(candidate instanceof Minimap) && candidate.getBackground() == Styles.black3){
                table = candidate;
                homeCell = cell;
                Log.info("[PvP Helper] Found Extended UI's schematics table.");
                return true;
            }
        }
        return false;
    }
}
