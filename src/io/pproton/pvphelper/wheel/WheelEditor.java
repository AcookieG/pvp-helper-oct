package io.pproton.pvphelper.wheel;

import arc.*;
import arc.func.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.input.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;

import static mindustry.Vars.*;

/**
 * The schematic wheel editor: presets on the left, a big copy of the wheel in the middle.
 *
 * Left-click a bundle corner to open its panel (its schematics, as the in-game wheel shows them),
 * right-click it for its options. Right-click a preset for its options. A panel has a read view, where
 * right-click removes a schematic, and a reorder mode that edits a working copy of the order until
 * Apply or Cancel. While reordering, the rest of the editor is locked so the copy can't get lost.
 *
 * It only uses {@link WheelData}, so it works from the main menu as well as in game.
 */
public class WheelEditor extends BaseDialog{
    private static final float maxScale = 2.2f, minScale = 1f, presetWidth = 280f;
    /** How far (unscaled) the pointer has to move before a press on a tile becomes a drag. */
    private static final float dragThreshold = 6f;

    private static @Nullable WheelEditor instance;

    /** Opens the wheel editor (does nothing if it is already open). */
    public static void open(){
        if(instance == null) instance = new WheelEditor();
        if(instance.isShown()) return;
        instance.show();
    }

    private final HexWheel wheel = new HexWheel();
    /** The middle part. The bundle panel is a free child of it, placed next to its corner every frame. */
    private final Table area = new Table();
    private final Table presetList = new Table();
    private Table presetPanel;
    private ScrollPane presetPane;
    private final Vec2 tmp = new Vec2();
    /** The preset the editor shows; when the active preset changes elsewhere, the editor follows. */
    private @Nullable WheelData.Preset shownPreset;

    private @Nullable Table menu;
    /** Bundle whose context menu is open (highlighted on the wheel), or -1. */
    private int menuBundle = -1;

    private @Nullable Table panel;
    private int panelBundle = -1;
    private @Nullable ScrollPane pane;
    private @Nullable Grid grid;
    private @Nullable Label hint;
    /** Seconds left of the "apply or cancel first" hint. */
    private float flash;

    //reorder mode: works on a copy of the keys, written back only on Apply
    private boolean reorder, changed;
    /** Keys of the schematics that exist, in the new order. */
    private final Seq<String> working = new Seq<>();
    /** Keys whose schematic doesn't exist (any more); not shown, kept at the end on Apply. */
    private final Seq<String> missing = new Seq<>();
    private final ObjectMap<String, Schematic> lookup = new ObjectMap<>();
    /** The grid's tile elements, in grid order. */
    private final Seq<Element> tiles = new Seq<>();
    private int dragFrom = -1, dragPointer = -1, dropIndex = -1;
    private boolean dragging;
    private float downX, downY;
    private @Nullable Table ghost;

    /** The size sliders; dragging one fades the editor out and shows {@link WheelPreview}. */
    private final Seq<Slider> sizeSliders = new Seq<>();
    /** Whether the editor is (still) faded by a preview, so the alpha is ours to restore. */
    private boolean faded;

    private WheelEditor(){
        super(Core.bundle.get("pvphelper.wheel.editor.title"));

        wheel.tracking = false;
        wheel.scale = maxScale;
        wheel.icons = i -> WheelData.active().bundles[i].icon;
        wheel.label = () -> WheelData.active().name;

        cont.table(Styles.black6, this::buildPresetPanel).width(presetWidth).growY().padRight(12f);

        area.add(Core.bundle.get("pvphelper.wheel.editor.hint")).color(Pal.lightishGray).top().padTop(4f).row();
        //HexWheel's pref size is already scaled; the bottom pad leaves room for the preset name drawn under it
        area.add(wheel).expand().padBottom(30f);
        cont.add(area).grow();
        cont.table(Styles.black6, this::buildOptionsPanel).width(presetWidth).growY().padLeft(12f);

        buttons.defaults().size(210f, 64f);
        buttons.button(Core.bundle.get("pvphelper.wheel.editor.done"), Icon.ok, this::tryClose);

        wheel.addListener(new InputListener(){
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                int index = wheel.indexAt(event.stageX, event.stageY);
                //the centre does nothing, but swallows the click so it doesn't count as "outside"
                if(index < 0) return true;
                if(reorder){
                    flashLocked();
                }else if(button == KeyCode.mouseRight){
                    openBundleMenu(index, event.stageX, event.stageY);
                }else if(button == KeyCode.mouseLeft){
                    if(panelBundle == index) closePanel();
                    else openPanel(index, false);
                }
                return true;
            }
        });

        //capture phase, so it runs before the clicked widget can open a new menu
        addCaptureListener(new InputListener(){
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                Element target = event.targetActor;
                boolean inMenu = inside(target, menu);
                if(menu != null && !inMenu) closeMenu();
                if(panel != null && !reorder && !inMenu && !inside(target, panel) && !inside(target, wheel)
                    && !inside(target, presetPanel) && !inside(target, buttons)){
                    closePanel();
                }
                return false;
            }
        });

        keyDown(key -> {
            if(key == KeyCode.escape || key == KeyCode.back) Core.app.post(this::back);
        });

        shown(this::refresh);
        hidden(() -> {
            WheelPreview.hide();
            faded = false;
            closeMenu();
            //an unapplied reorder is discarded
            closePanel();
        });
        onResize(this::closeMenu);
    }

    private static boolean inside(@Nullable Element target, @Nullable Element parent){
        return target != null && parent != null && (target == parent || target.isDescendantOf(parent));
    }

    /** Re-reads everything from {@link WheelData}. */
    private void refresh(){
        shownPreset = WheelData.active();
        closeMenu();
        closePanel();
        rebuildPresets();
    }

    /** Esc / back: closes the menu, else cancels a reorder, else closes the editor. */
    private void back(){
        if(menu != null){
            closeMenu();
        }else if(reorder){
            requestCancelReorder();
        }else{
            hide();
        }
    }

    private void tryClose(){
        if(reorder && changed){
            ui.showConfirm(Core.bundle.get("pvphelper.wheel.panel.discard-close"), () -> {
                cancelReorder();
                hide();
            });
        }else{
            hide();
        }
    }

    //region presets

    private void buildPresetPanel(Table t){
        presetPanel = t;
        t.margin(10f);
        t.add(Core.bundle.get("pvphelper.wheel.presets")).color(Pal.accent).left().row();
        t.image(Tex.whiteui, Pal.accent).height(2f).growX().padTop(4f).padBottom(6f).row();

        presetList.top();
        presetPane = new ScrollPane(presetList, Styles.smallPane);
        presetPane.setScrollingDisabledX(true);
        t.add(presetPane).grow().row();

        t.button(Core.bundle.get("pvphelper.wheel.preset.create"), Icon.add, Styles.flatt, this::createPreset).marginLeft(12f).marginRight(12f).growX().height(50f).padTop(6f);
    }

    //region options

    /** Right side: how the wheel looks. Changes apply live to the editor and the next time the wheel opens. */
    private void buildOptionsPanel(Table t){
        t.margin(10f).top();
        t.add(Core.bundle.get("pvphelper.wheel.options")).color(Pal.accent).left().row();
        t.image(Tex.whiteui, Pal.accent).height(2f).growX().padTop(4f).padBottom(6f).row();

        scaleSlider(t, WheelSettings.wheelScaleSetting, () -> {});
        scaleSlider(t, WheelSettings.tileScaleSetting, this::rebuildPanel);
        slider(t, WheelSettings.columnsSetting, WheelSettings.gridDef, WheelSettings.gridMin, WheelSettings.gridMax, 1, "", this::rebuildPanel);
        slider(t, WheelSettings.rowsSetting, WheelSettings.gridDef, WheelSettings.gridMin, WheelSettings.gridMax, 1, "", this::rebuildPanel);

        t.check(Core.bundle.get("setting." + WheelSettings.scrollbarSetting + ".name"), WheelSettings.scrollbar(),
            value -> Core.settings.put(WheelSettings.scrollbarSetting, value)).left().padTop(10f).row();
        choice(t, WheelSettings.namesSetting, WheelSettings.namesDef, WheelSettings.nameModes, this::rebuildPanel);
        choice(t, WheelSettings.selectSetting, WheelSettings.selectDef, WheelSettings.selectModes, null);
    }

    /** A label and a row of toggle buttons for a string setting; labels from {@code pvphelper.choice.<value>}. */
    private void choice(Table t, String setting, String def, String[] values, @Nullable Runnable changed){
        t.add(Core.bundle.get("setting." + setting + ".name")).left().growX().wrap().padTop(10f).row();
        t.table(row -> {
            for(String value : values){
                row.button(Core.bundle.get("pvphelper.choice." + value), Styles.flatTogglet, () -> {
                    Core.settings.put(setting, value);
                    if(changed != null) changed.run();
                }).checked(b -> Core.settings.getString(setting, def).equals(value)).growX().height(40f).pad(2f);
            }
        }).growX().row();
    }

    private void scaleSlider(Table t, String setting, Runnable changed){
        slider(t, setting, WheelSettings.uiScale(), WheelSettings.scaleMin, WheelSettings.scaleMax, WheelSettings.scaleStep, "%", changed);
    }

    /** A labelled slider for an int setting. Dragging it shows the real-size preview (see {@link #sizeSliders}). */
    private void slider(Table t, String setting, int def, int min, int max, int step, String suffix, Runnable changed){
        //wraps instead of running past the panel when the name is long
        Label label = t.add("").left().growX().padTop(10f).get();
        label.setWrap(true);
        t.row();
        Slider slider = new Slider(min, max, step, false);
        slider.setValue(Core.settings.getInt(setting, def));
        Runnable updateLabel = () -> label.setText(Core.bundle.get("setting." + setting + ".name") + ": " + (int)slider.getValue() + suffix);
        updateLabel.run();
        slider.moved(value -> {
            Core.settings.put(setting, (int)value);
            updateLabel.run();
            //no rebuild in the middle of a tile drag; the next rebuild picks the new size up
            if(!dragging) changed.run();
        });
        t.add(slider).growX().row();
        sizeSliders.add(slider);
    }

    //endregion

    private void rebuildPresets(){
        presetList.clearChildren();
        Seq<WheelData.Preset> presets = WheelData.presets();
        for(int i = 0; i < presets.size; i++){
            int index = i;
            WheelData.Preset preset = presets.get(i);

            TextButton button = presetList.button(preset.name, Styles.flatTogglet, () -> {
                if(reorder) flashLocked();
                else selectPreset(index);
            }).growX().height(46f).padBottom(2f).checked(b -> WheelData.activeIndex() == index).get();
            button.getLabel().setEllipsis(true);
            button.getLabel().setAlignment(Align.left);
            button.getLabelCell().growX().minWidth(0f).padLeft(10f).padRight(6f);

            button.addListener(new InputListener(){
                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode key){
                    if(key != KeyCode.mouseRight) return false;
                    if(reorder) flashLocked();
                    else openPresetMenu(preset, event.stageX, event.stageY);
                    return true;
                }
            });
            presetList.row();
        }
    }

    private void selectPreset(int index){
        if(index == WheelData.activeIndex()) return;
        WheelData.setActive(index);
        presetChanged();
    }

    /** The active preset changed: show it, with no panel open. */
    private void presetChanged(){
        shownPreset = WheelData.active();
        closePanel();
    }

    private void createPreset(){
        if(reorder){
            flashLocked();
            return;
        }
        WheelData.Preset preset = WheelData.add(WheelData.freeName());
        WheelData.setActive(WheelData.presets().size - 1);
        presetChanged();
        rebuildPresets();
        //after the list has been laid out with the new entry
        Core.app.post(() -> presetPane.setScrollPercentY(1f));
        rename(preset);
    }

    private void rename(WheelData.Preset preset){
        ui.showTextInput(Core.bundle.get("pvphelper.wheel.preset.rename-title"), Core.bundle.get("pvphelper.wheel.preset.name"), 40, preset.name, text -> {
            String name = text.trim();
            if(name.isEmpty() || name.equals(preset.name)) return;
            preset.name = name;
            WheelData.save();
            rebuildPresets();
        });
    }

    private void openPresetMenu(WheelData.Preset preset, float stageX, float stageY){
        openMenu(preset.name, m -> {
            menuButton(m, "pvphelper.wheel.preset.rename", Icon.pencil, false, () -> rename(preset));
            menuButton(m, "pvphelper.wheel.preset.duplicate", Icon.copy, false, () -> {
                WheelData.Preset copy = WheelData.duplicate(preset, Core.bundle.format("pvphelper.wheel.preset.copy-name", preset.name));
                WheelData.setActive(WheelData.presets().indexOf(copy, true));
                presetChanged();
                rebuildPresets();
            });
            menuButton(m, "pvphelper.wheel.preset.delete", Icon.trash, WheelData.presets().size <= 1, () -> {
                ui.showConfirm(Core.bundle.format("pvphelper.wheel.preset.delete-confirm", preset.name), () -> {
                    if(WheelData.remove(preset)){
                        presetChanged();
                        rebuildPresets();
                    }
                });
            });
        }, stageX, stageY);
    }

    //endregion
    //region context menus

    private void openMenu(String title, Cons<Table> builder, float stageX, float stageY){
        closeMenu();
        stageToLocalCoordinates(tmp.set(stageX, stageY));

        menu = new Table(Styles.black8);
        menu.margin(10f);
        menu.defaults().left().pad(3f);
        menu.add(title).color(Pal.accent).row();
        menu.image(Tex.whiteui, Pal.accent).height(2f).growX().padBottom(4f).row();
        builder.get(menu);
        menu.pack();

        //open down-right of the cursor, but stay on screen
        menu.setPosition(
            Mathf.clamp(tmp.x, 0f, Math.max(getWidth() - menu.getWidth(), 0f)),
            Mathf.clamp(tmp.y - menu.getHeight(), 0f, Math.max(getHeight() - menu.getHeight(), 0f))
        );
        addChild(menu);
    }

    private void menuButton(Table m, String key, Drawable icon, boolean disabled, Runnable action){
        m.button(Core.bundle.get(key), icon, Styles.flatt, () -> {
            closeMenu();
            action.run();
        }).marginLeft(12f).marginRight(12f).growX().height(40f).disabled(b -> disabled).row();
    }

    private void closeMenu(){
        if(menu != null){
            menu.remove();
            menu = null;
        }
        menuBundle = -1;
    }

    private void openBundleMenu(int index, float stageX, float stageY){
        WheelData.Bundle bundle = WheelData.active().bundles[index];
        int count = WheelData.resolve(bundle).size;
        openMenu(bundleName(index), m -> {
            menuButton(m, "pvphelper.wheel.bundle.set-icon", Icon.image, false, () -> pickIcon(index));
            menuButton(m, "pvphelper.wheel.bundle.add", Icon.add, false, () -> pickSchematics(index));
            menuButton(m, "pvphelper.wheel.bundle.reorder", Icon.move, count < 2, () -> openPanel(index, true));
            menuButton(m, "pvphelper.wheel.bundle.clear", Icon.trash, bundle.schematics.isEmpty(), () -> confirmClear(index));
        }, stageX, stageY);
        menuBundle = index;
    }

    //endregion
    //region bundle actions

    private static String bundleName(int index){
        return Core.bundle.format("pvphelper.wheel.bundle.name", index + 1);
    }

    private WheelData.Bundle bundle(){
        return WheelData.active().bundles[panelBundle];
    }

    private void pickIcon(int index){
        WheelData.Bundle bundle = WheelData.active().bundles[index];
        IconPickerDialog.show(bundle.icon, id -> {
            bundle.icon = id;
            WheelData.save();
            if(panelBundle == index) rebuildPanel();
        });
    }

    private void pickSchematics(int index){
        WheelData.Preset preset = WheelData.active();
        WheelData.Bundle bundle = preset.bundles[index];
        String title = Core.bundle.format("pvphelper.wheel.picker-title", preset.name, bundleName(index));
        //a copy, so the picker can't change the bundle before Apply
        SchematicPickerDialog.show(title, new Seq<>(bundle.schematics), keys -> {
            bundle.schematics.set(keys);
            WheelData.save();
            //show the result
            if(WheelData.active() == preset && !reorder) openPanel(index, false);
        });
    }

    private void confirmClear(int index){
        WheelData.Bundle bundle = WheelData.active().bundles[index];
        ui.showConfirm(Core.bundle.format("pvphelper.wheel.bundle.clear-confirm", bundleName(index)), () -> {
            bundle.schematics.clear();
            WheelData.save();
            if(panelBundle == index) rebuildPanel();
        });
    }

    /** Read view: removes a schematic from the bundle right away. */
    private void removeKey(String key){
        if(panel == null || reorder) return;
        bundle().schematics.remove(key);
        WheelData.save();
        rebuildGrid();
    }

    //endregion
    //region bundle panel

    private void openPanel(int index, boolean reorderMode){
        if(reorder) return;
        closePanel();
        panelBundle = index;
        if(reorderMode) beginReorder();
        panel = new Table(Styles.black8);
        area.addChild(panel);
        rebuildPanel();
    }

    /** Closes the panel; a pending reorder is discarded. */
    private void closePanel(){
        endDrag();
        reorder = changed = false;
        working.clear();
        missing.clear();
        lookup.clear();
        flash = 0f;
        if(panel != null) panel.remove();
        panel = null;
        panelBundle = -1;
        pane = null;
        grid = null;
        hint = null;
        tiles.clear();
    }

    private void rebuildPanel(){
        if(panel == null) return;
        endDrag();
        WheelData.Bundle bundle = bundle();
        panel.clearChildren();
        panel.margin(8f);

        if(!reorder){
            panel.table(top -> {
                Drawable icon = WheelIcons.get(bundle.icon);
                String text = WheelIcons.text(bundle.icon);
                if(text != null){
                    top.button(text, Styles.flatt, () -> pickIcon(panelBundle))
                        .minWidth(46f).height(46f).tooltip(Core.bundle.get("pvphelper.wheel.bundle.set-icon"));
                }else{
                    top.button(icon != null ? icon : Icon.image, Styles.flati, 32f, () -> pickIcon(panelBundle))
                        .size(46f).tooltip(Core.bundle.get("pvphelper.wheel.bundle.set-icon"));
                }
                top.button(Core.bundle.get("pvphelper.wheel.bundle.add"), Icon.add, Styles.flatt, () -> pickSchematics(panelBundle)).marginLeft(12f).marginRight(12f)
                    .growX().height(46f).padLeft(4f);
            }).growX().padBottom(6f).row();
        }else{
            panel.add(Core.bundle.format("pvphelper.wheel.panel.reorder-title", bundleName(panelBundle))).color(Pal.accent).left().padBottom(6f).row();
        }

        grid = new Grid();
        grid.top().left();
        pane = new ScrollPane(grid, Styles.smallPane);
        pane.setScrollingDisabledX(true);
        //a drag on a tile has to move the tile, not scroll the pane
        pane.setFlickScroll(!reorder);
        if(reorder) pane.setOverscroll(false, false);
        panel.add(pane).size(WheelTiles.paneWidth(), WheelTiles.paneHeight()).row();
        rebuildGrid();

        hint = panel.add("").width(WheelTiles.paneWidth()).padTop(4f).get();
        hint.setWrap(true);
        updateHint();

        panel.table(bottom -> {
            bottom.defaults().height(44f).growX();
            if(reorder){
                bottom.button(Core.bundle.get("pvphelper.wheel.panel.apply"), Icon.ok, Styles.flatt, this::applyReorder).marginLeft(12f).marginRight(12f);
                bottom.button(Core.bundle.get("pvphelper.wheel.panel.cancel"), Icon.cancel, Styles.flatt, this::cancelReorder).marginLeft(12f).marginRight(12f).padLeft(4f);
            }else{
                bottom.button(Core.bundle.get("pvphelper.wheel.panel.clear"), Icon.trash, Styles.flatt, () -> confirmClear(panelBundle)).marginLeft(12f).marginRight(12f)
                    .disabled(b -> bundle.schematics.isEmpty());
                bottom.button(Core.bundle.get("pvphelper.wheel.panel.reorder"), Icon.move, Styles.flatt, this::startReorder).marginLeft(12f).marginRight(12f)
                    .disabled(b -> tiles.size < 2).padLeft(4f);
            }
        }).growX().padTop(6f);

        panel.pack();
        positionPanel();
    }

    /** Refills the grid only, so the scroll position stays. Never called during a drag. */
    private void rebuildGrid(){
        if(grid == null) return;
        grid.clearChildren();
        tiles.clear();

        Seq<Schematic> list = reorder ? working.map(lookup::get) : WheelData.resolve(bundle());
        if(list.isEmpty()){
            grid.add(Core.bundle.get(reorder ? "pvphelper.wheel.panel.empty-reorder" : "pvphelper.wheel.panel.empty"))
                .color(Color.gray).width(WheelTiles.paneWidth() - 24f).wrap().labelAlign(Align.center).pad(12f);
            return;
        }

        for(int i = 0; i < list.size; i++){
            Schematic schematic = list.get(i);
            String key = reorder ? working.get(i) : WheelData.key(schematic);

            //SchematicImage highlights its border when its grandparent is a hovered Button
            Button tile = new Button(Styles.flati);
            WheelTiles.fill(tile, schematic);
            if(!reorder){
                tile.addListener(new InputListener(){
                    @Override
                    public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                        if(button != KeyCode.mouseRight) return false;
                        //not while the event is still being delivered to this tile
                        Core.app.post(() -> removeKey(key));
                        return true;
                    }
                });
            }

            grid.add(tile).size(WheelTiles.size()).pad(WheelTiles.pad());
            tiles.add(tile);
            if((i + 1) % WheelTiles.columns() == 0) grid.row();
        }
    }

    private void updateHint(){
        if(hint == null) return;
        if(flash > 0f){
            hint.setText(Core.bundle.get("pvphelper.wheel.panel.locked"));
            hint.setColor(Pal.accent);
        }else{
            hint.setText(Core.bundle.get(reorder ? "pvphelper.wheel.panel.reorder-hint" : "pvphelper.wheel.panel.read-hint"));
            hint.setColor(Pal.lightishGray);
        }
        //the panel isn't in a cell, so it has to be resized by hand when the text wraps differently
        if(panel != null) panel.pack();
    }

    /** Something outside the panel was clicked during a reorder: say why nothing happens. */
    private void flashLocked(){
        flash = 2f;
        updateHint();
    }

    /** Puts the panel next to its corner, pushed outwards like in game, kept inside the middle area. */
    private void positionPanel(){
        if(panel == null || panelBundle < 0) return;
        wheel.panelOrigin(panelBundle, panel.getWidth(), panel.getHeight(), tmp);
        area.stageToLocalCoordinates(tmp);
        panel.setPosition(
            Mathf.clamp(tmp.x, 0f, Math.max(area.getWidth() - panel.getWidth(), 0f)),
            Mathf.clamp(tmp.y, 0f, Math.max(area.getHeight() - panel.getHeight(), 0f))
        );
    }

    //endregion
    //region reorder

    private void startReorder(){
        if(panel == null || reorder) return;
        beginReorder();
        rebuildPanel();
    }

    private void beginReorder(){
        lookup.clear();
        for(Schematic schematic : schematics.all()) lookup.put(WheelData.key(schematic), schematic);
        working.clear();
        missing.clear();
        for(String key : WheelData.active().bundles[panelBundle].schematics){
            (lookup.containsKey(key) ? working : missing).add(key);
        }
        reorder = true;
        changed = false;
        flash = 0f;
    }

    private void applyReorder(){
        if(!reorder) return;
        if(changed){
            Seq<String> keys = new Seq<>(working);
            keys.addAll(missing);
            bundle().schematics.set(keys);
            WheelData.save();
        }
        exitReorder();
    }

    private void cancelReorder(){
        if(reorder) exitReorder();
    }

    /** Esc during a reorder: cancel, but ask first if the order was changed. */
    private void requestCancelReorder(){
        endDrag();
        if(changed){
            ui.showConfirm(Core.bundle.get("pvphelper.wheel.panel.discard"), this::cancelReorder);
        }else{
            cancelReorder();
        }
    }

    private void exitReorder(){
        endDrag();
        reorder = changed = false;
        working.clear();
        missing.clear();
        lookup.clear();
        flash = 0f;
        rebuildPanel();
    }

    /** Size of one grid cell (tile and its padding), in stage units. */
    private static float cell(){
        return Scl.scl(WheelTiles.size() + WheelTiles.pad() * 2f);
    }

    private void startDrag(){
        dragging = true;
        tiles.get(dragFrom).color.a = 0.3f;

        ghost = new Table();
        ghost.touchable = Touchable.disabled;
        ghost.add(WheelTiles.preview(lookup.get(working.get(dragFrom)))).size(WheelTiles.size());
        ghost.pack();
        ghost.color.a = 0.7f;
        addChild(ghost);
        updateDrag();
    }

    /** Moves the ghost to the pointer and works out where the tile would be dropped. */
    private void updateDrag(){
        float mx = Core.input.mouseX(), my = Core.input.mouseY();
        if(ghost != null){
            stageToLocalCoordinates(tmp.set(mx, my));
            ghost.setPosition(tmp.x - ghost.getWidth() / 2f, tmp.y - ghost.getHeight() / 2f);
            ghost.toFront();
        }

        if(grid == null || working.isEmpty()){
            dropIndex = -1;
            return;
        }

        grid.stageToLocalCoordinates(tmp.set(mx, my));
        float cell = cell(), lx = tmp.x, fromTop = grid.getHeight() - tmp.y;
        int n = working.size, cols = WheelTiles.columns(), rows = (n + cols - 1) / cols;
        int col = Mathf.clamp((int)Math.floor(lx / cell), 0, cols - 1);
        int row = Mathf.clamp((int)Math.floor(fromTop / cell), 0, rows - 1);
        boolean right = lx - col * cell > cell / 2f;
        int index = Math.min(row * cols + col + (right ? 1 : 0), n);
        dropIndex = index;

        //the marker goes before the tile at the index, or after the previous one at the end of a row / the list
        int markCell = index;
        boolean markRight = false;
        if(index >= n || (right && col == cols - 1)){
            markCell = index - 1;
            markRight = true;
        }
        grid.markerX = (markCell % cols + (markRight ? 1 : 0)) * cell;
        grid.markerY = grid.getHeight() - (markCell / cols + 1) * cell + Scl.scl(WheelTiles.pad());
    }

    private void endDrag(){
        if(dragFrom >= 0 && dragFrom < tiles.size) tiles.get(dragFrom).color.a = 1f;
        dragFrom = dragPointer = dropIndex = -1;
        dragging = false;
        if(grid != null) grid.markerX = Float.NaN;
        if(ghost != null){
            ghost.remove();
            ghost = null;
        }
    }

    /** Moves the tile at {@code from} so it lands before the tile that was at {@code to}. */
    private void move(int from, int to){
        if(to < 0 || from < 0 || from >= working.size) return;
        if(to > from) to--;
        if(to == from) return;
        working.insert(to, working.remove(from));
        changed = true;
        rebuildGrid();
    }

    /**
     * The tile grid. In reorder mode one listener here does the whole drag: tile events bubble up to it,
     * the target is computed from the grid's fixed cell layout, and the grid is only rebuilt on release,
     * because rebuilding during the drag would remove the element that holds the touch focus.
     */
    private class Grid extends Table{
        float markerX = Float.NaN, markerY;

        Grid(){
            addListener(new InputListener(){
                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                    if(!reorder || dragFrom >= 0) return false;
                    int index = tileAt(x, y);
                    if(index < 0) return false;

                    if(button == KeyCode.mouseRight){
                        Core.app.post(() -> {
                            if(reorder && dragFrom < 0 && index < working.size){
                                working.remove(index);
                                changed = true;
                                rebuildGrid();
                            }
                        });
                        return true;
                    }
                    if(button != KeyCode.mouseLeft) return false;

                    dragFrom = index;
                    dragPointer = pointer;
                    dragging = false;
                    downX = event.stageX;
                    downY = event.stageY;
                    return true;
                }

                @Override
                public void touchDragged(InputEvent event, float x, float y, int pointer){
                    if(pointer != dragPointer || dragFrom < 0) return;
                    if(!dragging && Mathf.dst(event.stageX, event.stageY, downX, downY) > Scl.scl(dragThreshold)) startDrag();
                    if(dragging) updateDrag();
                }

                @Override
                public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button){
                    if(pointer != dragPointer || dragFrom < 0) return;
                    if(event.isTouchFocusCancel() || !dragging){
                        endDrag();
                        return;
                    }
                    updateDrag();
                    int from = dragFrom, to = dropIndex;
                    endDrag();
                    move(from, to);
                }
            });
        }

        /** The tile at a local position, or -1. */
        int tileAt(float x, float y){
            float cell = cell(), fromTop = getHeight() - y;
            if(x < 0f || fromTop < 0f) return -1;
            int col = (int)(x / cell), row = (int)(fromTop / cell);
            if(col >= WheelTiles.columns()) return -1;
            int index = row * WheelTiles.columns() + col;
            return index < tiles.size ? index : -1;
        }

        @Override
        public void draw(){
            super.draw();
            if(dragging && !Float.isNaN(markerX)){
                float w = Scl.scl(4f);
                Draw.color(Pal.accent, parentAlpha);
                Fill.crect(x + markerX - w / 2f, y + markerY, w, cell() - Scl.scl(WheelTiles.pad() * 2f));
                Draw.reset();
            }
        }
    }

    //endregion

    @Override
    public void act(float delta){
        super.act(delta);

        //size sliders: show the wheel at its real in-game size, with the editor faded out behind it
        boolean previewing = isShown() && sizeSliders.contains(Slider::isDragging);
        if(previewing){
            faded = true;
            WheelPreview.show(panelBundle >= 0 ? panelBundle : menuBundle >= 0 ? menuBundle : 0);
        }else{
            WheelPreview.hide();
        }
        if(faded){
            color.a = Mathf.approach(color.a, previewing ? 0.15f : 1f, delta * 6f);
            if(!previewing && color.a >= 1f) faded = false;
        }

        //the active preset was changed elsewhere (e.g. the cycle key)
        if(WheelData.active() != shownPreset) refresh();

        //smaller wheel on small screens, so the panels still fit around it
        float avail = Math.min(area.getWidth(), area.getHeight());
        if(avail > 0f){
            float scale = Mathf.clamp(avail * 0.6f / Scl.scl((HexWheel.baseRadius + HexWheel.baseStroke) * 2f), minScale, maxScale);
            if(Math.abs(scale - wheel.scale) > 0.01f){
                wheel.scale = scale;
                wheel.invalidateHierarchy();
            }
        }

        positionPanel();

        wheel.selected = panelBundle >= 0 ? panelBundle : menuBundle;
        float mx = Core.input.mouseX(), my = Core.input.mouseY();
        wheel.hovered = Core.scene.hit(mx, my, true) == wheel ? wheel.indexAt(mx, my) : -1;

        if(dragFrom >= 0 && !Core.input.isTouched()){
            //the release never reached the grid (e.g. focus lost); drop the drag without moving anything
            endDrag();
        }

        if(dragging && pane != null){
            //scroll while holding a tile near the pane's top or bottom edge
            pane.stageToLocalCoordinates(tmp.set(mx, my));
            float edge = Scl.scl(28f), speed = Scl.scl(480f) * delta;
            if(tmp.y > pane.getHeight() - edge) pane.setScrollY(pane.getScrollY() - speed);
            else if(tmp.y < edge) pane.setScrollY(pane.getScrollY() + speed);
            updateDrag();
        }

        if(flash > 0f){
            flash -= delta;
            if(flash <= 0f){
                flash = 0f;
                updateHint();
            }
        }
    }
}
