package com.aiyakuaile.clonespace.engine.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import com.aiyakuaile.clonespace.engine.R;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Clone icon identity: the guest app's own icon with the CloneSpace logo
 * badged into the bottom-right corner, so a clone is distinguishable from
 * the original app at a glance. Used for home cards (layout overlay),
 * desktop shortcuts, independent shell launcher icons and recents task
 * icons. The badge artwork ships in the engine resources so it resolves
 * identically in the host and inside independent shells (whose own
 * launcher icon is the clone icon, not ours).
 */
public final class CloneIconBadge {
    /** Badge diameter as a fraction of the icon's smaller side. */
    private static final float BADGE_FRACTION = 0.38f;
    /** Inset from the corner, fraction of the smaller side; keeps the
     *  badge inside launcher shape masks that crop icon corners. */
    private static final float INSET_FRACTION = 0.04f;

    private static volatile Bitmap sBadgeBitmap;

    /** Results already badged, so re-fixing a task description (guest set
     *  + our refresh) never stacks a second badge. Weak keys: entries die
     *  with the bitmap. */
    private static final Set<Bitmap> sBadged =
            Collections.newSetFromMap(new WeakHashMap<Bitmap, Boolean>());

    private CloneIconBadge() {
    }

    /**
     * Returns a copy of {@code base} with the CloneSpace badge drawn in
     * the bottom-right corner. Fail-soft: any problem (or an already
     * badged bitmap) returns {@code base} unchanged; never throws into
     * guest/host launch paths.
     */
    public static Bitmap withBadge(Context context, Bitmap base) {
        if (base == null || context == null) {
            return base;
        }
        synchronized (sBadged) {
            if (sBadged.contains(base)) {
                return base;
            }
        }
        try {
            Bitmap badge = badgeBitmap(context);
            if (badge == null) {
                return base;
            }
            int width = base.getWidth();
            int height = base.getHeight();
            if (width <= 0 || height <= 0) {
                return base;
            }
            Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(result);
            canvas.drawBitmap(base, 0, 0, null);

            float side = Math.min(width, height);
            float diameter = side * BADGE_FRACTION;
            float inset = side * INSET_FRACTION;
            float left = width - inset - diameter;
            float top = height - inset - diameter;
            float centerX = left + diameter / 2f;
            float centerY = top + diameter / 2f;

            // White ring backdrop so the badge reads on any icon color.
            Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
            ring.setColor(Color.WHITE);
            canvas.drawCircle(centerX, centerY, diameter / 2f, ring);

            float ringWidth = Math.max(1f, diameter * 0.06f);
            RectF badgeRect = new RectF(
                    left + ringWidth, top + ringWidth,
                    left + diameter - ringWidth, top + diameter - ringWidth);
            canvas.save();
            Path clip = new Path();
            clip.addCircle(centerX, centerY, diameter / 2f - ringWidth, Path.Direction.CW);
            canvas.clipPath(clip);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            canvas.drawBitmap(badge, null, badgeRect, paint);
            canvas.restore();

            synchronized (sBadged) {
                sBadged.add(result);
            }
            return result;
        } catch (Throwable t) {
            Slog.w("CloneIconBadge", "badge failed, using plain icon", t);
            return base;
        }
    }

    private static Bitmap badgeBitmap(Context context) {
        Bitmap cached = sBadgeBitmap;
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        try {
            Bitmap decoded = BitmapFactory.decodeResource(
                    context.getResources(), R.drawable.clonespace_badge);
            if (decoded != null) {
                sBadgeBitmap = decoded;
            }
            return decoded;
        } catch (Throwable t) {
            Slog.w("CloneIconBadge", "badge artwork unavailable", t);
            return null;
        }
    }
}
