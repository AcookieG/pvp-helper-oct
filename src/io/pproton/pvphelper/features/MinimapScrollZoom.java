package io.pproton.pvphelper.features;

import arc.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.util.*;
import io.pproton.pvphelper.ui.*;
import mindustry.ui.*;

/**
 * Turns the minimap's scroll-wheel zoom on or off.
 *
 * Vanilla {@link Minimap} zooms through an anonymous {@link InputListener} that overrides
 * {@code scrolled}. We find that listener once and remove it or add it back. The minimap
 * still takes scroll focus while hovered, so with zoom off the wheel does nothing over it
 * (it doesn't zoom the camera either).
 */
public class MinimapScrollZoom{
    public static final String setting = "pvphelper-minimap-scroll-zoom";
    public static final boolean def = true;

    private static @Nullable EventListener vanillaListener;
    private static boolean warned;

    public static void apply(){
        apply(Core.settings.getBool(setting, def));
    }

    public static void apply(boolean enabled){
        Minimap map = HudElements.minimap();
        if(map == null) return;

        if(vanillaListener == null) vanillaListener = findScrollListener(map);
        if(vanillaListener == null){
            if(!warned){
                Log.warn("[PvP Helper] Minimap scroll listener not found; the scroll zoom toggle is disabled.");
                warned = true;
            }
            return;
        }

        boolean attached = map.getListeners().contains(vanillaListener, true);
        if(enabled && !attached){
            map.addListener(vanillaListener);
        }else if(!enabled && attached){
            map.removeListener(vanillaListener);
        }
    }

    private static @Nullable EventListener findScrollListener(Minimap map){
        for(EventListener listener : map.getListeners()){
            //ClickListener is also an InputListener, but it never handles scrolling
            if(listener instanceof InputListener && !(listener instanceof ClickListener) && overridesScrolled(listener.getClass())){
                return listener;
            }
        }
        return null;
    }

    private static boolean overridesScrolled(Class<?> type){
        try{
            type.getDeclaredMethod("scrolled", InputEvent.class, float.class, float.class, float.class, float.class);
            return true;
        }catch(NoSuchMethodException e){
            return false;
        }
    }
}
