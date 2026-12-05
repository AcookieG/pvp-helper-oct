package io.pproton.pvphelper.wheel;

import arc.*;

/**
 * Look of the schematic wheel: its size, the size of its schematic tiles and when tiles show names.
 *
 * Both sizes are percentages on the same scale as the game's own "UI scale" setting, but separate from it:
 * on first run they are set to the current UI scale (so the wheel looks the same as before), and from then on
 * the player can make the wheel bigger or smaller without touching the rest of the UI.
 */
public class WheelSettings{
    public static final String wheelScaleSetting = "pvphelper-wheel-scale";
    public static final String tileScaleSetting = "pvphelper-wheel-tile-scale";
    public static final int scaleMin = 25, scaleMax = 400, scaleStep = 5;

    public static final String wheelSidesSetting = "pvphelper-wheel-sides";

    /** Size of a bundle's schematic grid: columns, and rows shown before it scrolls. */
    public static final String columnsSetting = "pvphelper-wheel-columns", rowsSetting = "pvphelper-wheel-rows";
    public static final int gridDef = 4, gridMin = 2, gridMax = 5;

    /** Whether a bundle panel that scrolls shows its (thin) scroll bar. */
    public static final String scrollbarSetting = "pvphelper-wheel-scrollbar";
    public static final boolean scrollbarDef = true;

    /** When schematic tiles show their name: {@code "hover"} or {@code "always"}. */
    public static final String namesSetting = "pvphelper-wheel-names";
    public static final String namesDef = "hover";
    public static final String[] nameModes = {"hover", "always"};

    /**
     * How a schematic is picked from the wheel: {@code "click"} = hover it and left-click;
     * {@code "release"} = hover it and let go of the wheel key.
     */
    public static final String selectSetting = "pvphelper-wheel-select";
    public static final String selectDef = "click";
    public static final String[] selectModes = {"click", "release"};

    /** The game's UI scale in percent. */
    public static int uiScale(){
        return Math.max(Core.settings.getInt("uiscale", 100), 1);
    }

    /** Copies the game's UI scale into the wheel sizes the first time the mod runs. */
    public static void init(){
        if(!Core.settings.has(wheelScaleSetting)) Core.settings.put(wheelScaleSetting, uiScale());
        if(!Core.settings.has(tileScaleSetting)) Core.settings.put(tileScaleSetting, uiScale());
    }

    /** Wheel size relative to the rest of the UI: multiply already-scaled sizes by this. */
    public static float wheelFactor(){
        return Core.settings.getInt(wheelScaleSetting, uiScale()) / (float)uiScale();
    }

    /** Tile size relative to the rest of the UI: multiply already-scaled sizes by this. */
    public static float tileFactor(){
        return Core.settings.getInt(tileScaleSetting, uiScale()) / (float)uiScale();
    }

    public static boolean namesAlways(){
        return "always".equals(Core.settings.getString(namesSetting, namesDef));
    }

    public static boolean selectOnRelease(){
        return "release".equals(Core.settings.getString(selectSetting, selectDef));
    }

    public static int columns(){
        return arc.math.Mathf.clamp(Core.settings.getInt(columnsSetting, gridDef), gridMin, gridMax);
    }

    public static int rows(){
        return arc.math.Mathf.clamp(Core.settings.getInt(rowsSetting, gridDef), gridMin, gridMax);
    }

    public static boolean scrollbar(){
        return Core.settings.getBool(scrollbarSetting, scrollbarDef);
    }
}
