package io.pproton.pvphelper.wheel;

import arc.*;
import arc.func.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.style.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import arc.util.pooling.*;
import mindustry.graphics.*;
import mindustry.ui.*;

/**
 * The hexagon of the schematic wheel, shared by the in-game wheel and the editor.
 *
 * Bundle {@code i} sits on the hexagon's corner at {@code i * 60} degrees (0 = right, counter-clockwise),
 * like Scheme Size's wheel. The highlighted bundle gets a yellow 120-degree arc around its corner.
 *
 * The element is a square sized to fit the hexagon; the hexagon is drawn at its centre. Sizes are in
 * unscaled UI units and multiplied by {@link #scale}, so the editor can show a bigger copy.
 */
public class HexWheel extends Element{
    public static final float baseRadius = 60f, baseStroke = 24f;
    public static final Color background = Color.valueOf("00000099");

    /** Size multiplier on top of the UI scale. */
    public float scale = 1f;
    /** Icon id of each bundle (see {@link WheelIcons}). */
    public Func<Integer, String> icons = i -> "";
    /** When true, {@link #hovered} follows the mouse every frame. */
    public boolean tracking = true;
    /** Bundle under the mouse, or -1 in the centre. Updated in {@link #act} while {@link #tracking}. */
    public int hovered = -1;
    /** When >= 0, this bundle is highlighted instead of the hovered one. */
    public int selected = -1;
    /** Optional text drawn under the hexagon (e.g. the preset name). */
    public @Nullable Prov<CharSequence> label;

    private final Vec2 tmp = new Vec2();

    public HexWheel(){
        touchable = arc.scene.event.Touchable.enabled;
    }

    public float radius(){
        return Scl.scl(baseRadius) * scale;
    }

    public float stroke(){
        return Scl.scl(baseStroke) * scale;
    }

    @Override
    public float getPrefWidth(){
        //scaled like every other widget's preferred size; Cell sizes are scaled separately
        return Scl.scl((baseRadius + baseStroke) * 2f) * scale;
    }

    @Override
    public float getPrefHeight(){
        return getPrefWidth();
    }

    /** Centre of the hexagon in stage coordinates. */
    public Vec2 center(Vec2 out){
        return localToStageCoordinates(out.set(width / 2f, height / 2f));
    }

    /** Corner of bundle {@code i} in stage coordinates. */
    public Vec2 corner(int i, Vec2 out){
        center(out);
        return out.add(Mathf.cosDeg(i * 60f) * radius(), Mathf.sinDeg(i * 60f) * radius());
    }

    /** The bundle at a stage position: the nearest corner, or -1 within the centre dead zone. */
    public int indexAt(float stageX, float stageY){
        center(tmp);
        float dx = stageX - tmp.x, dy = stageY - tmp.y;
        if(Mathf.len(dx, dy) < stroke()) return -1;
        return Mathf.mod(Math.round(Mathf.angle(dx, dy) / 60f), 6);
    }

    /** Whether a stage position is on or inside the hexagon's ring (for clicks). */
    public boolean onWheel(float stageX, float stageY){
        center(tmp);
        return Mathf.dst(stageX, stageY, tmp.x, tmp.y) <= radius() + stroke();
    }

    /**
     * Where to put a panel of size {@code w x h} next to bundle {@code i}, the way Scheme Size does it:
     * pushed outwards from that corner. Returns the panel's bottom-left corner in stage coordinates,
     * kept inside the screen.
     */
    public Vec2 panelOrigin(int i, float w, float h, Vec2 out){
        center(out);
        float ox = Mathf.cosDeg(i * 60f) * radius() * 1.5f, oy = Mathf.sinDeg(i * 60f) * radius() * 1.5f;
        if(Math.abs(oy) < 0.01f) oy = 0f;
        float x = out.x + ox - (ox > 0 ? 0 : w);
        float y = out.y + oy - (oy > 0 ? 0 : oy == 0 ? h / 2f : h);
        return out.set(Mathf.clamp(x, 0, Math.max(Core.scene.getWidth() - w, 0)), Mathf.clamp(y, 0, Math.max(Core.scene.getHeight() - h, 0)));
    }

    @Override
    public Element hit(float x, float y, boolean touchable){
        if(touchable && this.touchable != arc.scene.event.Touchable.enabled) return null;
        return Mathf.dst(x, y, width / 2f, height / 2f) <= radius() + stroke() ? this : null;
    }

    @Override
    public void act(float delta){
        super.act(delta);
        if(tracking) hovered = indexAt(Core.input.mouseX(), Core.input.mouseY());
    }

    /** A bundle's text label, centred on its corner: about half the ring's thickness tall, shrunk to fit if long. */
    private void drawText(String text, float px, float py, float stroke){
        Font font = Fonts.outline;
        boolean markup = font.getData().markupEnabled;
        float scaleX = font.getData().scaleX, scaleY = font.getData().scaleY;
        //no colour tags: "[" in a label is just a character
        font.getData().markupEnabled = false;
        GlyphLayout layout = Pools.obtain(GlyphLayout.class, GlyphLayout::new);

        font.getData().setScale(1f);
        layout.setText(font, text);
        float fontScale = stroke * 0.5f / Math.max(font.getCapHeight(), 1f);
        if(layout.width * fontScale > stroke * 2.6f) fontScale = stroke * 2.6f / Math.max(layout.width, 1f);
        font.getData().setScale(fontScale);
        layout.setText(font, text);

        font.setColor(Color.white);
        font.getColor().a = parentAlpha;
        font.draw(text, px - layout.width / 2f, py + layout.height / 2f);

        font.setColor(Color.white);
        font.getData().setScale(scaleX, scaleY);
        font.getData().markupEnabled = markup;
        Pools.free(layout);
    }

    @Override
    public void draw(){
        validate();
        float cx = x + width / 2f, cy = y + height / 2f, r = radius(), stroke = stroke(), half = stroke / 2f;

        Draw.color(background, background.a * parentAlpha);
        Lines.stroke(stroke);
        Lines.poly(cx, cy, wheelSidesSetting, r);

        int lit = selected >= 0 ? selected : hovered;
        if(lit >= 0){
            float ox = Mathf.cosDeg(lit * 60f) * half, oy = Mathf.sinDeg(lit * 60f) * half;
            Draw.color(Pal.accent, parentAlpha);
            Lines.stroke(half);
            Lines.arc(cx + ox, cy + oy, r, 1f / 3f, (lit - 1) * 60f, 6);
        }

        float iconSize = stroke * 0.85f;
        for(int i = 0; i < 6; i++){
            float px = cx + Mathf.cosDeg(i * 60f) * r, py = cy + Mathf.sinDeg(i * 60f) * r;
            if(i == lit){
                px += Mathf.cosDeg(i * 60f) * stroke / 3f;
                py += Mathf.sinDeg(i * 60f) * stroke / 3f;
            }
            String id = icons.get(i);
            String text = WheelIcons.text(id);
            Drawable icon = WheelIcons.get(id);
            if(text != null){
                drawText(text, px, py, stroke);
            }else if(icon != null){
                Draw.color(Color.white, parentAlpha);
                icon.draw(px - iconSize / 2f, py - iconSize / 2f, iconSize, iconSize);
            }else{
                Draw.color(Color.gray, 0.6f * parentAlpha);
                Fill.circle(px, py, stroke / 8f);
            }
        }

        if(label != null){
            CharSequence text = label.get();
            if(text != null && text.length() > 0){
                Font font = Fonts.outline;
                GlyphLayout layout = Pools.obtain(GlyphLayout.class, GlyphLayout::new);
                float fontScale = font.getData().scaleX;
                font.getData().setScale(Scl.scl(0.8f));
                layout.setText(font, text);
                font.setColor(Color.white);
                font.getColor().a = parentAlpha;
                font.draw(text, cx - layout.width / 2f, cy - r - stroke - Scl.scl(4f));
                font.getData().setScale(fontScale);
                font.setColor(Color.white);
                Pools.free(layout);
            }
        }

        Draw.reset();
    }
}
