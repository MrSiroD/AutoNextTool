package com.donglm.autoSwipe

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd
import java.util.Date

/**
 * Manages loading, caching, expiration, and display of AdMob App Open Ads.
 */
class AppOpenAdManager {

    private var appOpenAd: AppOpenAd? = null
    private var isLoadingAd = false
    var isShowingAd = false
        private set
    private var loadTime: Long = 0L
    private var pendingLoadCallback: ((Boolean) -> Unit)? = null

    fun loadAd(context: Context, onLoadFinished: ((loaded: Boolean) -> Unit)? = null) {
        if (isAdAvailable()) {
            onLoadFinished?.invoke(true)
            return
        }

        if (isLoadingAd) {
            if (onLoadFinished != null) {
                val previous = pendingLoadCallback
                pendingLoadCallback = { loaded ->
                    previous?.invoke(loaded)
                    onLoadFinished(loaded)
                }
            }
            return
        }

        isLoadingAd = true
        pendingLoadCallback = onLoadFinished
        val appContext = context.applicationContext
        val adUnitId = appContext.getString(R.string.admob_app_open_ad_unit_id)
        val request = AdRequest.Builder().build()

        AppOpenAd.load(
            appContext,
            adUnitId,
            request,
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    appOpenAd = ad
                    isLoadingAd = false
                    loadTime = Date().time
                    Log.d(TAG, "AppOpenAd loaded successfully.")
                    val callback = pendingLoadCallback
                    pendingLoadCallback = null
                    callback?.invoke(true)
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    isLoadingAd = false
                    Log.d(TAG, "AppOpenAd failed to load: ${loadAdError.message}")
                    val callback = pendingLoadCallback
                    pendingLoadCallback = null
                    callback?.invoke(false)
                }
            }
        )
    }

    fun clearPendingLoadCallback() {
        pendingLoadCallback = null
    }

    fun isAdAvailable(): Boolean {
        return appOpenAd != null && wasLoadTimeLessThan4HoursAgo()
    }

    private fun wasLoadTimeLessThan4HoursAgo(): Boolean {
        val dateDifference = Date().time - loadTime
        return dateDifference < FOUR_HOURS_IN_MS
    }

    fun showAdIfAvailable(
        activity: Activity,
        onShowAdComplete: () -> Unit = {}
    ) {
        if (isShowingAd) {
            Log.d(TAG, "AppOpenAd is already showing.")
            return
        }

        if (activity.isFinishing || activity.isDestroyed) {
            onShowAdComplete()
            return
        }

        val ad = appOpenAd
        if (ad == null || !wasLoadTimeLessThan4HoursAgo()) {
            Log.d(TAG, "AppOpenAd is not ready yet.")
            appOpenAd = null
            onShowAdComplete()
            loadAd(activity)
            return
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                appOpenAd = null
                isShowingAd = false
                Log.d(TAG, "AppOpenAd dismissed.")
                onShowAdComplete()
                loadAd(activity)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                appOpenAd = null
                isShowingAd = false
                Log.d(TAG, "AppOpenAd failed to show: ${adError.message}")
                onShowAdComplete()
                loadAd(activity)
            }

            override fun onAdShowedFullScreenContent() {
                Log.d(TAG, "AppOpenAd showed.")
            }
        }

        isShowingAd = true
        ad.show(activity)
    }

    companion object {
        private const val TAG = "AppOpenAdManager"
        private const val FOUR_HOURS_IN_MS = 4L * 60L * 60L * 1000L
    }
}
