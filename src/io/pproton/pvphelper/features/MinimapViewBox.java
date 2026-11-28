package io.pproton.pvphelper.features;

import arc.*;

/**
 * Draws the camera's view as a box on the HUD minimap. While it is on, left-dragging on the
 * minimap moves the camera (grab the box, or click elsewhere to jump it there), and a left click
 * no longer opens the full-screen map. Drawing and input live in {@link MinimapView}.
 */
public class MinimapViewBox{
    public static final String setting = "pvphelper-minimap-viewbox";
    public static final boolean def = false;

    /** Live follow: the minimap keeps following the camera while the box is dragged, instead of holding still until release. */
    public static final String liveSetting = "pvphelper-minimap-viewbox-live";
    public static final boolean liveDef = true;

    public static boolean live(){
        return Core.settings.getBool(liveSetting, liveDef);
    }

    public static boolean enabled(){
        return Core.settings.getBool(setting, def);
    }
}
