package com.cardify.app

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AnticipateInterpolator
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.navigation.compose.rememberNavController
import com.cardify.app.data.local.LocaleHelper
import com.cardify.app.data.local.SecurityHelper
import com.cardify.app.data.local.ThemeHelper
import com.cardify.app.ui.navigation.CardifyNavHost
import com.cardify.app.ui.security.BiometricAuthLockScreen
import com.cardify.app.ui.theme.CardifyTheme
import com.cardify.app.ui.theme.LocalWindowSizeInfo
import com.cardify.app.ui.theme.rememberWindowSizeInfo

class MainActivity : FragmentActivity() {

    private var lastPauseTimestamp: Long = 0L
    private val isAppLocked = mutableStateOf(false)
    private val pendingDeepLinkUri = mutableStateOf<android.net.Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        updateOrientationPolicy(resources.configuration)
        enableEdgeToEdge()

        pendingDeepLinkUri.value = intent?.data

        // Only run custom exit animation on initial cold start (never on Activity recreation/wallpaper change)
        if (savedInstanceState == null) {
            splashScreen.setOnExitAnimationListener { splashScreenViewProvider ->
                try {
                    val iconView = splashScreenViewProvider.iconView
                    val splashView = splashScreenViewProvider.view

                    if (iconView != null && splashView != null) {
                        val scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 0.35f, 0f)
                        val scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 0.35f, 0f)
                        val iconAlpha = PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0f)

                        val iconAnimator = ObjectAnimator.ofPropertyValuesHolder(iconView, scaleX, scaleY, iconAlpha).apply {
                            interpolator = AnticipateInterpolator(1.6f)
                            duration = 360L
                        }

                        val bgAlpha = ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f).apply {
                            interpolator = AccelerateDecelerateInterpolator()
                            duration = 360L
                        }

                        AnimatorSet().apply {
                            playTogether(iconAnimator, bgAlpha)
                            doOnEnd {
                                try {
                                    splashScreenViewProvider.remove()
                                } catch (_: Throwable) { }
                            }
                            start()
                        }
                    } else {
                        splashScreenViewProvider.remove()
                    }
                } catch (_: Throwable) {
                    try {
                        splashScreenViewProvider.remove()
                    } catch (_: Throwable) { }
                }
            }
        }

        val app = application as CardifyApp

        // Lock app on cold start if biometric protection is enabled
        if (SecurityHelper.isBiometricEnabled.value) {
            isAppLocked.value = true
        }

        setContent {
            val themeMode by ThemeHelper.themeMode.collectAsState()
            val isDynamicColor by ThemeHelper.isDynamicColorEnabled.collectAsState()
            val isFlagSecure by SecurityHelper.isFlagSecureEnabled.collectAsState()
            val isBiometricEnabled by SecurityHelper.isBiometricEnabled.collectAsState()

            // Dynamic FLAG_SECURE window protection
            DisposableEffect(isFlagSecure) {
                if (isFlagSecure) {
                    window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose { }
            }

            val windowSizeInfo = rememberWindowSizeInfo()

            CompositionLocalProvider(
                LocalWindowSizeInfo provides windowSizeInfo
            ) {
                CardifyTheme(
                    themeMode = themeMode,
                    dynamicColor = isDynamicColor
                ) {
                    val navController = rememberNavController()
                    val deepLinkUri by pendingDeepLinkUri

                    LaunchedEffect(deepLinkUri) {
                        deepLinkUri?.let { uri ->
                            val cards = com.cardify.app.domain.util.CardDeepLinkHelper.parseDeepLinkCards(uri)
                            if (cards.size > 1) {
                                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    app.cardRepository.batchImportCards(cards)
                                }
                                val message = when {
                                    result.duplicateCount > 0 && result.importedCount > 0 ->
                                        getString(R.string.import_result_with_duplicates, result.importedCount, result.duplicateCount)
                                    result.duplicateCount > 0 && result.importedCount == 0 ->
                                        getString(R.string.import_all_duplicates, result.duplicateCount)
                                    else ->
                                        getString(R.string.import_success_toast, result.importedCount)
                                }
                                android.widget.Toast.makeText(this@MainActivity, message, android.widget.Toast.LENGTH_SHORT).show()
                            } else if (cards.size == 1) {
                                val payload = cards.first()
                                val duplicate = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    app.cardRepository.findDuplicate(payload.title, payload.barcodeValue)
                                }
                                if (duplicate != null) {
                                    val message = getString(R.string.duplicate_card_warning, payload.title.ifBlank { getString(R.string.card_preview_title) })
                                    android.widget.Toast.makeText(this@MainActivity, message, android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    navController.navigate(
                                        com.cardify.app.ui.navigation.NavRoute.AddCard.createRoute(
                                            barcodeValue = payload.barcodeValue,
                                            formatName = payload.barcodeFormat,
                                            title = payload.title,
                                            colorHex = payload.colorHex,
                                            notes = payload.notes,
                                            categoryName = payload.categoryName
                                        )
                                    ) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                            pendingDeepLinkUri.value = null
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        CardifyNavHost(
                            navController = navController,
                            cardRepository = app.cardRepository,
                            categoryRepository = app.categoryRepository,
                            backupRepository = app.backupRepository
                        )

                        if (isBiometricEnabled) {
                            BiometricAuthLockScreen(
                                isLocked = isAppLocked.value,
                                onUnlockSuccess = { isAppLocked.value = false }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLinkUri.value = intent.data
    }

    override fun onPause() {
        super.onPause()
        lastPauseTimestamp = System.currentTimeMillis()
    }

    override fun onResume() {
        super.onResume()
        LocaleHelper.updateFromSystem(this)
        if (SecurityHelper.isBiometricEnabled.value && lastPauseTimestamp > 0L) {
            val elapsedSeconds = (System.currentTimeMillis() - lastPauseTimestamp) / 1000L
            val timeoutSeconds = SecurityHelper.lockTimeoutSeconds.value
            if (elapsedSeconds >= timeoutSeconds) {
                isAppLocked.value = true
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateOrientationPolicy(newConfig)
    }

    private fun updateOrientationPolicy(configuration: Configuration) {
        val isTabletOrFoldable = isTabletOrFoldableDevice(configuration)
        val targetOrientation = if (isTabletOrFoldable) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        if (requestedOrientation != targetOrientation) {
            requestedOrientation = targetOrientation
        }
    }

    private fun isTabletOrFoldableDevice(configuration: Configuration): Boolean {
        // Standard Android threshold for tablets & large displays (sw600dp)
        if (configuration.smallestScreenWidthDp >= 600) {
            return true
        }
        val minDim = minOf(configuration.screenWidthDp, configuration.screenHeightDp)
        val maxDim = maxOf(configuration.screenWidthDp, configuration.screenHeightDp)
        val aspectRatio = if (minDim > 0) maxDim.toFloat() / minDim.toFloat() else 2f

        val hasHinge = try {
            packageManager.hasSystemFeature("android.hardware.sensor.hinge_angle")
        } catch (_: Throwable) {
            false
        }

        // Foldable inner display heuristic (hinge sensor + wide display or square-ish aspect ratio)
        if (hasHinge && minDim >= 500) {
            return true
        }

        return minDim >= 520 && aspectRatio < 1.45f
    }
}

