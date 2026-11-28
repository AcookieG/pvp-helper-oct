package io.pproton.pvphelper.wheel;

import arc.*;
import arc.math.*;
import arc.struct.*;
import arc.util.*;
import arc.util.serialization.*;
import mindustry.game.*;

import static mindustry.Vars.*;

/**
 * Schematic wheel presets: what each of the wheel's 6 bundles holds.
 *
 * Saved as UTF-8 JSON bytes in the setting {@link #setting} (bytes, because string settings are capped at 64 KB). A schematic is referenced by its
 * {@link #key(Schematic) key} (its file name), so renaming it in-game keeps it in its bundles.
 * Keys whose schematic no longer exists are skipped when resolving, but kept in the data, so a
 * schematic that is only missing for a while (e.g. a Workshop one still loading) comes back.
 *
 * Always edit through the methods here and call {@link #save()} after a change.
 */
public class WheelData{
    public static final String setting = "pvphelper-wheel-presets";
    public static final int bundleCount = 6;

    public static class Bundle{
        /** Icon id, see {@link WheelIcons}. Empty = no icon. */
        public String icon = "";
        /** Schematic keys in display order. */
        public Seq<String> schematics = new Seq<>();

        public Bundle copy(){
            Bundle out = new Bundle();
            out.icon = icon;
            out.schematics.addAll(schematics);
            return out;
        }
    }

    public static class Preset{
        public String name;
        public Bundle[] bundles = new Bundle[bundleCount];

        public Preset(String name){
            this.name = name;
            for(int i = 0; i < bundleCount; i++) bundles[i] = new Bundle();
        }

        public Preset copy(String name){
            Preset out = new Preset(name);
            for(int i = 0; i < bundleCount; i++) out.bundles[i] = bundles[i].copy();
            return out;
        }
    }

    private static final Seq<Preset> presets = new Seq<>();
    private static int active;
    private static boolean loaded;

    /** All presets, in list order. Never empty. Don't add or remove directly; use the methods below. */
    public static Seq<Preset> presets(){
        load();
        return presets;
    }

    public static Preset active(){
        load();
        return presets.get(active);
    }

    public static int activeIndex(){
        load();
        return active;
    }

    public static void setActive(int index){
        load();
        active = Mathf.clamp(index, 0, presets.size - 1);
        save();
    }

    /** Makes the next preset active (wrapping around) and returns it. */
    public static Preset cycle(){
        load();
        setActive((active + 1) % presets.size);
        return active();
    }

    /** Adds a new empty preset at the end and returns it. Does not change the active preset. */
    public static Preset add(String name){
        load();
        Preset preset = new Preset(name);
        presets.add(preset);
        save();
        return preset;
    }

    /** Adds a copy of {@code source} right after it and returns the copy. */
    public static Preset duplicate(Preset source, String name){
        load();
        Preset copy = source.copy(name);
        int index = presets.indexOf(source, true);
        presets.insert(index < 0 ? presets.size : index + 1, copy);
        if(index >= 0 && active > index) active++;
        save();
        return copy;
    }

    /** Removes a preset. The last remaining preset can't be removed; returns false then. */
    public static boolean remove(Preset preset){
        load();
        if(presets.size <= 1) return false;
        int index = presets.indexOf(preset, true);
        if(index < 0) return false;
        presets.remove(index);
        if(active > index || active >= presets.size) active = Math.max(active - 1, 0);
        save();
        return true;
    }

    /** A name like "Preset 3" that no preset uses yet. */
    public static String freeName(){
        load();
        String base = Core.bundle.get("pvphelper.wheel.preset-default", "Preset");
        for(int i = presets.size + 1; ; i++){
            String name = base + " " + i;
            if(!presets.contains(p -> p.name.equals(name))) return name;
        }
    }

    /** The key a schematic is saved under. */
    public static String key(Schematic schematic){
        return schematic.file != null ? schematic.file.name() : "name:" + schematic.name();
    }

    /** The schematic with this key, or null if it doesn't exist (any more). */
    public static @Nullable Schematic find(String key){
        for(Schematic schematic : schematics.all()){
            if(key(schematic).equals(key)) return schematic;
        }
        return null;
    }

    /** The bundle's schematics that exist, in order. */
    public static Seq<Schematic> resolve(Bundle bundle){
        return resolve(bundle.schematics);
    }

    /** The existing schematics for these keys, in order. */
    public static Seq<Schematic> resolve(Seq<String> keys){
        ObjectMap<String, Schematic> byKey = new ObjectMap<>();
        for(Schematic schematic : schematics.all()) byKey.put(key(schematic), schematic);

        Seq<Schematic> out = new Seq<>();
        for(String key : keys){
            Schematic schematic = byKey.get(key);
            if(schematic != null) out.add(schematic);
        }
        return out;
    }

    private static void load(){
        if(loaded) return;
        loaded = true;
        presets.clear();
        active = 0;

        byte[] bytes = Core.settings.getBytes(setting);
        String json = bytes == null ? "" : new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        if(!json.isEmpty()){
            try{
                Jval root = Jval.read(json);
                for(Jval p : root.get("presets").asArray()){
                    Preset preset = new Preset(p.getString("name", "?"));
                    Jval bundles = p.get("bundles");
                    for(int i = 0; i < bundleCount && bundles != null && i < bundles.asArray().size; i++){
                        Jval b = bundles.asArray().get(i);
                        preset.bundles[i].icon = b.getString("icon", "");
                        Jval list = b.get("schematics");
                        if(list != null) for(Jval s : list.asArray()) preset.bundles[i].schematics.add(s.asString());
                    }
                    presets.add(preset);
                }
                active = root.getInt("active", 0);
            }catch(Throwable t){
                Log.err("[PvP Helper] Couldn't read the schematic wheel presets; starting fresh.", t);
                presets.clear();
            }
        }

        if(presets.isEmpty()) presets.add(new Preset(Core.bundle.get("pvphelper.wheel.preset-first", "Default")));
        active = Mathf.clamp(active, 0, presets.size - 1);
    }

    public static void save(){
        load();
        Jval root = Jval.newObject();
        Jval list = Jval.newArray();
        for(Preset preset : presets){
            Jval p = Jval.newObject();
            p.put("name", preset.name);
            Jval bundles = Jval.newArray();
            for(Bundle bundle : preset.bundles){
                Jval b = Jval.newObject();
                b.put("icon", bundle.icon);
                Jval keys = Jval.newArray();
                for(String key : bundle.schematics) keys.add(key);
                b.put("schematics", keys);
                bundles.add(b);
            }
            p.put("bundles", bundles);
            list.add(p);
        }
        root.put("presets", list);
        root.put("active", active);
        Core.settings.put(setting, root.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
