package io.pproton.pvphelper.features;

import arc.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.ui.layout.*;
import arc.util.*;

/**
 * A saved on-screen position for a full-screen HUD table (a "block") whose content we move around.
 *
 * The position is stored as two fractions of the free space around the block's content:
 * x = 0 is flush left and 1 is flush right; y = 0 is flush bottom and 1 is flush top.
 * Fractions keep the content in the same spot, relative to the screen, when the window is
 * resized or the content changes size.
 *
 * To apply it, the block is aligned top-left and its content is pushed into place with margins,
 * so the game's own table layout does the rest.
 *
 * "Content" is everything the block holds. All sizes are measured from the real layout instead
 * of assumed, because other mods may attach their own elements (Extended UI puts its schematics
 * table into the vanilla minimap block).
 */
public class BlockPosition{
    public final String settingX, settingY;
    public final float defX, defY;

    private @Nullable Table appliedTo;
    private float appliedLeft = Float.NaN, appliedTop = Float.NaN;

    private static final Vec2 tmp = new Vec2();

    /** @param prefix settings key prefix; the keys are {@code prefix-x} and {@code prefix-y}. */
    public BlockPosition(String prefix, float defX, float defY){
        this.settingX = prefix + "-x";
        this.settingY = prefix + "-y";
        this.defX = defX;
        this.defY = defY;
    }

    public float x(){
        return Mathf.clamp(Core.settings.getFloat(settingX, defX));
    }

    public float y(){
        return Mathf.clamp(Core.settings.getFloat(settingY, defY));
    }

    public void set(float x, float y){
        Core.settings.put(settingX, Mathf.clamp(x));
        Core.settings.put(settingY, Mathf.clamp(y));
    }

    public void reset(){
        set(defX, defY);
    }

    /** Positions the block's content. Cheap to call every frame: it only relayouts when something changed. */
    public void apply(Table block){
        float left = x() * freeWidth(block), top = (1f - y()) * freeHeight(block);
        if(block == appliedTo && left == appliedLeft && top == appliedTop) return;
        appliedTo = block;
        appliedLeft = left;
        appliedTop = top;

        //Table margins are given in UI units and scaled internally
        float scale = Scl.scl(1f);
        block.top().left();
        block.marginLeft(left / scale);
        block.marginTop(top / scale);
        block.invalidate();
    }

    /** Saves the position that puts the content's top-left corner at the given stage coordinates. */
    public void setFromStage(Table block, float stageLeft, float stageTop){
        float left = stageLeft - stageX(block), top = stageY(block) + block.getHeight() - stageTop;
        float freeW = freeWidth(block), freeH = freeHeight(block);
        set(freeW > 0f ? Mathf.clamp(left, 0f, freeW) / freeW : x(), freeH > 0f ? 1f - Mathf.clamp(top, 0f, freeH) / freeH : y());
    }

    /** Width of the block's content, in pixels. */
    public static float contentWidth(Table block){
        return block.getPrefWidth() - block.getMarginLeft() - block.getMarginRight();
    }

    /** Height of the block's content, in pixels. */
    public static float contentHeight(Table block){
        return block.getPrefHeight() - block.getMarginTop() - block.getMarginBottom();
    }

    /** Horizontal free space the content can move in, in pixels. */
    public static float freeWidth(Table block){
        return Math.max(block.getWidth() - contentWidth(block), 0f);
    }

    /** Vertical free space the content can move in, in pixels. */
    public static float freeHeight(Table block){
        return Math.max(block.getHeight() - contentHeight(block), 0f);
    }

    /** How far the element's left edge is from the content's left edge, in pixels. */
    public static float offsetLeft(Table block, Element element){
        return stageX(element) - stageX(block) - block.getMarginLeft();
    }

    /** How far the element's top edge is below the content's top edge, in pixels. */
    public static float offsetTop(Table block, Element element){
        float blockTop = stageY(block) + block.getHeight(), elementTop = stageY(element) + element.getHeight();
        return blockTop - elementTop - block.getMarginTop();
    }

    /** Stage bounds of the block's content. */
    public static Rect contentBounds(Table block, Rect out){
        float h = contentHeight(block);
        return out.set(stageX(block) + block.getMarginLeft(), stageY(block) + block.getHeight() - block.getMarginTop() - h, contentWidth(block), h);
    }

    public static float stageX(Element e){
        return e.localToStageCoordinates(tmp.set(0f, 0f)).x;
    }

    public static float stageY(Element e){
        return e.localToStageCoordinates(tmp.set(0f, 0f)).y;
    }
}
