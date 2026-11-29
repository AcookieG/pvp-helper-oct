package io.pproton.pvphelper.punish;

import arc.*;
import arc.files.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.util.*;
import mindustry.ui.*;

import static mindustry.Vars.*;

/**
 * Picture and sound files the player picks for Punishment Learning.
 *
 * A picked file is copied into the mod's data folder, so moving or deleting the original never breaks the
 * setting. The setting itself only holds the original file name, which the settings menu shows; the copy is
 * named after its slot ({@code <slot>.<ext>}).
 */
public class PunishMedia{
    public static final String[] imageExtensions = {"png", "jpg", "jpeg", "bmp"};
    public static final String[] soundExtensions = {"ogg", "mp3", "wav"};

    /** Bigger files are refused: they would take long to load and sit in memory for the whole session. */
    static final long maxBytes = 25L * 1024 * 1024;
    /** Images bigger than this on either side are scaled down, so no GPU refuses the texture. */
    static final int maxImageSize = 4096;
    /** Longest file name kept for display. */
    static final int maxNameLength = 48;

    public static Fi dir(){
        return Core.settings.getDataDirectory().child("pvphelper").child("punishment");
    }

    /** The stored copy for a slot whose setting holds {@code name}, or null when nothing is set. */
    public static @Nullable Fi file(String slot, String name){
        if(name == null || name.isEmpty()) return null;
        return dir().child(slot + "." + extension(name));
    }

    static String extension(String name){
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase();
    }

    /** A file name that is safe to show in a Label: shortened, with colour markup escaped. */
    public static String display(String name){
        if(name.length() > maxNameLength) name = name.substring(0, maxNameLength - 1) + "…";
        return name.replace("[", "[[");
    }

    /**
     * Lets the player pick a file for {@code setting}, copies it into {@link #dir()} and calls {@code loaded}
     * with the copy. When {@code loaded} returns false (the file could not be read), the copy and the setting
     * are removed again and an error is shown.
     */
    public static void choose(String setting, String slot, String[] extensions, arc.func.Boolf<Fi> loaded){
        new FileChooser.FileChooserParams()
            .open(true)
            .title(Core.bundle.get("pvphelper.punish.choose-title"))
            .extensions(extensions)
            .submit(picked -> Core.app.post(() -> store(setting, slot, extensions, picked, loaded)));
    }

    private static void store(String setting, String slot, String[] extensions, Fi picked, arc.func.Boolf<Fi> loaded){
        if(picked == null || !picked.exists() || picked.isDirectory()) return;

        String ext = picked.extension().toLowerCase();
        if(!Structs.contains(extensions, ext)){
            ui.showInfo(Core.bundle.format("pvphelper.punish.wrong-type", String.join(", ", extensions)));
            return;
        }
        if(picked.length() > maxBytes){
            ui.showInfo(Core.bundle.format("pvphelper.punish.too-big", maxBytes / 1024 / 1024));
            return;
        }

        try{
            deleteSlot(slot);
            Fi copy = dir().child(slot + "." + ext);
            picked.copyTo(copy);

            String name = picked.name();
            if(name.length() > 200) name = name.substring(0, 200 - ext.length() - 1) + "." + ext;
            Core.settings.put(setting, name);

            if(!loaded.get(copy)){
                deleteSlot(slot);
                Core.settings.put(setting, "");
                loaded.get(null);
                ui.showInfo(Core.bundle.get("pvphelper.punish.load-failed"));
            }
        }catch(Throwable t){
            Log.err("[PvP Helper] Could not store " + picked, t);
            ui.showInfo(Core.bundle.get("pvphelper.punish.load-failed"));
        }
    }

    /** Removes a slot's setting and its stored copy. */
    public static void clear(String setting, String slot){
        Core.settings.put(setting, "");
        deleteSlot(slot);
    }

    private static void deleteSlot(String slot){
        Fi dir = dir();
        if(!dir.exists()) return;
        for(Fi f : dir.list()){
            if(f.nameWithoutExtension().equals(slot)) f.delete();
        }
    }

    /** Loads an image as a texture, scaled down when it is huge. Throws when the file isn't a readable image. */
    public static TextureRegion loadImage(Fi file){
        Pixmap pix = new Pixmap(file);
        if(pix.width > maxImageSize || pix.height > maxImageSize){
            float s = Math.min(maxImageSize / (float)pix.width, maxImageSize / (float)pix.height);
            Pixmap scaled = new Pixmap(Math.max((int)(pix.width * s), 1), Math.max((int)(pix.height * s), 1));
            scaled.draw(pix, 0, 0, pix.width, pix.height, 0, 0, scaled.width, scaled.height, true);
            pix.dispose();
            pix = scaled;
        }
        Texture texture = new Texture(pix);
        texture.setFilter(Texture.TextureFilter.linear);
        pix.dispose();
        return new TextureRegion(texture);
    }
}
