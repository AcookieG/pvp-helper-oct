package io.pproton.pvphelper.punish;

import arc.*;
import arc.audio.*;
import arc.files.*;
import arc.func.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.input.*;
import arc.math.*;
import arc.scene.event.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.input.*;
import mindustry.ui.*;

import static mindustry.Vars.*;

/**
 * Punishment Learning: Minimap Control. Trains the habit of checking the minimap every few seconds.
 *
 * A timer counts up while the player is playing; opening the full map (keybind or click) resets it. When it
 * runs out, the player is punished until they open the map:
 * <ul>
 *     <li><b>Screamer</b>: input freezes, and the player's picture (if any) covers the screen and their sound
 *     (if any) plays once.</li>
 *     <li><b>Dimming</b>: during the last seconds of the period the screen fades to black; once it is fully
 *     black, input freezes too.</li>
 * </ul>
 * It never opens the map for the player: they must press the key themselves.
 *
 * The freeze uses vanilla's own input lock (the one cutscenes use), so the minimap key, chat and the Esc menu
 * keep working. The overlay is a plain element in the HUD, never a dialog: a dialog would stop vanilla from
 * handling the minimap key. It sits just below the chat, so chat stays readable over the picture.
 */
public class MinimapControl{
    public static final String enabledSetting = "pvphelper-minimapctl-enabled";
    public static final boolean enabledDef = false;

    /** {@code "screamer"} or {@code "dimming"}. */
    public static final String modeSetting = "pvphelper-minimapctl-mode";
    public static final String modeDef = "screamer";
    public static final String[] modes = {"screamer", "dimming"};

    /** Seconds between required minimap checks. */
    public static final String intervalSetting = "pvphelper-minimapctl-interval";
    public static final int intervalDef = 10, intervalMin = 5, intervalMax = 120;

    /** Dimming: how many seconds at the end of the period the fade takes. Capped to the interval. */
    public static final String fadeSetting = "pvphelper-minimapctl-fade";
    public static final int fadeDef = 3, fadeMin = 1, fadeMax = 10;

    /** Screamer picture and sound; both hold the picked file's name, "" for none. See {@link PunishMedia}. */
    public static final String imageSetting = "pvphelper-minimapctl-image", soundSetting = "pvphelper-minimapctl-sound";
    static final String imageSlot = "minimap-image", soundSlot = "minimap-sound";

    public static final String volumeSetting = "pvphelper-minimapctl-volume";
    public static final int volumeDef = 100, volumeMin = 0, volumeMax = 100, volumeStep = 5;

    /** How dark the screen gets during a screamer without a picture, so the player sees something happened. */
    private static final float screamerDim = 0.45f;

    /** Seconds since the player last opened the map. */
    private static float timer;
    private static boolean frozen;
    /** Whether the screamer sound was started by a punishment (not the settings preview), so reset may stop it. */
    private static boolean screamed;
    /** Mode the current punishment started in; a mode change mid-punishment resets it. */
    private static String activeMode = "";
    /** Vanilla's "pause building" state from before the freeze, put back afterwards. */
    private static boolean savedBuilding, restoreBuilding;

    private static Overlay overlay;
    private static final Boolp lock = () -> frozen && state.isGame();

    private static @Nullable TextureRegion image;
    private static @Nullable Sound sound;
    /** Setting values the loaded image and sound belong to; compared each frame, so "Reset to Defaults" unloads them. */
    private static String imageName = "", soundName = "";
    /** Own audio bus, so the game's sound-effects volume doesn't also scale the screamer sound. */
    private static @Nullable AudioBus bus;

    /** Called once on ClientLoadEvent. */
    public static void init(){
        overlay = new Overlay();
        if(ui.chatfrag.parent == ui.hudGroup){
            ui.hudGroup.addChildBefore(ui.chatfrag, overlay);
        }else{
            ui.hudGroup.addChild(overlay);
        }

        try{
            bus = new AudioBus();
        }catch(Throwable t){
            Log.err("[PvP Helper] Could not make an audio bus; using the sound-effects bus.", t);
        }

        syncMedia();
        Events.run(Trigger.update, MinimapControl::update);
        Events.on(WorldLoadEvent.class, e -> reset());
        Events.on(ResetEvent.class, e -> reset());
    }

    public static boolean enabled(){
        return Core.settings.getBool(enabledSetting, enabledDef);
    }

    public static String mode(){
        return Core.settings.getString(modeSetting, modeDef);
    }

    public static boolean screamer(){
        return !"dimming".equals(mode());
    }

    static float interval(){
        return Mathf.clamp(Core.settings.getInt(intervalSetting, intervalDef), intervalMin, intervalMax);
    }

    static float fade(){
        return Math.min(Mathf.clamp(Core.settings.getInt(fadeSetting, fadeDef), fadeMin, fadeMax), interval());
    }

    static float volume(){
        return Mathf.clamp(Core.settings.getInt(volumeSetting, volumeDef), volumeMin, volumeMax) / 100f;
    }

    public static @Nullable TextureRegion image(){
        return image;
    }

    public static boolean hasSound(){
        return sound != null;
    }

    private static void update(){
        if(overlay == null) return;
        syncMedia();

        if(!state.isGame() || !enabled()){
            reset();
            return;
        }

        //control.input can be swapped (e.g. the mobile/desktop toggle); keep the lock on whichever is current
        if(!control.input.inputLocks.contains(lock, true)) control.input.addLock(lock);

        if(!activeMode.equals(mode())){
            reset();
            activeMode = mode();
        }

        if(ui.minimapfrag.shown()){
            reset();
            return;
        }

        if(frozen){
            //vanilla stops most input while locked, but held fire and queued build plans would carry on
            player.shooting = false;
            control.input.isBuilding = false;
            return;
        }

        if(state.isPaused() || Core.scene.hasDialog() || ui.chatfrag.shown() || player.dead()) return;

        timer += Math.min(Core.graphics.getDeltaTime(), 0.25f);
        float interval = interval();

        if(screamer()){
            if(timer >= interval) freeze(true);
        }else{
            float fade = fade();
            float darkness = Mathf.clamp((timer - (interval - fade)) / fade);
            overlay.show(darkness, null, false);
            if(darkness >= 1f) freeze(false);
        }
    }

    private static void freeze(boolean screamer){
        frozen = true;
        player.shooting = false;
        savedBuilding = control.input.isBuilding;
        restoreBuilding = true;
        control.input.isBuilding = false;

        if(screamer){
            overlay.show(image == null ? screamerDim : 1f, image, true);
            if(sound != null){
                screamed = true;
                if(bus != null){
                    sound.play(volume(), 1f, 0f, false, false, bus);
                }else{
                    sound.play(volume());
                }
            }
        }else{
            overlay.show(1f, null, true);
        }
    }

    /** Ends any punishment and restarts the timer. */
    private static void reset(){
        timer = 0f;
        if(frozen){
            frozen = false;
            if(restoreBuilding) control.input.isBuilding = savedBuilding;
            restoreBuilding = false;
        }
        if(overlay != null && overlay.visible) overlay.hide();
        if(screamed){
            screamed = false;
            if(sound != null) sound.stop();
        }
    }

    /** Plays the screamer sound once, for the settings menu. */
    public static void previewSound(){
        if(sound == null) return;
        sound.stop();
        if(bus != null){
            sound.play(volume(), 1f, 0f, false, false, bus);
        }else{
            sound.play(volume());
        }
    }

    /** Lets the player pick the screamer picture. */
    public static void chooseImage(Runnable done){
        PunishMedia.choose(imageSetting, imageSlot, PunishMedia.imageExtensions, file -> {
            boolean ok = loadImage(file);
            done.run();
            return ok;
        });
    }

    /** Lets the player pick the screamer sound. */
    public static void chooseSound(Runnable done){
        PunishMedia.choose(soundSetting, soundSlot, PunishMedia.soundExtensions, file -> {
            boolean ok = loadSound(file);
            done.run();
            return ok;
        });
    }

    public static void clearImage(){
        PunishMedia.clear(imageSetting, imageSlot);
        loadImage(null);
    }

    public static void clearSound(){
        PunishMedia.clear(soundSetting, soundSlot);
        loadSound(null);
    }

    /** Loads or unloads the picture and sound when their settings changed (e.g. by "Reset to Defaults"). */
    private static void syncMedia(){
        String img = Core.settings.getString(imageSetting, "");
        if(!img.equals(imageName)) loadImage(PunishMedia.file(imageSlot, img));
        String snd = Core.settings.getString(soundSetting, "");
        if(!snd.equals(soundName)) loadSound(PunishMedia.file(soundSlot, snd));
    }

    /** Replaces the loaded picture with {@code file} (null unloads it). Returns false when it can't be read. */
    private static boolean loadImage(@Nullable Fi file){
        imageName = Core.settings.getString(imageSetting, "");
        if(image != null){
            image.texture.dispose();
            image = null;
        }
        if(file == null || !file.exists()) return file == null;
        try{
            image = PunishMedia.loadImage(file);
            return true;
        }catch(Throwable t){
            Log.err("[PvP Helper] Could not load picture " + file, t);
            return false;
        }
    }

    /** Replaces the loaded sound with {@code file} (null unloads it). Returns false when it can't be read. */
    private static boolean loadSound(@Nullable Fi file){
        soundName = Core.settings.getString(soundSetting, "");
        if(sound != null){
            sound.stop();
            sound.dispose();
            sound = null;
        }
        if(file == null || !file.exists()) return file == null;
        try{
            Sound loaded = new Sound(file);
            if(!loaded.valid() || loaded.getLength() <= 0f){
                loaded.dispose();
                return false;
            }
            sound = loaded;
            return true;
        }catch(Throwable t){
            Log.err("[PvP Helper] Could not load sound " + file, t);
            return false;
        }
    }

    /** Whether the player can open the map with a key at all. Without one, clicking the overlay opens it. */
    private static boolean hasMapKey(){
        return !mobile && Binding.minimap.value.key != KeyCode.unset;
    }

    /** Full-screen layer under the chat: black fade, screamer picture and the "check the minimap" hint. */
    private static class Overlay extends Table{
        float darkness;
        @Nullable TextureRegion picture;
        final Label hint;
        final Table hintBox;
        final Cell<Table> hintCell;

        Overlay(){
            setFillParent(true);
            visible = false;
            touchable = Touchable.disabled;
            name = "pvphelper/minimap-control";

            hint = new Label("");
            hint.setAlignment(Align.center);
            hint.setWrap(true);
            hintBox = new Table(Styles.black6);
            hintBox.margin(12f, 20f, 12f, 20f);
            hintBox.add(hint).width(420f);
            hintCell = add(hintBox);

            //without a map key (unbound, or mobile) the overlay itself is the way out
            clicked(() -> {
                if(frozen && !hasMapKey()) ui.minimapfrag.toggle();
            });
        }

        /** {@code freeze}: blocks HUD clicks and shows the hint. */
        void show(float darkness, @Nullable TextureRegion picture, boolean freeze){
            this.darkness = darkness;
            this.picture = picture;
            visible = darkness > 0f || picture != null;
            touchable = freeze ? Touchable.enabled : Touchable.disabled;

            hintBox.visible = freeze;
            if(freeze){
                hint.setText(hasMapKey()
                    ? Core.bundle.format("pvphelper.minimapctl.hint", Binding.minimap.value.key.toString())
                    : Core.bundle.get("pvphelper.minimapctl.hint-click"));
            }
            //over a picture the hint moves to the bottom, so it doesn't cover the picture's middle
            if(picture != null){
                bottom();
                hintCell.padBottom(110f);
            }else{
                center();
                hintCell.padBottom(0f);
            }
            invalidate();
        }

        void hide(){
            visible = false;
            touchable = Touchable.disabled;
            darkness = 0f;
            picture = null;
        }

        @Override
        public void draw(){
            Draw.color(0f, 0f, 0f, darkness * parentAlpha);
            Fill.crect(x, y, width, height);

            if(picture != null && picture.width > 0 && picture.height > 0){
                //fill the screen keeping the aspect ratio; overflow past the edges is cropped by the screen
                float s = Math.max(width / picture.width, height / picture.height);
                Draw.color(1f, 1f, 1f, parentAlpha);
                Draw.rect(picture, x + width / 2f, y + height / 2f, picture.width * s, picture.height * s);
            }
            Draw.reset();

            super.draw();
        }
    }
}
