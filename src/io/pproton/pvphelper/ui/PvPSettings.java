package io.pproton.pvphelper.ui;

import arc.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import io.pproton.pvphelper.features.*;
import io.pproton.pvphelper.wheel.*;
import mindustry.gen.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.SettingsMenuDialog.*;
import mindustry.ui.dialogs.SettingsMenuDialog.SettingsTable.*;

import static mindustry.Vars.*;

/** The "PvP Helper" category in the game's settings menu. All mod settings live here. */
public class PvPSettings{
    private static @Nullable SettingsTable table;

    public static void init(){
        ui.settings.addCategory(Core.bundle.get("pvphelper.settings.category", "PvP Helper"), Icon.modePvp, table -> {
            PvPSettings.table = table;

            table.sliderPref(MinimapScale.setting, MinimapScale.def, MinimapScale.min, MinimapScale.max, MinimapScale.step,
                value -> value + "%", MinimapScale::apply);

            table.checkPref(MinimapScrollZoom.setting, MinimapScrollZoom.def, MinimapScrollZoom::apply);

            table.checkPref(MinimapViewBox.setting, MinimapViewBox.def);
            table.checkPref(MinimapViewBox.liveSetting, MinimapViewBox.liveDef);

            table.sliderPref(MinimapUnits.scaleSetting, MinimapUnits.scaleDef, MinimapUnits.scaleMin, MinimapUnits.scaleMax, MinimapUnits.scaleStep, value -> value + "%");
            table.sliderPref(MinimapUnits.brightnessSetting, MinimapUnits.colorDef, MinimapUnits.colorMin, MinimapUnits.colorMax, MinimapUnits.colorStep, value -> value + "%");
            table.sliderPref(MinimapUnits.saturationSetting, MinimapUnits.colorDef, MinimapUnits.colorMin, MinimapUnits.colorMax, MinimapUnits.colorStep, value -> value + "%");
            table.checkPref(MinimapUnits.outlineSetting, MinimapUnits.outlineDef);
            table.pref(new ChoiceSetting(MinimapUnits.outlineColorSetting, MinimapUnits.outlineColorDef, MinimapUnits.outlineColors));
            table.checkPref(MinimapUnits.fixedZoomSetting, MinimapUnits.fixedZoomDef);

            table.checkPref(MinimapUnits.namesSetting, MinimapUnits.namesDef);
            table.sliderPref(MinimapUnits.nameSizeSetting, MinimapUnits.nameSizeDef, MinimapUnits.nameSizeMin, MinimapUnits.nameSizeMax, MinimapUnits.nameSizeStep, value -> value + "%");

            if(EuiSchematics.present()){
                table.checkPref(EuiSchematics.pinSetting, EuiSchematics.pinDef);
            }

            table.pref(new ButtonSetting("pvphelper-edit-hud", Icon.move, HudEditor::open));
            table.sliderPref(WheelSettings.wheelScaleSetting, WheelSettings.uiScale(), WheelSettings.scaleMin, WheelSettings.scaleMax, WheelSettings.scaleStep, value -> value + "%");
            table.sliderPref(WheelSettings.tileScaleSetting, WheelSettings.uiScale(), WheelSettings.scaleMin, WheelSettings.scaleMax, WheelSettings.scaleStep, value -> value + "%");
            table.sliderPref(WheelSettings.columnsSetting, WheelSettings.gridDef, WheelSettings.gridMin, WheelSettings.gridMax, 1, value -> value + "");
            table.sliderPref(WheelSettings.rowsSetting, WheelSettings.gridDef, WheelSettings.gridMin, WheelSettings.gridMax, 1, value -> value + "");
            table.checkPref(WheelSettings.scrollbarSetting, WheelSettings.scrollbarDef);
            table.pref(new ChoiceSetting(WheelSettings.namesSetting, WheelSettings.namesDef, WheelSettings.nameModes));
            table.pref(new ChoiceSetting(WheelSettings.selectSetting, WheelSettings.selectDef, WheelSettings.selectModes));
            table.pref(new ButtonSetting("pvphelper-edit-wheel", Icon.paste, WheelEditor::open));
        });
    }

    /** Rebuilds the category, so it shows settings that were changed elsewhere (e.g. in the HUD editor). */
    public static void refresh(){
        if(table != null) table.rebuild();
    }

    /**
     * A row of toggle buttons, one per value, for a string setting. Button labels come from
     * {@code pvphelper.choice.<value>}. Also used by the HUD editor's menus.
     */
    public static Table choiceRow(String setting, String def, String... values){
        Table row = new Table();
        row.left();
        row.add(Core.bundle.get("setting." + setting + ".name")).left().padRight(10f);
        for(String value : values){
            row.button(Core.bundle.get("pvphelper.choice." + value), Styles.flatTogglet, () -> Core.settings.put(setting, value))
                .checked(b -> Core.settings.getString(setting, def).equals(value)).size(90f, 38f).padLeft(2f);
        }
        return row;
    }

    /** A {@link #choiceRow} in the settings menu. "Reset to Defaults" puts it back to {@code def}. */
    static class ChoiceSetting extends Setting{
        final String def;
        final String[] values;

        ChoiceSetting(String name, String def, String[] values){
            super(name);
            this.def = def;
            this.values = values;
            Core.settings.defaults(name, def);
        }

        @Override
        public void add(SettingsTable table){
            addDesc(table.add(choiceRow(name, def, values))
                .width(Math.min(Core.graphics.getWidth() / 1.2f / Scl.scl(1f), 500f)).left().padTop(6f).get());
            table.row();
        }
    }

    /** A settings row that is just a button. It stores nothing, so "Reset to Defaults" leaves it alone. */
    static class ButtonSetting extends Setting{
        final arc.scene.style.Drawable icon;
        final Runnable action;

        ButtonSetting(String name, arc.scene.style.Drawable icon, Runnable action){
            super(name);
            this.icon = icon;
            this.action = action;
        }

        @Override
        public void add(SettingsTable table){
            addDesc(table.button(title, icon, action)
                .width(Math.min(Core.graphics.getWidth() / 1.2f / Scl.scl(1f), 500f)).height(54f).left().padTop(8f).get());
            table.row();
        }
    }
}
