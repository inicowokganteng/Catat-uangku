package com.example.ai

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProvider
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.AppCheckToken
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

private const val TAG = "AppCheckInit"

// Firebase App Check contract keys — do not rename.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val APP_CHECK_TOKEN_STORE_PREFIX = "com.google.firebase.appcheck.store."
private const val INJECTED_DEBUG_MARKER_KEY = "catat_uangku_has_injected_debug_token"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val RECAPTCHA_PENDING_PLACEHOLDER = "recaptcha-site-key-pending-publish"
private const val APP_CHECK_REFRESH_TIMEOUT_MS = 15_000L

data class AppCheckRefreshResult(
    val success: Boolean,
    val modeLabel: String,
    val diagnosticError: String? = null,
    val isSideloadedDebugOnDevice: Boolean = false,
)

private enum class AppCheckMode {
    DEBUG,
    RECAPTCHA,
}

private val appCheckConfigLock = Any()

@Volatile
private var activeAppCheckMode: AppCheckMode? = null

@Volatile
private var activeDebugToken: String? = null

@Volatile
private var activeRecaptchaSiteKey: String? = null

@Volatile
private var lastAppCheckDiagnosticError: String? = null

fun isSideloadedDebugBuildOnDevice(): Boolean =
    BuildConfig.DEBUG && !isLikelyEmulator() && activeAppCheckMode != AppCheckMode.DEBUG

fun getAppCheckDiagnosticSummary(): String {
    val mode = activeAppCheckMode?.name ?: "UNINITIALIZED"
    val build = if (BuildConfig.DEBUG) "debug" else "release"
    val env = if (isLikelyEmulator()) "emulator" else "device"
    val detail = lastAppCheckDiagnosticError?.take(220)
    return if (detail.isNullOrBlank()) {
        "mode=$mode, build=$build, env=$env"
    } else {
        "mode=$mode, build=$build, env=$env, detail=$detail"
    }
}

private fun resolveValidRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName,
    )
    if (resId == 0) return null
    val siteKey = context.getString(resId).trim()
    return siteKey.takeIf { it.isNotBlank() && it != RECAPTCHA_PENDING_PLACEHOLDER }
}

internal fun isLikelyEmulator(): Boolean {
    val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
    val model = Build.MODEL.orEmpty().lowercase()
    val hardware = Build.HARDWARE.orEmpty().lowercase()
    val product = Build.PRODUCT.orEmpty().lowercase()
    val brand = Build.BRAND.orEmpty().lowercase()
    val device = Build.DEVICE.orEmpty().lowercase()
    return fingerprint.startsWith("generic") ||
        "emulator" in fingerprint ||
        "sdk_gphone" in fingerprint ||
        "google_sdk" in model ||
        "emulator" in model ||
        "android sdk built for" in model ||
        "goldfish" in hardware ||
        "ranchu" in hardware ||
        "sdk_gphone" in product ||
        "sdk_google" in product ||
        "emulator" in product ||
        "vbox86p" in product ||
        (brand.startsWith("generic") && device.startsWith("generic"))
}

private fun hasActiveInternet(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

private fun hasValidatedInternet(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

private fun clearCachedAppCheckTokenStore(context: Context, persistenceKey: String) {
    val tokenPrefs = context.getSharedPreferences(
        "$APP_CHECK_TOKEN_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE,
    )
    // Synchronous commit() ensures stale JWT cache is evicted before token exchange.
    tokenPrefs.edit().clear().commit()
}

/**
 * Wraps [RecaptchaAppCheckProviderFactory] so the underlying reCAPTCHA Enterprise client is
 * initialized on the main thread when the device has internet connectivity.
 *
 * - If online at startup, initializes immediately on the main thread just like the standard SDK.
 * - If offline at startup, defers initialization until the first online token request so an
 *   offline cold launch never poisons the SDK's process-cached RecaptchaTasksClient task.
 */
private class LazyOnlineRecaptchaAppCheckProviderFactory(
    private val siteKey: String,
) : AppCheckProviderFactory {
    override fun create(firebaseApp: FirebaseApp): AppCheckProvider {
        return LazyOnlineRecaptchaAppCheckProvider(firebaseApp, siteKey)
    }
}

private class LazyOnlineRecaptchaAppCheckProvider(
    private val firebaseApp: FirebaseApp,
    private val siteKey: String,
) : AppCheckProvider {
    private val delegateLock = Any()

    @Volatile
    private var delegateProvider: AppCheckProvider? = null

    init {
        if (hasValidatedInternet(firebaseApp.applicationContext)) {
            resolveDelegateIfOnline()
        } else {
            Log.w(TAG, "Validated internet unavailable at startup; deferring reCAPTCHA App Check initialization until online.")
        }
    }

    private fun createDelegateOnMainThread(): AppCheckProvider {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return RecaptchaAppCheckProviderFactory.getInstance(siteKey).create(firebaseApp)
        }
        var created: AppCheckProvider? = null
        var failure: Throwable? = null
        val latch = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            try {
                created = RecaptchaAppCheckProviderFactory.getInstance(siteKey).create(firebaseApp)
            } catch (t: Throwable) {
                failure = t
            } finally {
                latch.countDown()
            }
        }
        latch.await(5, TimeUnit.SECONDS)
        failure?.let { throw it }
        return created ?: RecaptchaAppCheckProviderFactory.getInstance(siteKey).create(firebaseApp)
    }

    private fun resolveDelegateIfOnline(): AppCheckProvider? {
        delegateProvider?.let { return it }
        if (!hasActiveInternet(firebaseApp.applicationContext)) {
            Log.w(TAG, "Skipping reCAPTCHA App Check initialization while device is offline.")
            return null
        }
        return synchronized(delegateLock) {
            delegateProvider ?: createDelegateOnMainThread().also {
                delegateProvider = it
                Log.d(TAG, "RecaptchaAppCheckProvider initialized while online.")
            }
        }
    }

    override fun getToken(): Task<AppCheckToken> {
        val delegate = resolveDelegateIfOnline()
            ?: return Tasks.forException(
                IOException("Perangkat sedang offline. Sambungkan internet untuk memverifikasi sesi AI."),
            )
        return delegate.getToken()
    }

    override fun getLimitedUseToken(): Task<AppCheckToken> {
        val delegate = resolveDelegateIfOnline()
            ?: return Tasks.forException(
                IOException("Perangkat sedang offline. Sambungkan internet untuk memverifikasi sesi AI."),
            )
        return delegate.getLimitedUseToken()
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    synchronized(appCheckConfigLock) {
        try {
            val appContext = context.applicationContext ?: context
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }

            val firebaseApp = FirebaseApp.getInstance()
            val persistenceKey = firebaseApp.persistenceKey
            val debugPrefs = appContext.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE,
            )

            if (BuildConfig.DEBUG) {
                val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
                val hasInjectedPersistedToken =
                    debugPrefs.getBoolean(INJECTED_DEBUG_MARKER_KEY, false) &&
                        !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrEmpty()

                if (!debugToken.isNullOrEmpty()) {
                    val previousSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)
                    val secretChanged = previousSecret != debugToken
                    // CRITICAL: MUST use synchronous commit() so DebugAppCheckProviderFactory reads it immediately.
                    debugPrefs.edit()
                        .putString(DEBUG_SECRET_KEY, debugToken)
                        .putBoolean(INJECTED_DEBUG_MARKER_KEY, true)
                        .commit()
                    if (secretChanged) {
                        clearCachedAppCheckTokenStore(appContext, persistenceKey)
                    }
                    if (activeAppCheckMode != AppCheckMode.DEBUG || activeDebugToken != debugToken) {
                        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                            DebugAppCheckProviderFactory.getInstance(),
                        )
                        activeAppCheckMode = AppCheckMode.DEBUG
                        activeDebugToken = debugToken
                        activeRecaptchaSiteKey = null
                        lastAppCheckDiagnosticError = null
                        Log.d(TAG, "App Check debug secret configured and DebugAppCheckProviderFactory installed.")
                    }
                } else if (hasInjectedPersistedToken || isLikelyEmulator()) {
                    if (activeAppCheckMode != AppCheckMode.DEBUG) {
                        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                            DebugAppCheckProviderFactory.getInstance(),
                        )
                        activeAppCheckMode = AppCheckMode.DEBUG
                        activeRecaptchaSiteKey = null
                        lastAppCheckDiagnosticError = null
                        Log.d(TAG, "DebugAppCheckProviderFactory installed for emulator/persisted debug session.")
                    }
                } else {
                    // Physical device running a sideloaded debug APK with no injected debug token:
                    // evict any accidental unregistered debug secret and use online-guarded reCAPTCHA attestation.
                    if (debugPrefs.contains(DEBUG_SECRET_KEY) || debugPrefs.contains(INJECTED_DEBUG_MARKER_KEY)) {
                        debugPrefs.edit().clear().commit()
                        clearCachedAppCheckTokenStore(appContext, persistenceKey)
                    }
                    val siteKey = resolveValidRecaptchaSiteKey(appContext)
                    if (siteKey != null) {
                        if (activeAppCheckMode != AppCheckMode.RECAPTCHA || activeRecaptchaSiteKey != siteKey) {
                            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                                LazyOnlineRecaptchaAppCheckProviderFactory(siteKey),
                            )
                            activeAppCheckMode = AppCheckMode.RECAPTCHA
                            activeRecaptchaSiteKey = siteKey
                            activeDebugToken = null
                            lastAppCheckDiagnosticError = null
                            Log.d(TAG, "No injected debug token on physical device; LazyOnlineRecaptchaAppCheckProviderFactory installed.")
                        }
                    } else if (activeAppCheckMode != AppCheckMode.DEBUG) {
                        Log.w(TAG, "No debug token in Intent extra and no valid recaptcha_site_key; falling back to DebugAppCheckProviderFactory.")
                        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                            DebugAppCheckProviderFactory.getInstance(),
                        )
                        activeAppCheckMode = AppCheckMode.DEBUG
                    }
                }
            } else {
                val siteKey = resolveValidRecaptchaSiteKey(appContext)
                if (siteKey != null) {
                    if (activeAppCheckMode != AppCheckMode.RECAPTCHA || activeRecaptchaSiteKey != siteKey) {
                        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                            LazyOnlineRecaptchaAppCheckProviderFactory(siteKey),
                        )
                        activeAppCheckMode = AppCheckMode.RECAPTCHA
                        activeRecaptchaSiteKey = siteKey
                        activeDebugToken = null
                        lastAppCheckDiagnosticError = null
                        Log.d(TAG, "LazyOnlineRecaptchaAppCheckProviderFactory installed for release build.")
                    }
                } else {
                    Log.e(TAG, "recaptcha_site_key string resource not found or invalid in package.")
                }
            }
        } catch (e: Exception) {
            lastAppCheckDiagnosticError = "${e.javaClass.simpleName}: ${e.message}"
            Log.e(TAG, "Failed to initialize Firebase App Check", e)
        }
    }
}

/**
 * Forces a fresh Firebase App Check token exchange after evicting stale cached JWT storage.
 * Records the exact underlying SDK exception if attestation fails so diagnostics remain visible.
 */
suspend fun refreshAppCheckSessionDetailed(
    context: Context,
    forceRefresh: Boolean = true,
): AppCheckRefreshResult {
    val appContext = context.applicationContext ?: context
    return runCatching {
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }
        if (activeAppCheckMode == null) {
            configureAppCheck(appContext, null)
        }
        if (forceRefresh) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            clearCachedAppCheckTokenStore(appContext, persistenceKey)
        }

        val result = withTimeoutOrNull(APP_CHECK_REFRESH_TIMEOUT_MS) {
            suspendCancellableCoroutine<Pair<String?, String?>> { cont ->
                FirebaseAppCheck.getInstance()
                    .getAppCheckToken(/* forceRefresh = */ forceRefresh)
                    .addOnSuccessListener { tokenResult ->
                        if (cont.isActive) {
                            cont.resume(tokenResult.token to null)
                        }
                    }
                    .addOnFailureListener { err ->
                        val detail = "${err.javaClass.simpleName}: ${err.message ?: "unknown"}"
                        Log.w(TAG, "App Check token request (force=$forceRefresh) failed: $detail", err)
                        if (cont.isActive) {
                            cont.resume(null to detail)
                        }
                    }
            }
        } ?: (null to "Timeout ${APP_CHECK_REFRESH_TIMEOUT_MS}ms saat mengambil token App Check")

        val (token, errDetail) = result
        val ok = !token.isNullOrBlank()
        lastAppCheckDiagnosticError = if (ok) null else errDetail
        Log.d(TAG, "App Check session check (force=$forceRefresh): success=$ok, detail=$errDetail")
        AppCheckRefreshResult(
            success = ok,
            modeLabel = activeAppCheckMode?.name ?: "UNINITIALIZED",
            diagnosticError = if (ok) null else errDetail,
            isSideloadedDebugOnDevice = isSideloadedDebugBuildOnDevice(),
        )
    }.getOrElse { err ->
        val detail = "${err.javaClass.simpleName}: ${err.message ?: "unknown"}"
        lastAppCheckDiagnosticError = detail
        Log.e(TAG, "Exception during App Check session check: $detail", err)
        AppCheckRefreshResult(
            success = false,
            modeLabel = activeAppCheckMode?.name ?: "UNINITIALIZED",
            diagnosticError = detail,
            isSideloadedDebugOnDevice = isSideloadedDebugBuildOnDevice(),
        )
    }
}

suspend fun refreshAppCheckSession(context: Context): Boolean =
    refreshAppCheckSessionDetailed(context, forceRefresh = true).success
