package io.pproton.pvphelper.wheel;

import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.SchematicsDialog.*;

/**
 * Shared look of schematic tiles in a bundle panel (in-game wheel and editor).
 *
 * Sizes are unscaled UI units (Cell sizes scale them by the UI scale) and already include the wheel's own
 * tile scale from {@link WheelSettings}, so read them again whenever a panel is rebuilt.
 */
public class WheelTiles{
    /** Columns of the bundle grid. */
    public static int columns(){
        return WheelSettings.columns();
    }

    /** Rows shown before the grid scrolls. */
    public static int visibleRows(){
        return WheelSettings.rows();
    }
    /** Tile size and padding at 100% tile scale, unscaled. */
    public static final float baseSize = 64f, basePad = 2f;

    public static float size(){
        return baseSize * WheelSettings.tileFactor();
    }

    public static float pad(){
        return basePad * WheelSettings.tileFactor();
    }

    /** Width/height of the scroll area that shows {@link #columns()} x {@link #visibleRows()} tiles, unscaled. */
    public static float paneWidth(){
        return columns() * (size() + pad() * 2f) + 12f;
    }

    public static float paneHeight(){
        return visibleRows() * (size() + pad() * 2f) + 4f;
    }

    /** Width of the wheel panel's scroll bar, unscaled. */
    public static final float scrollbarWidth = 3f;

    private static ScrollPane.ScrollPaneStyle thinPane, hiddenPane;

    /**
     * The wheel panel's scroll style: only a thin, faint knob instead of vanilla's wide bar. With the scroll bar
     * setting off, the knob is invisible and drawn over the tiles, so it takes no room (the wheel still scrolls).
     */
    public static ScrollPane.ScrollPaneStyle paneStyle(){
        if(thinPane == null){
            thinPane = new ScrollPane.ScrollPaneStyle();
            BaseDrawable knob = (BaseDrawable)((TextureRegionDrawable)Tex.whiteui).tint(1f, 1f, 1f, 0.3f);
            knob.setMinWidth(Scl.scl(scrollbarWidth));
            knob.setMinHeight(Scl.scl(12f));
            thinPane.vScrollKnob = knob;

            hiddenPane = new ScrollPane.ScrollPaneStyle();
            BaseDrawable none = (BaseDrawable)((TextureRegionDrawable)Tex.whiteui).tint(0f, 0f, 0f, 0f);
            none.setMinWidth(0f);
            none.setMinHeight(0f);
            hiddenPane.vScrollKnob = none;
        }
        return WheelSettings.scrollbar() ? thinPane : hiddenPane;
    }

    /** Room the scroll bar takes next to the tiles, unscaled. */
    public static float scrollbarRoom(){
        return WheelSettings.scrollbar() ? scrollbarWidth : 0f;
    }

    /** A schematic preview image. */
    public static SchematicImage preview(Schematic schematic){
        SchematicImage image = new SchematicImage(schematic);
        image.setScaling(Scaling.fit);
        return image;
    }

    /**
     * Fills a tile button: the preview, with the schematic's name on a dark strip along the top, shown
     * always or only while the tile is hovered (see {@link WheelSettings#namesAlways()}).
     */
    public static void fill(Button button, Schematic schematic){
        float size = size();
        boolean always = WheelSettings.namesAlways();

        Table strip = new Table();
        strip.top();
        strip.table(Styles.black3, title -> {
            Label label = new Label(schematic.name(), Styles.outlineLabel);
            label.setFontScale(0.55f * WheelSettings.tileFactor());
            label.setAlignment(Align.center);
            label.setEllipsis(true);
            //a fixed width: a label's minimum width is its whole text, which would stretch the tile past its cell
            title.add(label).width(size - 8f);
        }).width(size - 4f).pad(2f);
        if(!always) strip.visible(button::isOver);

        button.stack(preview(schematic), strip).grow();
    }
}
