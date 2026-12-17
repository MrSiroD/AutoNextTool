package com.donglm.autoSwipe

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.android.gms.ads.AdActivity
import com.google.android.gms.ads.MobileAds

/**
 * Application entry point that initializes Google Mobile Ads and shows
 * App Open Ads when the app returns to the foreground.
 */
class AutoSwipeApplication :
    Application(),
    Application.ActivityLifecycleCallbacks,
    DefaultLifecycleObserver {

    private lateinit var appOpenAdManager: AppOpenAdManager
    private var currentActivity: Activity? = null
    private var pendingForegroundAd = false
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super<Application>.onCreate()
        registerActivityLifecycleCallbacks(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        appOpenAdManager = AppOpenAdManager()

        Thread {
            MobileAds.initialize(this) {
                mainHandler.post {
                    appOpenAdManager.loadAd(this@AutoSwipeApplication)
                }
            }
        }.start()
    }

    override fun onStart(owner: LifecycleOwner) {
        super.onStart(owner)
        val activity = currentActivity
        if (activity == null) {
            pendingForegroundAd = true
            return
        }
        if (activity is SplashActivity || activity is AdActivity) {
            return
        }
        appOpenAdManager.showAdIfAvailable(activity)
    }

    fun loadSplashAd(onLoadFinished: (loaded: Boolean) -> Unit) {
        appOpenAdManager.loadAd(this, onLoadFinished)
    }

    fun showAdIfAvailable(activity: Activity, onShowAdComplete: () -> Unit) {
        appOpenAdManager.showAdIfAvailable(activity, onShowAdComplete)
    }

    fun clearPendingLoadCallback() {
        appOpenAdManager.clearPendingLoadCallback()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        if (!appOpenAdManager.isShowingAd && activity !is AdActivity) {
            currentActivity = activity
        }
    }

    override fun onActivityResumed(activity: Activity) {
        if (!appOpenAdManager.isShowingAd && activity !is AdActivity) {
            currentActivity = activity
            if (pendingForegroundAd) {
                pendingForegroundAd = false
                if (activity !is SplashActivity) {
                    appOpenAdManager.showAdIfAvailable(activity)
                }
            }
        }
    }

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivityStopped(activity: Activity) {
        if (currentActivity == activity && !appOpenAdManager.isShowingAd) {
            currentActivity = null
        }
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {
        if (currentActivity == activity) {
            currentActivity = null
        }
    }
}
