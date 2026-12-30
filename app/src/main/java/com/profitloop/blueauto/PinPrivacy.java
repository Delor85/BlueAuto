package com.profitloop.blueauto;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;

/** Covers just the phone input. Never receives a credential, input focus or touch. */
final class PinPrivacy {
    private final AccessibilityService service;
    private View cover;
    private boolean drawn;
    private final Rect region = new Rect();
    private int window = -1;
    private String owner = "";

    PinPrivacy(AccessibilityService service) { this.service = service; }

    private WindowManager wm() {
        return (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
    }
    boolean mount(AccessibilityNodeInfo field) {
        if (cover != null) return covers(field);
        Rect rect = new Rect();
        field.getBoundsInScreen(rect);
        if (rect.isEmpty() || rect.left < 0 || rect.top < 0 || field.getPackageName() == null) return false;
        window = field.getWindowId();
        owner = field.getPackageName().toString();
        region.set(rect);
        drawn = false;
        cover = new View(service) {
            @Override protected void onDraw(Canvas c) {
                c.drawColor(Color.rgb(9, 47, 89));
                drawn = true;
            }
        };
        cover.setWillNotDraw(false);
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_SECURE;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(rect.width(), rect.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.OPAQUE);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.x = rect.left;
        params.y = rect.top;
        try { wm().addView(cover, params); return true; }
        catch (RuntimeException e) { clear(); return false; }
    }
    boolean covers(AccessibilityNodeInfo field) {
        if (cover == null || field == null || !drawn || !cover.isShown()
                || !cover.isAttachedToWindow() || field.getWindowId() != window
                || !owner.equals(String.valueOf(field.getPackageName()))
                || DeviceLockState.blocksUssd(service)) return false;
        int[] pos = new int[2];
        cover.getLocationOnScreen(pos);
        Rect current = new Rect();
        field.getBoundsInScreen(current);
        return region.equals(current) && pos[0] == region.left && pos[1] == region.top
                && cover.getWidth() == region.width() && cover.getHeight() == region.height();
    }
    void clear() {
        if (cover != null) {
            try { wm().removeViewImmediate(cover); } catch (RuntimeException ignored) {}
        }
        cover = null; drawn = false; window = -1; owner = ""; region.setEmpty();
    }
}
