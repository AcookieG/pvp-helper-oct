package io.pproton.pvphelper.features;

import arc.*;
import arc.graphics.*;
import arc.graphics.Texture.*;
import arc.graphics.g2d.*;
import arc.input.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.entities.*;
import mindustry.gen.*;
import mindustry.graphics.*;

import static mindustry.Vars.*;

/**
 * Replacement for the map element inside the vanilla HUD {@code Minimap}.
 *
 * It draws the same things as vanilla ({@code MinimapRenderer.drawEntities} with
 * {@code fullView = false}): the map texture, units, fog, attack indicators and objective /
 * map markers. The differences: how units are drawn ({@link MinimapUnits}), optional player
 * names, and an optional view box that can be dragged ({@link MinimapViewBox}). Vanilla doesn't
 * let us change only the units, so the rest is a copy of the vanilla code (Mindustry, GPL-3.0).
 *
 * Fairness: units hidden by fog of war are skipped exactly like in vanilla, so the minimap never
 * shows more than the game does.
 */
public class MinimapView extends Element{
    /** {@code MinimapRenderer.baseSize}: half the minimap's view, in tiles, at zoom 1. */
    private static final float baseSize = 16f;

    private final Seq<Unit> units = new Seq<>();
    /** The part of the world the minimap shows, in world units. */
    private final Rect view = new Rect();
    /** The whole minimap texture. */
    private final TextureRegion region = new TextureRegion();
    private final Mat transform = new Mat(), previous = new Mat();
    private final Color unitColor = new Color();
    /** Offset from the cursor to the camera centre while dragging, in world units. Always zero: the box centre snaps to the cursor. */
    private final Vec2 grab = new Vec2();
    /** Where the drag wants the camera, in world units, before keeping it inside the map. */
    private final Vec2 target = new Vec2();
    /** Pointer position at the last drag event, on this element. */
    private float lastX, lastY;

    /**
     * Centre of the minimap's view, in tiles. It follows the camera like vanilla, except while the
     * view box is dragged: the box stays under the cursor, and the map either holds still (live
     * follow off) or scrolls once the box nears the minimap's edge (live follow on). Afterwards
     * it glides back to the camera. It never leaves the map.
     */
    private float centerX = Float.NaN, centerY = Float.NaN;
    private boolean dragging, returning;

    /** How many tiles past the map's edges the view box (the camera) may be dragged. The minimap itself stays inside the map. */
    private static final float cameraOverscroll = 5f;

    /** Live follow: how far, as a fraction of the half-view, the camera may go from the minimap's centre before it scrolls. */
    private static final float liveDeadZone = 0.4f;
    /** Live follow: scroll speed at the minimap's edge, in half-views per second, before the hold boost. */
    private static final float liveScrollSpeed = 1.2f;
    /** Live follow: holding the box in the edge zone ramps the speed up to this many times... */
    private static final float liveMaxBoost = 4f;
    /** ...over this many seconds. */
    private static final float liveBoostTime = 1.5f;

    /** Seconds the view box has been held in the edge zone during this drag. */
    private float edgeTime;

    public MinimapView(){
        //right-click pans the camera to that spot, like vanilla
        addListener(new ClickListener(KeyCode.mouseRight){
            @Override
            public void clicked(InputEvent event, float cx, float cy){
                if(renderer.minimap.getTexture() == null) return;
                control.input.panCamera(toWorld(cx, cy, Tmp.v1));
            }
        });

        //view box mode: left-drag moves the camera instead of opening the full map
        addListener(new InputListener(){
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                if(!MinimapViewBox.enabled() || button != KeyCode.mouseLeft || pointer != 0 || dragging) return false;
                if(renderer.minimap.getTexture() == null) return false;

                //keep the press from reaching Minimap's own click listener, which opens the full map
                event.stop();

                dragging = true;
                returning = false;
                edgeTime = 0f;
                lastX = x;
                lastY = y;

                //the box's centre always snaps to the cursor, wherever it was pressed
                Vec2 point = toWorld(x, y, Tmp.v1);
                grab.setZero();
                target.set(point).sub(grab);
                panCamera();
                return true;
            }

            @Override
            public void touchDragged(InputEvent event, float x, float y, int pointer){
                if(!dragging || pointer != 0) return;

                lastX = x;
                lastY = y;
                target.set(toWorld(x, y, Tmp.v1)).sub(grab);
                panCamera();
            }

            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button){
                if(dragging && pointer == 0){
                    dragging = false;
                    //glide back to centring on the camera
                    returning = true;
                }
            }
        });
    }

    /**
     * Moves the camera to {@link #target}, at most {@link #cameraOverscroll} tiles past the map's
     * edges. The target itself isn't clamped, so after pushing past an edge the box only comes
     * back once the cursor does.
     */
    private void panCamera(){
        float margin = cameraOverscroll * tilesize;
        control.input.panCamera(Tmp.v2.set(
            Mathf.clamp(target.x, -margin, (world.width() - 1) * tilesize + margin),
            Mathf.clamp(target.y, -margin, (world.height() - 1) * tilesize + margin)
        ));
    }

    /** Converts a position on this element to world coordinates, using the view drawn last frame. */
    private Vec2 toWorld(float x, float y, Vec2 out){
        if(view.width <= 0f) return out.set(Core.camera.position);
        //inverse of the transform in drawEntities, including its half-tile shift
        return out.set(
            view.x + x / getWidth() * view.width - tilesize / 2f,
            view.y + y / getHeight() * view.height - tilesize / 2f
        );
    }

    private void updateCenter(){
        float sz = baseSize * renderer.minimap.getZoom();
        float cameraX = clampCenter(Core.camera.position.x / tilesize, sz, world.width());
        float cameraY = clampCenter(Core.camera.position.y / tilesize, sz, world.height());

        if(Float.isNaN(centerX)){
            centerX = cameraX;
            centerY = cameraY;
        }else if(dragging){
            if(MinimapViewBox.live()){
                //re-aim every frame from the last cursor position, so holding the box near the
                //minimap's edge keeps scrolling; the box itself stays under the cursor
                target.set(toWorld(lastX, lastY, Tmp.v1)).sub(grab);
                panCamera();
                cameraX = clampCenter(Core.camera.position.x / tilesize, sz, world.width());
                cameraY = clampCenter(Core.camera.position.y / tilesize, sz, world.height());

                edgeScroll(cameraX, cameraY, sz);
            }
            //otherwise the map holds still for the whole drag
        }else if(returning){
            edgeTime = 0f;
            centerX = Mathf.lerpDelta(centerX, cameraX, 0.2f);
            centerY = Mathf.lerpDelta(centerY, cameraY, 0.2f);
            if(Mathf.dst(centerX, centerY, cameraX, cameraY) < 0.05f){
                returning = false;
                centerX = cameraX;
                centerY = cameraY;
            }
        }else{
            centerX = cameraX;
            centerY = cameraY;
        }

        //never let the view centre leave the map: past the edges the minimap would show nothing
        centerX = clampCenter(centerX, sz, world.width());
        centerY = clampCenter(centerY, sz, world.height());
    }

    /** Clamps a view centre (tiles) so a view of half-size {@code sz} stays inside a map of size {@code mapSize}. */
    private static float clampCenter(float value, float sz, float mapSize){
        if(sz * 2f >= mapSize) return mapSize / 2f;
        return Mathf.clamp(value, sz, mapSize - sz);
    }

    /**
     * Live follow: scrolls the view towards the camera once the camera leaves the middle of the
     * minimap. Speed grows with how deep into the edge zone the box is, capped at the minimap's
     * edge so a minimap against the screen border (where the cursor can't go further) scrolls as
     * fast as anywhere else. Holding the box in the edge zone also speeds it up over time.
     */
    private void edgeScroll(float cameraX, float cameraY, float sz){
        float deadZone = sz * liveDeadZone;
        float depthX = edgeDepth(cameraX - centerX, deadZone, sz), depthY = edgeDepth(cameraY - centerY, deadZone, sz);

        if(depthX == 0f && depthY == 0f){
            edgeTime = 0f;
            return;
        }

        edgeTime += Time.delta / 60f;
        float boost = 1f + (liveMaxBoost - 1f) * Interp.smooth.apply(Mathf.clamp(edgeTime / liveBoostTime));
        //tiles per tick; relative to the view size, so it feels the same at any minimap zoom
        float speed = sz * liveScrollSpeed * boost / 60f * Time.delta;

        centerX += depthX * speed;
        centerY += depthY * speed;
    }

    /** -1..1: how far past the dead zone an offset from the centre is, 1 being the minimap's edge or beyond. 0 inside the dead zone. */
    private static float edgeDepth(float offset, float deadZone, float sz){
        float past = Math.abs(offset) - deadZone;
        if(past <= 0f) return 0f;
        return Math.signum(offset) * Mathf.clamp(past / Math.max(sz - deadZone, 0.001f));
    }

    /** Works out {@link #view} around the view centre, the same way vanilla does around the camera. */
    private void updateView(){
        float sz = baseSize * renderer.minimap.getZoom();
        float dx = clampCenter(centerX, sz, world.width());
        float dy = clampCenter(centerY, sz, world.height());
        view.set((dx - sz) * tilesize, (dy - sz) * tilesize, sz * 2 * tilesize, sz * 2 * tilesize);
    }

    @Override
    public void draw(){
        Texture texture = renderer.minimap.getTexture();
        if(texture == null) return;

        updateCenter();
        updateView();

        if(!clipBegin()) return;

        Draw.alpha(parentAlpha);
        drawEntities(texture, x, y, width, height);

        clipEnd();
    }

    private void drawEntities(Texture texture, float x, float y, float w, float h){
        units.clear();
        Units.nearby(view.x, view.y, view.width, view.height, units::add);

        //draw in world coordinates from here on
        previous.set(Draw.trans());
        transform.idt();
        transform.translate(x, y);
        transform.scl(Tmp.v1.set(w / view.width, h / view.height));
        transform.translate(-view.x, -view.y);
        transform.translate(tilesize / 2f, tilesize / 2f);
        Draw.trans(transform);

        //the map texture, placed in the world: pixel i covers tile i, which (with the half-tile
        //shift above) spans -tilesize/2 .. +tilesize/2 around the tile's centre; this matches
        //vanilla's texture region exactly
        region.set(texture);
        float mapW = world.width() * tilesize, mapH = world.height() * tilesize;
        Draw.rect(region, mapW / 2f - tilesize / 2f, mapH / 2f - tilesize / 2f, mapW, mapH);

        float worldPerPixel = view.width / w;
        drawUnits(worldPerPixel);
        drawFog();
        drawIndicators();
        drawMarkers();
        //after the fog, so they stay readable
        drawPlayerNames(worldPerPixel);
        drawViewBox(worldPerPixel);

        Draw.trans(previous);
    }

    /** Size units are drawn at, in world units. */
    private float unitSize(){
        //vanilla size, times our scale; world space, so it grows with the minimap
        float size = Scl.scl(1f) * tilesize * 3f * MinimapUnits.scale();
        //zooming changes how much world the minimap shows; scaling by the zoom cancels that out on screen
        if(MinimapUnits.fixedZoom()) size *= renderer.minimap.getZoom() / MinimapUnits.defaultZoom;
        return size;
    }

    /**
     * Player names above their units. Drawn at a constant size on screen, whatever the minimap's
     * size or zoom. Never shown for players hidden by fog.
     */
    private void drawPlayerNames(float worldPerPixel){
        if(!MinimapUnits.names()) return;

        float scale = MinimapUnits.nameScale();
        float lift = unitSize() / 2f + Scl.scl(7f) * scale * worldPerPixel;

        for(Player other : Groups.player){
            if(other.dead() || other.unit().inFogTo(player.team()) || !view.contains(other.x, other.y)) continue;
            renderer.minimap.drawLabel(other.x, other.y + lift, other.name, other.color, worldPerPixel * scale);
        }
        Draw.reset();
    }

    /** The camera's view as a rectangle, like on the full-screen map. */
    private void drawViewBox(float worldPerPixel){
        if(!MinimapViewBox.enabled()) return;

        Rect bounds = Core.camera.bounds(Tmp.r1);
        Draw.color(Pal.accent);
        Lines.stroke(Scl.scl(2f) * worldPerPixel);
        Lines.rect(bounds.x, bounds.y, bounds.width, bounds.height);
        Draw.reset();
    }

    /** @param worldPerPixel how many world units one screen pixel covers. */
    private void drawUnits(float worldPerPixel){
        float size = unitSize();
        boolean outline = MinimapUnits.outline();
        Color outlineColor = MinimapUnits.outlineColor();
        //about 1px at the default sizes, thicker as units get bigger on screen (at least 1px)
        float outlineWidth = Math.max(size * 0.12f, worldPerPixel);

        for(Unit unit : units){
            if(unit.inFogTo(player.team()) || !unit.type.drawMinimap) continue;

            TextureRegion icon = unit.icon();
            float width = size, height = size * (float)icon.height / icon.width, rotation = unit.rotation() - 90f;

            if(outline){
                Draw.mixcol(outlineColor, 1f);
                for(int i = 0; i < 8; i++){
                    float angle = i * 45f;
                    Draw.rect(icon, unit.x + Mathf.cosDeg(angle) * outlineWidth, unit.y + Mathf.sinDeg(angle) * outlineWidth, width, height, rotation);
                }
            }

            Draw.mixcol(MinimapUnits.adjust(unit.team.color, unitColor), 1f);
            Draw.rect(icon, unit.x, unit.y, width, height, rotation);
            Draw.reset();
        }

        Draw.reset();
    }

    private void drawFog(){
        if(!state.rules.fog) return;

        Draw.shader(Shaders.fog);
        Texture staticTex = renderer.fog.getStaticTexture(), dynamicTex = renderer.fog.getDynamicTexture();

        //crisp pixels
        dynamicTex.setFilter(TextureFilter.nearest);

        Tmp.tr1.set(dynamicTex);
        Tmp.tr1.set(0f, 1f, 1f, 0f);

        float wf = world.width() * tilesize;
        float hf = world.height() * tilesize;

        Draw.color(state.rules.dynamicColor, Float.isNaN(state.rules.dynamicColor.a) ? 0.5f : Math.max(0.5f, state.rules.dynamicColor.a));
        Draw.rect(Tmp.tr1, wf / 2, hf / 2, wf, hf);

        if(state.rules.staticFog){
            staticTex.setFilter(TextureFilter.nearest);

            Tmp.tr1.texture = staticTex;
            //must be black to fit with borders
            Draw.color(0f, 0f, 0f, 1f);
            Draw.rect(Tmp.tr1, wf / 2, hf / 2, wf, hf);
        }

        Draw.color();
        Draw.shader();
    }

    private void drawIndicators(){
        LongSeq indicators = control.indicators.list();
        float fin = ((Time.globalTime / 30f) % 1f);
        float rad = fin * 5f + tilesize - 2f;
        Lines.stroke(Scl.scl((1f - fin) * 4f + 0.5f));

        for(int i = 0; i < indicators.size; i++){
            long ind = indicators.items[i];
            int
            pos = Indicator.pos(ind),
            ix = Point2.x(pos),
            iy = Point2.y(pos);
            float time = Indicator.time(ind), offset = 0f;

            //fix multiblock offset
            Building build = world.build(pos);
            if(build != null){
                offset = build.block.offset / tilesize;
            }

            Draw.color(Color.orange, Color.scarlet, Mathf.clamp(time / 70f));

            Lines.square((ix + 0.5f + offset) * tilesize, (iy + 0.5f + offset) * tilesize, rad);
        }

        Draw.reset();
    }

    private void drawMarkers(){
        state.rules.objectives.eachRunning(obj -> {
            for(var marker : obj.markers){
                if(marker.minimap != -1){
                    marker.draw(1);
                }
            }
        });
        for(var marker : state.markers.mapMarkers){
            marker.draw(1);
        }
        Draw.reset();
    }
}
