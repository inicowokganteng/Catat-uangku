package com.example.ai

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID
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

// App-owned preferences (separate from the Firebase SDK stores).
private const val APP_PREFS = "catat_uangku_appcheck_prefs"
private const val PREF_DEVICE_MODE = "device_mode" // "debug_token" (default) | "recaptcha"
private const val DEVICE_MODE_DEBUG_TOKEN = "debug_token"
private const val DEVICE_MODE_RECAPTCHA = "recaptcha"

// Network & cooldown tuning.
private const val VALIDATED_NETWORK_WAIT_MS = 8_000L
private const val NETWORK_POLL_INTERVAL_MS = 500L
private const val FORCE_REFRESH_MIN_COOLDOWN_MS = 30_000L
private const val FORCE_REFRESH_MAX_COOLDOWN_MS = 5 * 60_000L

data class AppCheckRefreshResult(
    val success: Boolean,
    val modeLabel: String,
    val diagnosticError: String? = null,
    val isSideloadedDebugOnDevice: Boolean = false,
)

private enum class AppCheckMode {
    /** Debug provider with a token injected by AI Studio (emulator preview). */
    DEBUG,

    /** Debug provider with a stable per-install token that the owner registers in Firebase Console. */
    PERSONAL_DEBUG,
    RECAPTCHA,
}

private val appCheckConfigLock = Any()
private val refreshMutex = Mutex()

@Volatile
private var activeAppCheckMode: AppCheckMode? = null

@Volatile
private var activeDebugToken: String? = null

@Volatile
private var activeRecaptchaSiteKey: String? = null

@Volatile
private var lastAppCheckDiagnosticError: String? = null

@Volatile
private var lastForceRefreshFailureAt: Long = 0L

@Volatile
private var consecutiveForceRefreshFailures: Int = 0

fun isSideloadedDebugBuildOnDevice(): Boolean =
    BuildConfig.DEBUG && !isLikelyEmulator() && activeAppCheckMode == AppCheckMode.RECAPTCHA

/** True when this install authenticates with a personal debug token that must be registered in Firebase Console. */
fun isPersonalDebugTokenMode(): Boolean = activeAppCheckMode == AppCheckMode.PERSONAL_DEBUG

/** Whether the "personal debug token" option is available at all (debug APK on a physical phone). */
fun isPersonalDebugTokenSupported(): Boolean = BuildConfig.DEBUG && !isLikelyEmulator()

/** Returns the debug token currently used by this install (only for debug builds), or null. */
fun getActiveDebugToken(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    return runCatching {
        val appContext = context.applicationContext ?: context
        if (FirebaseApp.getApps(appContext).isEmpty()) return null
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        appContext.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
            .getString(DEBUG_SECRET_KEY, null)
    }.getOrNull()
}

/**
 * Switches a debug APK on a physical phone between the personal debug token provider (recommended)
 * and the legacy reCAPTCHA Enterprise provider. No-op on release builds.
 */
fun setPersonalDebugTokenEnabled(context: Context, enabled: Boolean) {
    if (!BuildConfig.DEBUG) return
    val appContext = context.applicationContext ?: context
    appContext.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE).edit()
        .putString(PREF_DEVICE_MODE, if (enabled) DEVICE_MODE_DEBUG_TOKEN else DEVICE_MODE_RECAPTCHA)
        .commit()
    resetForceRefreshCooldown()
    configureAppCheck(appContext, null)
}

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

/** Waits (briefly) until Android reports a validated internet connection. */
private suspend fun awaitValidatedInternet(context: Context, maxWaitMs: Long = VALIDATED_NETWORK_WAIT_MS): Boolean {
    if (hasValidatedInternet(context)) return true
    val deadline = SystemClock.elapsedRealtime() + maxWaitMs
    while (SystemClock.elapsedRealtime() < deadline) {
        delay(NETWORK_POLL_INTERVAL_MS)
        if (hasValidatedInternet(context)) return true
    }
    // Some networks never report VALIDATED (captive/strict DNS); fall back to basic connectivity.
    return hasActiveInternet(context)
}

private fun clearCachedAppCheckTokenStore(context: Context, persistenceKey: String) {
    val tokenPrefs = context.getSharedPreferences(
        "$APP_CHECK_TOKEN_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE,
    )
    // Synchronous commit() ensures stale JWT cache is evicted before token exchange.
    tokenPrefs.edit().clear().commit()
}

private fun resetForceRefreshCooldown() {
    lastForceRefreshFailureAt = 0L
    consecutiveForceRefreshFailures = 0
}

private fun currentForceRefreshCooldownMs(): Long {
    val failures = consecutiveForceRefreshFailures
    if (failures <= 0) return 0L
    val shift = (failures - 1).coerceAtMost(4)
    return (FORCE_REFRESH_MIN_COOLDOWN_MS shl shift).coerceAtMost(FORCE_REFRESH_MAX_COOLDOWN_MS)
}

/** Remaining time (ms) before another forced token exchange is allowed; 0 if allowed now. */
fun appCheckForceRefreshCooldownRemainingMs(): Long {
    val cooldown = currentForceRefreshCooldownMs()
    if (cooldown == 0L) return 0L
    val elapsed = SystemClock.elapsedRealtime() - lastForceRefreshFailureAt
    return (cooldown - elapsed).coerceAtLeast(0L)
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

private fun installDebugProvider(mode: AppCheckMode, token: String?) {
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    activeAppCheckMode = mode
    activeDebugToken = token
    activeRecaptchaSiteKey = null
    lastAppCheckDiagnosticError = null
    resetForceRefreshCooldown()
}

private fun installRecaptchaProvider(siteKey: String) {
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(LazyOnlineRecaptchaAppCheckProviderFactory(siteKey))
    activeAppCheckMode = AppCheckMode.RECAPTCHA
    activeRecaptchaSiteKey = siteKey
    activeDebugToken = null
    lastAppCheckDiagnosticError = null
    resetForceRefreshCooldown()
}

/**
 * Makes sure a stable debug secret exists for this install and returns it.
 * Priority: build-time token (APPCHECK_DEBUG_TOKEN) > previously persisted secret > new random UUID.
 */
private fun ensurePersonalDebugSecret(
    appContext: Context,
    debugPrefs: android.content.SharedPreferences,
    persistenceKey: String,
): String {
    val buildTimeToken = BuildConfig.APPCHECK_DEBUG_TOKEN.trim()
    val existing = debugPrefs.getString(DEBUG_SECRET_KEY, null)?.trim()
    val desired = when {
        buildTimeToken.isNotEmpty() -> buildTimeToken
        !existing.isNullOrEmpty() -> existing
        else -> UUID.randomUUID().toString()
    }
    if (existing != desired || debugPrefs.getBoolean(INJECTED_DEBUG_MARKER_KEY, false)) {
        // CRITICAL: synchronous commit() so DebugAppCheckProviderFactory reads it immediately.
        debugPrefs.edit()
            .putString(DEBUG_SECRET_KEY, desired)
            .remove(INJECTED_DEBUG_MARKER_KEY)
            .commit()
        clearCachedAppCheckTokenStore(appContext, persistenceKey)
    }
    return desired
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
                val injectedToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
                val hasInjectedPersistedToken =
                    debugPrefs.getBoolean(INJECTED_DEBUG_MARKER_KEY, false) &&
                        !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrEmpty()
                val deviceMode = appContext.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
                    .getString(PREF_DEVICE_MODE, DEVICE_MODE_DEBUG_TOKEN)

                when {
                    // 1) AI Studio emulator preview injects a registered debug token via Intent extra.
                    !injectedToken.isNullOrEmpty() -> {
                        val previousSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)
                        debugPrefs.edit()
                            .putString(DEBUG_SECRET_KEY, injectedToken)
                            .putBoolean(INJECTED_DEBUG_MARKER_KEY, true)
                            .commit()
                        if (previousSecret != injectedToken) {
                            clearCachedAppCheckTokenStore(appContext, persistenceKey)
                        }
                        if (activeAppCheckMode != AppCheckMode.DEBUG || activeDebugToken != injectedToken) {
                            installDebugProvider(AppCheckMode.DEBUG, injectedToken)
                            Log.d(TAG, "Injected App Check debug token configured (AI Studio preview).")
                        }
                    }

                    // 2) Emulator, or a persisted AI Studio-injected token.
                    isLikelyEmulator() || hasInjectedPersistedToken -> {
                        if (activeAppCheckMode != AppCheckMode.DEBUG) {
                            installDebugProvider(AppCheckMode.DEBUG, debugPrefs.getString(DEBUG_SECRET_KEY, null))
                            Log.d(TAG, "DebugAppCheckProviderFactory installed for emulator/persisted debug session.")
                        }
                    }

                    // 3) Debug APK on a physical phone (default): personal debug token.
                    //    reCAPTCHA Enterprise rejects debuggable sideloaded APKs, which made the
                    //    SDK send a placeholder token -> "Firebase App Check token is invalid".
                    deviceMode != DEVICE_MODE_RECAPTCHA -> {
                        val secret = ensurePersonalDebugSecret(appContext, debugPrefs, persistenceKey)
                        if (activeAppCheckMode != AppCheckMode.PERSONAL_DEBUG || activeDebugToken != secret) {
                            installDebugProvider(AppCheckMode.PERSONAL_DEBUG, secret)
                            Log.i(TAG, "Personal App Check debug token active. Register it in Firebase Console > App Check > Manage debug tokens: $secret")
                        }
                    }

                    // 4) User explicitly opted into reCAPTCHA on a debug APK.
                    else -> {
                        val siteKey = resolveValidRecaptchaSiteKey(appContext)
                        if (siteKey != null) {
                            if (activeAppCheckMode != AppCheckMode.RECAPTCHA || activeRecaptchaSiteKey != siteKey) {
                                clearCachedAppCheckTokenStore(appContext, persistenceKey)
                                installRecaptchaProvider(siteKey)
                                Log.d(TAG, "reCAPTCHA provider installed on debug APK by user choice.")
                            }
                        } else {
                            val secret = ensurePersonalDebugSecret(appContext, debugPrefs, persistenceKey)
                            installDebugProvider(AppCheckMode.PERSONAL_DEBUG, secret)
                            Log.w(TAG, "No valid recaptcha_site_key; using personal debug token instead.")
                        }
                    }
                }
            } else {
                val siteKey = resolveValidRecaptchaSiteKey(appContext)
                if (siteKey != null) {
                    if (activeAppCheckMode != AppCheckMode.RECAPTCHA || activeRecaptchaSiteKey != siteKey) {
                        installRecaptchaProvider(siteKey)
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

private suspend fun requestAppCheckToken(forceRefresh: Boolean): Pair<String?, String?> =
    withTimeoutOrNull(APP_CHECK_REFRESH_TIMEOUT_MS) {
        suspendCancellableCoroutine<Pair<String?, String?>> { cont ->
            FirebaseAppCheck.getInstance()
                .getAppCheckToken(/* forceRefresh = */ forceRefresh)
                .addOnSuccessListener { tokenResult ->
                    if (cont.isActive) cont.resume(tokenResult.token to null)
                }
                .addOnFailureListener { err ->
                    val detail = "${err.javaClass.simpleName}: ${err.message ?: "unknown"}"
                    Log.w(TAG, "App Check token request (force=$forceRefresh) failed: $detail", err)
                    if (cont.isActive) cont.resume(null to detail)
                }
        }
    } ?: (null to "Timeout ${APP_CHECK_REFRESH_TIMEOUT_MS}ms saat mengambil token App Check")

/**
 * Obtains an App Check token, optionally forcing a new exchange.
 *
 * Guards against the failure modes that caused "Too many attempts" lockouts:
 * - single-flight: concurrent callers share one exchange (Mutex),
 * - waits for a validated internet connection first,
 * - after a failed forced exchange, further forced exchanges are throttled with exponential
 *   cooldown (30s → 5 min); during cooldown the cached token is used instead.
 */
suspend fun refreshAppCheckSessionDetailed(
    context: Context,
    forceRefresh: Boolean = true,
): AppCheckRefreshResult {
    val appContext = context.applicationContext ?: context
    return refreshMutex.withLock {
        runCatching {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            if (activeAppCheckMode == null) {
                configureAppCheck(appContext, null)
            }

            if (!awaitValidatedInternet(appContext)) {
                val detail = "Tidak ada koneksi internet yang tervalidasi."
                lastAppCheckDiagnosticError = detail
                return@runCatching AppCheckRefreshResult(
                    success = false,
                    modeLabel = activeAppCheckMode?.name ?: "UNINITIALIZED",
                    diagnosticError = detail,
                    isSideloadedDebugOnDevice = isSideloadedDebugBuildOnDevice(),
                )
            }

            val cooldownLeft = appCheckForceRefreshCooldownRemainingMs()
            val effectiveForce = forceRefresh && cooldownLeft == 0L
            if (forceRefresh && !effectiveForce) {
                Log.w(TAG, "Forced App Check refresh throttled (${cooldownLeft}ms cooldown left); using cached token.")
            }

            val (token, errDetail) = requestAppCheckToken(effectiveForce)
            val ok = !token.isNullOrBlank()
            if (effectiveForce) {
                if (ok) {
                    resetForceRefreshCooldown()
                } else {
                    consecutiveForceRefreshFailures += 1
                    lastForceRefreshFailureAt = SystemClock.elapsedRealtime()
                }
            }
            val detail = when {
                ok -> null
                forceRefresh && !effectiveForce ->
                    "${errDetail ?: "Token tidak tersedia"} (jeda pengaman ${cooldownLeft / 1000} dtk sebelum verifikasi ulang)"
                else -> errDetail
            }
            lastAppCheckDiagnosticError = detail
            Log.d(TAG, "App Check session check (force=$effectiveForce): success=$ok, detail=$detail")
            AppCheckRefreshResult(
                success = ok,
                modeLabel = activeAppCheckMode?.name ?: "UNINITIALIZED",
                diagnosticError = detail,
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
}

suspend fun refreshAppCheckSession(context: Context): Boolean =
    refreshAppCheckSessionDetailed(context, forceRefresh = true).success
