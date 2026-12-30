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
    // Keep the cover while cancellation or dismissal is still being rendered by Phone.
    private final android.os.Handler disposal = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean closing;
    private boolean exposedInput;
    private AccessibilityNodeInfo originalEmptyField;
    private final Runnable verifyClosed = new Runnable() {
        @Override public void run() {
            if (!closing || cover == null) return;
            if (stillVisible()) {
                disposal.postDelayed(this, 450L);
            } else {
                dispose();
            }
        }
    };
    private final Rect region = new Rect();
    private int window = -1;
    private String owner = "";

    PinPrivacy(AccessibilityService service) { this.service = service; }

    private WindowManager wm() {
        return (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
    }
    boolean mount(AccessibilityNodeInfo field) {
        if (closing && !stillVisible()) dispose();
        if (cover != null) return !closing && covers(field);
        Rect rect = new Rect();
        field.getBoundsInScreen(rect);
        if (rect.isEmpty() || rect.left < 0 || rect.top < 0 || field.getPackageName() == null) return false;
        originalEmptyField = AccessibilityNodeInfo.obtain(field);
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
        if (closing || cover == null || field == null || !drawn || !cover.isShown()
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
    void beginEntry() { exposedInput = true; }

    private boolean stillVisible() {
        try {
            // A result can replace the editor inside the same Phone window.
            // Refresh a temporary copy and release it without reading its text.
            if (originalEmptyField != null) {
                AccessibilityNodeInfo copy = AccessibilityNodeInfo.obtain(originalEmptyField);
                try {
                    if (copy.refresh()) return copy.isVisibleToUser() && (copy.isEditable() || copy.isFocused());
                } finally { copy.recycle(); }
            }
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> windows = service.getWindows();
            if (windows != null) {
                for (android.view.accessibility.AccessibilityWindowInfo item : windows) {
                    if (item.getId() == window) {
                        AccessibilityNodeInfo root = item.getRoot();
                        return root == null || root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) != null;
                    }
                }
            }
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            return root != null && root.getWindowId() == window
                    && owner.equals(String.valueOf(root.getPackageName()));
        } catch (RuntimeException unavailable) {
            return true;
        }
    }
    void clear() {
        if (cover == null || closing) return;
        if (!exposedInput) { dispose(); return; }
        closing = true;
        disposal.postDelayed(verifyClosed, 220L);
    }
    void dispose() {
        disposal.removeCallbacks(verifyClosed);
        closing = false;
        exposedInput = false;
        if (originalEmptyField != null) { originalEmptyField.recycle(); originalEmptyField = null; }
        if (cover != null) {
            try { wm().removeViewImmediate(cover); } catch (RuntimeException ignored) {}
        }
        cover = null; drawn = false; window = -1; owner = ""; region.setEmpty();
    }
}
