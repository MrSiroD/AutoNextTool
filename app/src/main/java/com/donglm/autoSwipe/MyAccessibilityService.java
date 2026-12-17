package com.donglm.autoSwipe;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Insets;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.accessibility.AccessibilityEvent;

public class MyAccessibilityService extends AccessibilityService {

    private static final String TAG = "MyAccessibilityService";
    private static final long SWIPE_DURATION_MS = 260L;
    private static final long RETRY_DELAY_MS = 250L;
    private static final int MAX_SWIPE_RETRIES = 1;

    public static MyAccessibilityService instance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean isSwipeInProgress = false;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        isSwipeInProgress = false;
        mainHandler.removeCallbacksAndMessages(null);
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        isSwipeInProgress = false;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Not used
    }

    @Override
    public void onInterrupt() {
        isSwipeInProgress = false;
    }

    public void performSwipe() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            performSwipeInternal(0);
        } else {
            mainHandler.post(() -> performSwipeInternal(0));
        }
    }

    private void performSwipeInternal(final int retryCount) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return;
        }
        if (isSwipeInProgress) {
            Log.d(TAG, "Swipe skipped because another swipe is already in progress.");
            return;
        }

        RectF safeArea = getSafeDisplayBounds();
        float safeWidth = safeArea.width();
        float safeHeight = safeArea.height();
        float centerX = safeArea.left + safeWidth * 0.5f;
        float centerY = safeArea.top + safeHeight * 0.5f;

        SharedPreferences sharedPref = getSharedPreferences("MyApp", Context.MODE_PRIVATE);
        int direction = sharedPref.getInt("swipe_direction", 0);

        Path swipePath = new Path();
        if (direction == 1) {
            // Swipe Down: keep start well below status bar/top tabs
            swipePath.moveTo(centerX, safeArea.top + safeHeight * 0.28f);
            swipePath.lineTo(centerX, safeArea.top + safeHeight * 0.75f);
        } else if (direction == 2) {
            // Swipe Left
            swipePath.moveTo(safeArea.left + safeWidth * 0.80f, centerY);
            swipePath.lineTo(safeArea.left + safeWidth * 0.20f, centerY);
        } else if (direction == 3) {
            // Swipe Right
            swipePath.moveTo(safeArea.left + safeWidth * 0.20f, centerY);
            swipePath.lineTo(safeArea.left + safeWidth * 0.80f, centerY);
        } else {
            // Swipe Up: keep start above bottom controls/captions
            swipePath.moveTo(centerX, safeArea.top + safeHeight * 0.72f);
            swipePath.lineTo(centerX, safeArea.top + safeHeight * 0.25f);
        }

        GestureDescription.Builder gestureBuilder = new GestureDescription.Builder();
        gestureBuilder.addStroke(new GestureDescription.StrokeDescription(swipePath, 0, SWIPE_DURATION_MS));

        isSwipeInProgress = true;
        boolean dispatched = dispatchGesture(gestureBuilder.build(), new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                isSwipeInProgress = false;
                super.onCompleted(gestureDescription);
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                isSwipeInProgress = false;
                super.onCancelled(gestureDescription);
                Log.d(TAG, "Swipe gesture cancelled (retryCount=" + retryCount + ")");
                scheduleSwipeRetryIfAllowed(retryCount);
            }
        }, mainHandler);

        if (!dispatched) {
            isSwipeInProgress = false;
            Log.d(TAG, "dispatchGesture returned false (retryCount=" + retryCount + ")");
            scheduleSwipeRetryIfAllowed(retryCount);
        }
    }

    private void scheduleSwipeRetryIfAllowed(int retryCount) {
        if (retryCount < MAX_SWIPE_RETRIES && instance != null) {
            mainHandler.postDelayed(() -> performSwipeInternal(retryCount + 1), RETRY_DELAY_MS);
        }
    }

    public void performDoubleClick() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return;
        }
        RectF safeArea = getSafeDisplayBounds();
        float centerX = safeArea.left + safeArea.width() * 0.5f;
        float centerY = safeArea.top + safeArea.height() * 0.5f;

        Path clickPath = new Path();
        clickPath.moveTo(centerX, centerY);

        GestureDescription.Builder gestureBuilder = new GestureDescription.Builder();
        GestureDescription.StrokeDescription stroke1 = new GestureDescription.StrokeDescription(clickPath, 0, 50);
        GestureDescription.StrokeDescription stroke2 = new GestureDescription.StrokeDescription(clickPath, 100, 50);
        gestureBuilder.addStroke(stroke1);
        gestureBuilder.addStroke(stroke2);

        dispatchGesture(gestureBuilder.build(), null, mainHandler);
    }

    private RectF getSafeDisplayBounds() {
        try {
            DisplayManager displayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
            Display defaultDisplay = displayManager != null ? displayManager.getDisplay(Display.DEFAULT_DISPLAY) : null;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && defaultDisplay != null) {
                Context windowContext = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        ? createWindowContext(defaultDisplay, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null)
                        : createDisplayContext(defaultDisplay).createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null);

                WindowManager windowManager = windowContext.getSystemService(WindowManager.class);
                if (windowManager != null) {
                    WindowMetrics metrics = windowManager.getMaximumWindowMetrics();
                    Rect bounds = metrics.getBounds();
                    Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()
                    );
                    float left = insets.left;
                    float top = insets.top;
                    float right = Math.max(left + 1f, bounds.width() - insets.right);
                    float bottom = Math.max(top + 1f, bounds.height() - insets.bottom);
                    return new RectF(left, top, right, bottom);
                }
            }

            if (defaultDisplay != null) {
                DisplayMetrics realMetrics = new DisplayMetrics();
                defaultDisplay.getRealMetrics(realMetrics);
                return new RectF(0f, 0f, realMetrics.widthPixels, realMetrics.heightPixels);
            }
        } catch (Exception e) {
            Log.w(TAG, "Falling back to system DisplayMetrics", e);
        }

        DisplayMetrics fallbackMetrics = Resources.getSystem().getDisplayMetrics();
        return new RectF(0f, 0f, fallbackMetrics.widthPixels, fallbackMetrics.heightPixels);
    }
}
