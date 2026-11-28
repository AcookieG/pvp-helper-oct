package io.pproton.pvphelper.wheel;

import arc.*;
import arc.func.*;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import mindustry.ctype.*;
import mindustry.gen.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;

import static mindustry.Vars.*;

/** Dialog for choosing a schematic wheel bundle's icon: vanilla UI icons or block/unit/item/liquid icons. */
public class IconPickerDialog{
    /**
     * Opens the icon picker.
     * @param current the current icon id (see {@link WheelIcons}), highlighted
     * @param onPick called with the chosen id; {@code ""} means "no icon"
     */
    public static void show(String current, Cons<String> onPick){
        new Picker(current == null ? "" : current, onPick).show();
    }

    /** One icon entry: id, drawable, display name and lowercase search text. */
    private static class Entry{
        final String id, name, search;
        final Drawable icon;

        Entry(String id, Drawable icon, String name, String search){
            this.id = id;
            this.icon = icon;
            this.name = name;
            this.search = search.toLowerCase();
        }
    }

    private static class Picker extends BaseDialog{
        final String current;
        final Cons<String> onPick;
        /** Tab 0 is the UI icons, tab i + 1 is {@code WheelIcons.contentTypes[i]}. */
        final Seq<Entry>[] entries;
        final Table grid = new Table();
        int tab = 0;
        String query = "";

        @SuppressWarnings("unchecked")
        Picker(String current, Cons<String> onPick){
            super("@pvphelper.wheel.icon.title");
            this.current = current;
            this.onPick = onPick;
            entries = new Seq[WheelIcons.contentTypes.length + 1];

            int split = current.indexOf(':');
            String prefix = split > 0 ? current.substring(0, split) : "";
            for(int i = 0; i < WheelIcons.contentTypes.length; i++){
                if(WheelIcons.contentTypes[i].name().equals(prefix)) tab = i + 1;
            }

            setFillParent(true);
            addCloseButton();
            buttons.button("@pvphelper.wheel.icon.none", Icon.cancel, () -> pick("")).size(210f, 64f);

            cont.table(top -> {
                top.defaults().height(40f).pad(2f);
                top.button("@pvphelper.wheel.icon.ui", Styles.togglet, () -> setTab(0)).checked(b -> tab == 0).minWidth(120f).growX();
                for(int i = 0; i < WheelIcons.contentTypes.length; i++){
                    int index = i + 1;
                    ContentType type = WheelIcons.contentTypes[i];
                    top.button("@content." + type.name(), Styles.togglet, () -> setTab(index)).checked(b -> tab == index).minWidth(120f).growX();
                }
            }).growX().row();

            cont.table(search -> {
                search.image(Icon.zoom).padRight(8f);
                search.field("", text -> {
                    query = text.trim().toLowerCase();
                    rebuild();
                }).growX().get().setMessageText("@players.search");
            }).growX().padTop(4f).padBottom(4f).row();

            //a short text label instead of an icon
            cont.table(row -> {
                row.add("@pvphelper.wheel.icon.text").padRight(8f);
                String currentText = WheelIcons.text(current);
                TextField field = row.field(currentText == null ? "" : currentText, t -> {}).width(220f).get();
                field.setMaxLength(WheelIcons.maxText);
                field.setMessageText(Core.bundle.format("pvphelper.wheel.icon.text-hint", WheelIcons.maxText));
                row.button("@pvphelper.wheel.icon.text-use", Icon.ok, Styles.flatt, () -> pick(WheelIcons.textId(field.getText()))).marginLeft(12f).marginRight(12f)
                    .height(40f).padLeft(6f).disabled(b -> WheelIcons.textId(field.getText()).isEmpty());
            }).left().padBottom(4f).row();

            cont.pane(grid).grow().scrollX(false);

            resized(true, this::rebuild);
        }

        void setTab(int index){
            if(tab == index) return;
            tab = index;
            rebuild();
        }

        void pick(String id){
            hide();
            onPick.get(id);
        }

        Seq<Entry> entries(int index){
            if(entries[index] != null) return entries[index];

            Seq<Entry> out = new Seq<>();
            if(index == 0){
                Seq<String> names = Icon.icons.keys().toSeq();
                names.sort();
                for(String name : names){
                    //the small variants only duplicate their normal icon
                    if(name.endsWith("Small") && Icon.icons.containsKey(name.substring(0, name.length() - 5))) continue;
                    Drawable icon = Icon.icons.get(name);
                    if(icon != null) out.add(new Entry(WheelIcons.uiId(name), icon, name, name));
                }
            }else{
                ContentType type = WheelIcons.contentTypes[index - 1];
                for(Content c : content.getBy(type)){
                    if(!(c instanceof UnlockableContent u) || u.isHidden() || u.uiIcon == null) continue;
                    out.add(new Entry(WheelIcons.contentId(u), new TextureRegionDrawable(u.uiIcon), u.localizedName, u.localizedName + " " + u.name));
                }
            }
            return entries[index] = out;
        }

        void rebuild(){
            grid.clearChildren();
            grid.marginRight(19f).marginLeft(12f).top().left();
            grid.defaults().size(48f);

            int cols = Math.max(1, (int)Math.min(20, (Core.graphics.getWidth() - Scl.scl(80f)) / Scl.scl(52f)));
            int i = 0;
            for(Entry e : entries(tab)){
                if(!query.isEmpty() && !e.search.contains(query)) continue;

                grid.button(e.icon, Styles.clearTogglei, iconMed, () -> pick(e.id)).tooltip(e.name).get().setChecked(e.id.equals(current));

                if(++i % cols == 0) grid.row();
            }

            if(i == 0){
                grid.add("@none.found").color(arc.graphics.Color.lightGray).colspan(cols);
            }
        }
    }
}
