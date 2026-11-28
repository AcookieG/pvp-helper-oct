package io.pproton.pvphelper.features;

import arc.*;
import arc.graphics.*;
import arc.math.*;
import arc.util.*;
import io.pproton.pvphelper.ui.*;
import mindustry.ui.*;

/**
 * How units look on the HUD minimap: size, colour brightness and saturation, and an outline.
 *
 * Drawing is done by {@link MinimapView}, which replaces the vanilla map element inside
 * {@link Minimap}. Units are drawn in world space, so their on-screen size follows the
 * minimap's size: the unit scale is relative to the vanilla 100% minimap, and scaling the
 * minimap scales the units with it without touching this setting.
 */
public class MinimapUnits{
    public static final String scaleSetting = "pvphelper-minimap-unit-scale";
    public static final int scaleDef = 200, scaleMin = 50, scaleMax = 700, scaleStep = 10;

    public static final String brightnessSetting = "pvphelper-minimap-unit-brightness";
    public static final String saturationSetting = "pvphelper-minimap-unit-saturation";
    public static final int colorDef = 100, colorMin = 0, colorMax = 200, colorStep = 5;

    public static final String outlineSetting = "pvphelper-minimap-unit-outline";
    public static final boolean outlineDef = false;

    /** Outline colour: {@code "black"} or {@code "white"}. */
    public static final String outlineColorSetting = "pvphelper-minimap-unit-outline-color";
    public static final String outlineColorDef = "black";
    public static final String[] outlineColors = {"black", "white"};

    /** When on, units keep the size they have at the default minimap zoom, however far it is zoomed. */
    public static final String fixedZoomSetting = "pvphelper-minimap-unit-fixed-zoom";
    public static final boolean fixedZoomDef = false;

    public static final String namesSetting = "pvphelper-minimap-player-names";
    public static final boolean namesDef = false;
    public static final String nameSizeSetting = "pvphelper-minimap-player-name-size";
    public static final int nameSizeDef = 100, nameSizeMin = 50, nameSizeMax = 300, nameSizeStep = 10;

    /** {@code MinimapRenderer}'s zoom after a map loads. */
    public static final float defaultZoom = 4f;

    private static final float[] hsv = new float[3];
    private static boolean warned;

    /** Unit size multiplier, 1 = vanilla. */
    public static float scale(){
        return Core.settings.getInt(scaleSetting, scaleDef) / 100f;
    }

    public static boolean outline(){
        return Core.settings.getBool(outlineSetting, outlineDef);
    }

    public static Color outlineColor(){
        return "white".equals(Core.settings.getString(outlineColorSetting, outlineColorDef)) ? Color.white : Color.black;
    }

    public static boolean names(){
        return Core.settings.getBool(namesSetting, namesDef);
    }

    /** Player name text size multiplier, 1 = the full-screen map's label size. */
    public static float nameScale(){
        return Core.settings.getInt(nameSizeSetting, nameSizeDef) / 100f;
    }

    public static boolean fixedZoom(){
        return Core.settings.getBool(fixedZoomSetting, fixedZoomDef);
    }

    /** Applies the brightness and saturation settings to a team colour. */
    public static Color adjust(Color team, Color out){
        float brightness = Core.settings.getInt(brightnessSetting, colorDef) / 100f;
        float saturation = Core.settings.getInt(saturationSetting, colorDef) / 100f;

        out.set(team);
        if(saturation != 1f){
            out.toHsv(hsv);
            hsv[1] = Mathf.clamp(hsv[1] * saturation);
            out.fromHsv(hsv);
        }
        //below 100% darkens; above 100% blends towards white, since bright team colours are already at full value
        if(brightness < 1f){
            out.mul(brightness, brightness, brightness, 1f);
        }else if(brightness > 1f){
            out.lerp(Color.white, Mathf.clamp(brightness - 1f));
        }
        out.a = 1f;
        return out;
    }

    /** Swaps the vanilla map element inside the HUD minimap for {@link MinimapView}. */
    public static void install(){
        Minimap map = HudElements.minimap();
        if(map == null || map.getCells().isEmpty()){
            if(!warned){
                Log.warn("[PvP Helper] HUD minimap not found; minimap unit settings are disabled.");
                warned = true;
            }
            return;
        }

        var cell = map.getCells().first();
        if(cell.get() instanceof MinimapView) return;
        cell.setElement(new MinimapView());
        map.invalidateHierarchy();
    }
}
