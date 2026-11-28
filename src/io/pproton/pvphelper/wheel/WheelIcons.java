package io.pproton.pvphelper.wheel;

import arc.scene.style.*;
import arc.struct.*;
import arc.util.*;
import mindustry.ctype.*;
import mindustry.gen.*;

import static mindustry.Vars.*;

/**
 * Bundle icons. An icon id is one of:
 * <ul>
 *     <li>{@code ""}: no icon;</li>
 *     <li>{@code "icon:<name>"}: a vanilla UI icon, a key of {@link Icon#icons} (e.g. {@code "icon:defense"});</li>
 *     <li>{@code "<content type>:<name>"}: a content icon, e.g. {@code "block:duo"}, {@code "unit:dagger"},
 *     {@code "item:copper"}, {@code "liquid:water"} ({@link ContentType} name, then the content name);</li>
 *     <li>{@code "text:<label>"}: a text label.</li>
 * </ul>
 * Unknown ids (e.g. content from a mod that was removed) give {@code null}, drawn as no icon.
 * <p>
 * A bundle can also have a short text label instead: {@code "text:<label>"}, at most {@link #maxText} characters,
 * so a pasted essay can't cover the screen. {@link #get} gives null for those; use {@link #text}.
 */
public class WheelIcons{
    /** Content types offered as icons. */
    public static final ContentType[] contentTypes = {ContentType.block, ContentType.unit, ContentType.item, ContentType.liquid};

    private static final ObjectMap<String, Drawable> cache = new ObjectMap<>();

    public static final String textPrefix = "text:";
    public static final int maxText = 8;

    /** The id for a text label: one line, trimmed, cut to {@link #maxText} characters. Empty text gives "" (no icon). */
    public static String textId(String text){
        String clean = text.replace('\n', ' ').replace('\r', ' ').trim();
        if(clean.length() > maxText) clean = clean.substring(0, maxText).trim();
        return clean.isEmpty() ? "" : textPrefix + clean;
    }

    /** The label of a text id, or null if the id isn't one. */
    public static @Nullable String text(@Nullable String id){
        if(id == null || !id.startsWith(textPrefix)) return null;
        String text = id.substring(textPrefix.length());
        //also cut ids saved some other way (e.g. a hand-edited settings file)
        return text.length() > maxText ? text.substring(0, maxText) : text;
    }

    public static String uiId(String iconName){
        return "icon:" + iconName;
    }

    public static String contentId(UnlockableContent content){
        return content.getContentType().name() + ":" + content.name;
    }

    /** The drawable for an icon id, or null for none/unknown. */
    public static @Nullable Drawable get(@Nullable String id){
        if(id == null || id.isEmpty() || id.startsWith(textPrefix)) return null;
        if(cache.containsKey(id)) return cache.get(id);

        Drawable out = null;
        int split = id.indexOf(':');
        if(split > 0){
            String prefix = id.substring(0, split), name = id.substring(split + 1);
            if(prefix.equals("icon")){
                out = Icon.icons.get(name);
            }else{
                try{
                    ContentType type = ContentType.valueOf(prefix);
                    if(content.getByName(type, name) instanceof UnlockableContent c && c.uiIcon != null){
                        out = new TextureRegionDrawable(c.uiIcon);
                    }
                }catch(IllegalArgumentException ignored){
                }
            }
        }
        cache.put(id, out);
        return out;
    }
}
