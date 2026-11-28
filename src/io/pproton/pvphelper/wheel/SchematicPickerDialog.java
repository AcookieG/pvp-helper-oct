package io.pproton.pvphelper.wheel;

import arc.*;
import arc.func.*;
import arc.graphics.*;
import arc.input.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;
import mindustry.ui.dialogs.SchematicsDialog.*;

import java.util.regex.*;

import static mindustry.Vars.*;

/**
 * Picker for the schematics of one wheel bundle. Looks like the vanilla schematics dialog (search, tag filter, grid of tiles),
 * but a click toggles a schematic's selection instead of using it.
 *
 * Not a {@link SchematicsDialog} subclass: its setup is package-private and tied to placing schematics.
 * A new instance is made per {@link #show}, so no state survives between openings.
 */
public class SchematicPickerDialog extends BaseDialog{
    private static final float tagh = 42f;
    private static final Pattern ignoreSymbols = Pattern.compile("[`~!@#$%^&*()\\-_=+{}|;:'\",<.>/?]");

    private final Seq<String> current;
    private final Cons<Seq<String>> onApply;

    /** Keys that are selected. Starts as {@code current}, which includes keys whose schematic no longer exists. */
    private final ObjectSet<String> selected = new ObjectSet<>();
    /** Newly selected keys (not in {@code current}), in click order. */
    private final Seq<String> added = new Seq<>();
    /** How many of the initially selected keys don't resolve; they can't be deselected and aren't counted. */
    private int missing;

    private String search = "";
    private final Seq<String> tags = new Seq<>();
    private final Seq<String> selectedTags = new Seq<>();
    private Runnable rebuildPane = () -> {};
    private int lastCols = -1;

    private SchematicPickerDialog(String title, Seq<String> current, Cons<Seq<String>> onApply){
        super(title);
        this.current = new Seq<>(current);
        this.onApply = onApply;

        selected.addAll(this.current);

        ObjectSet<String> existing = new ObjectSet<>();
        for(Schematic s : schematics.all()) existing.add(WheelData.key(s));
        for(String key : selected){
            if(!existing.contains(key)) missing++;
        }

        //like vanilla: the saved tag list, plus tags found on schematics that aren't in it yet (not saved from here)
        tags.addAll(Core.settings.getJson("schematic-tags", Seq.class, String.class, Seq::new));
        for(Schematic s : schematics.all()){
            for(String tag : s.labels){
                if(!tags.contains(tag)) tags.add(tag);
            }
        }

        buttons.defaults().size(210f, 64f);
        buttons.button("@back", Icon.left, this::tryClose);
        buttons.button("@pvphelper.picker.apply", Icon.ok, this::apply);
        makeButtonOverlay();

        //Esc and Android back go through the same check as the back button. Not closeOnBack(Runnable): that one
        //always hides the dialog as well, so the changes were gone whatever the player answered
        keyDown(key -> {
            if(key == KeyCode.escape || key == KeyCode.back) Core.app.post(this::tryClose);
        });

        setup();
    }

    /**
     * Opens the "Add schematics" dialog for a bundle.
     * @param title dialog title (e.g. the bundle/preset name)
     * @param current keys of the schematics already in the bundle, in order; shown as selected
     * @param onApply called only on Apply, with the new ordered key list: kept keys stay in their old order,
     *                newly selected ones are appended in the order they were clicked
     */
    public static void show(String title, Seq<String> current, Cons<Seq<String>> onApply){
        new SchematicPickerDialog(title, current, onApply).show();
    }

    /** The key list that Apply would give: still-selected old keys in place (including unresolvable ones), then new ones. */
    private Seq<String> result(){
        Seq<String> out = current.select(selected::contains);
        out.addAll(added);
        return out;
    }

    private boolean changed(){
        return !result().equals(current);
    }

    private void apply(){
        onApply.get(result());
        hide();
    }

    private void tryClose(){
        if(changed()){
            ui.showConfirm("@confirm", "@pvphelper.picker.discard", this::hide);
        }else{
            hide();
        }
    }

    private void select(String key){
        if(selected.add(key) && !current.contains(key)) added.add(key);
    }

    private void deselect(String key){
        if(selected.remove(key)) added.remove(key);
    }

    private void setup(){
        cont.top();
        cont.clear();

        TextField searchField = new TextField();
        searchField.setMessageText("@schematic.search");
        searchField.changed(() -> {
            search = searchField.getText();
            rebuildPane.run();
        });
        searchField.clicked(KeyCode.mouseRight, () -> {
            if(!search.isEmpty()){
                search = "";
                searchField.clearText();
                rebuildPane.run();
            }
        });

        cont.table(s -> {
            s.left();
            s.image(Icon.zoom);
            s.add(searchField).growX();
            s.label(() -> Core.bundle.format("pvphelper.picker.selected", selected.size - missing)).padLeft(12f).padRight(4f);
        }).fillX().padBottom(4);

        cont.row();

        cont.table(in -> {
            in.left();
            in.add("@schematic.tags").padRight(4);

            //tags (no scroll pane visible)
            in.pane(Styles.noBarPane, t -> {
                t.left();
                t.defaults().pad(2).height(tagh);
                for(String tag : tags){
                    t.button(tag, Styles.togglet, () -> {
                        if(selectedTags.contains(tag)){
                            selectedTags.remove(tag);
                        }else{
                            selectedTags.add(tag);
                        }
                        rebuildPane.run();
                    }).checked(selectedTags.contains(tag)).with(c -> c.getLabel().setWrap(false));
                }
            }).fillX().height(tagh).scrollY(false);
        }).height(tagh).fillX();

        cont.row();

        cont.pane(t -> {
            t.top();

            //column count follows the window width; checked here instead of a resize event listener, which would leak per dialog instance
            t.update(() -> {
                if(Core.input.isShowingTextInput()) return;
                if(columns() != lastCols) rebuildPane.run();
            });

            rebuildPane = () -> {
                int cols = lastCols = columns();

                t.clear();
                int i = 0;
                String searchString = ignoreSymbols.matcher(search.toLowerCase()).replaceAll("");
                boolean any = false;

                for(Schematic s : schematics.all()){
                    //make sure *tags* fit
                    if(selectedTags.any() && !s.labels.containsAll(selectedTags)) continue;
                    //make sure search fits
                    if(!search.isEmpty() && !ignoreSymbols.matcher(s.name().toLowerCase()).replaceAll("").contains(searchString)) continue;
                    any = true;

                    String key = WheelData.key(s);

                    Button button = t.button(b -> {
                        b.top();
                        b.margin(0f);

                        SchematicImage image = new SchematicImage(s);
                        Color unselected = image.borderColor;
                        //the picture's own border is what shows the selection. Vanilla also turns it yellow on hover
                        //when the image sits directly in a button's stack; the extra table stops that, so yellow
                        //always means "selected" and hover gets a light grey border instead
                        image.update(() -> image.borderColor = selected.contains(key) ? Pal.accent : b.isOver() ? Color.lightGray : unselected);

                        b.stack(new Table(w -> w.add(image.setScaling(Scaling.fit)).grow()), new Table(n -> {
                            n.top();
                            n.table(Styles.black3, c -> {
                                Label label = c.add(s.name()).style(Styles.outlineLabel).color(Color.white).top().growX().maxWidth(200f - 8f).get();
                                label.setEllipsis(true);
                                label.setAlignment(Align.center);
                            }).growX().margin(1).pad(4).maxWidth(Scl.scl(200f - 8f)).padBottom(0);
                        })).size(200f);
                    }, () -> {
                        if(selected.contains(key)){
                            deselect(key);
                        }else{
                            select(key);
                        }
                    }).pad(4).style(Styles.flati).get();

                    button.getStyle().up = Tex.pane;
                    //right click only removes
                    button.clicked(KeyCode.mouseRight, () -> deselect(key));

                    if(++i % cols == 0){
                        t.row();
                    }
                }

                if(!any){
                    if(!searchString.isEmpty() || selectedTags.any()){
                        t.add("@none.found");
                    }else{
                        t.add("@none").color(Color.lightGray);
                    }
                }
            };

            rebuildPane.run();
        }).grow().scrollX(false);
    }

    private int columns(){
        return Math.max((int)(Core.graphics.getWidth() / Scl.scl(230)), 1);
    }
}
