package com.donglm.autoSwipe

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity

@SuppressLint("CustomSplashScreen")
class SplashActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var hasProceeded = false
    private var startTimeMs = 0L

    private val timeoutRunnable = Runnable {
        proceedWithAdOrNavigate()
    }

    private val minSplashRunnable = Runnable {
        proceedWithAdOrNavigate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        startTimeMs = SystemClock.elapsedRealtime()

        val app = application as? AutoSwipeApplication
        if (app == null) {
            handler.postDelayed({ navigateToMain() }, MIN_SPLASH_MS)
            return
        }

        // Proceed to MainActivity even if ad loading times out or device is offline.
        handler.postDelayed(timeoutRunnable, MAX_WAIT_MS)

        app.loadSplashAd { _ ->
            if (hasProceeded || isFinishing || isDestroyed) return@loadSplashAd
            val elapsed = SystemClock.elapsedRealtime() - startTimeMs
            val remainingMin = MIN_SPLASH_MS - elapsed
            if (remainingMin > 0L) {
                handler.postDelayed(minSplashRunnable, remainingMin)
            } else {
                proceedWithAdOrNavigate()
            }
        }
    }

    private fun proceedWithAdOrNavigate() {
        if (hasProceeded || isFinishing || isDestroyed) return
        hasProceeded = true
        handler.removeCallbacks(timeoutRunnable)
        handler.removeCallbacks(minSplashRunnable)

        val app = application as? AutoSwipeApplication
        if (app != null) {
            app.clearPendingLoadCallback()
            app.showAdIfAvailable(this) {
                navigateToMain()
            }
        } else {
            navigateToMain()
        }
    }

    private fun navigateToMain() {
        if (isFinishing || isDestroyed) return
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        (application as? AutoSwipeApplication)?.clearPendingLoadCallback()
        super.onDestroy()
    }

    companion object {
        private const val MIN_SPLASH_MS = 1500L
        private const val MAX_WAIT_MS = 4500L
    }
}
