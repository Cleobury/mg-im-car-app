package dev.mgwidget

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts secrets with an AES-GCM key that never leaves the Android Keystore. */
private object SecretBox {
    private const val ALIAS = "mgwidget_secret"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    fun decrypt(blob: String): String? = runCatching {
        val bytes = Base64.decode(blob, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        String(c.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    }.getOrNull()
}

class Store(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mgwidget", Context.MODE_PRIVATE)

    var email: String?
        get() = prefs.getString("email", null)
        set(v) = prefs.edit().putString("email", v).apply()

    var password: String?
        get() = prefs.getString("password", null)?.let { SecretBox.decrypt(it) }
        set(v) = prefs.edit().putString("password", v?.let { SecretBox.encrypt(it) }).apply()

    var token: String?
        get() = prefs.getString("token", null)?.let { SecretBox.decrypt(it) }
        set(v) = prefs.edit().putString("token", v?.let { SecretBox.encrypt(it) }).apply()

    var tokenExpiry: Long
        get() = prefs.getLong("tokenExpiry", 0L)
        set(v) = prefs.edit().putLong("tokenExpiry", v).apply()

    var regionKey: String?
        get() = prefs.getString("region", null)
        set(v) = prefs.edit().putString("region", v).apply()

    var vin: String?
        get() = prefs.getString("vin", null)
        set(v) = prefs.edit().putString("vin", v).apply()

    /** The number plate, kept per car. */
    var registration: String?
        get() = prefs.getString("registration-$vin", null)
        set(v) = prefs.edit().putString("registration-$vin", v).apply()

    /** Usable battery size for the efficiency sums. Default: the UK IM6 (100 kWh pack, 96.5 usable). */
    var batteryKwh: Double
        get() = prefs.getFloat("batteryKwh", 96.5f).toDouble()
        set(v) = prefs.edit().putFloat("batteryKwh", v.toFloat()).apply()

    var vehicleName: String?
        get() = prefs.getString("vehicleName", null)
        set(v) = prefs.edit().putString("vehicleName", v).apply()

    var confirmUnlock: Boolean
        get() = prefs.getBoolean("confirmUnlock", true)
        set(v) = prefs.edit().putBoolean("confirmUnlock", v).apply()

    val statusText: String get() = prefs.getString("status", null) ?: "Tap the status line to refresh"
    val statusTime: Long get() = prefs.getLong("statusTime", 0L)

    fun setStatus(text: String) {
        prefs.edit().putString("status", text).putLong("statusTime", System.currentTimeMillis()).apply()
    }

    // Last raw replies from the car, kept so screens and the widget can show data without a fetch.
    var lastStatusJson: String?
        get() = prefs.getString("lastStatusJson", null)
        set(v) = prefs.edit().putString("lastStatusJson", v).apply()

    var lastChargeJson: String?
        get() = prefs.getString("lastChargeJson", null)
        set(v) = prefs.edit().putString("lastChargeJson", v)
            .putLong("chargeFetchedMillis", if (v != null) System.currentTimeMillis() else 0L).apply()

    /** When the app last fetched data (local clock), separate from the car's own statusTime. */
    var lastFetchMillis: Long
        get() = prefs.getLong("lastFetchMillis", 0L)
        set(v) = prefs.edit().putLong("lastFetchMillis", v).apply()

    var darkTheme: String
        get() = prefs.getString("darkTheme", "dark") ?: "dark"
        set(v) = prefs.edit().putString("darkTheme", v).apply()

    var climateScheme: ClimateScheme
        get() = runCatching { ClimateScheme.valueOf(prefs.getString("climateScheme", null) ?: "STANDARD") }
            .getOrDefault(ClimateScheme.STANDARD)
        set(v) = prefs.edit().putString("climateScheme", v.name).apply()

    /** Airflow (param 19) for A/C start with the standard scheme: 1 low, 2 medium, 3 high. */
    var airflow: Int
        get() = prefs.getInt("airflow", 2).coerceIn(1, 3)
        set(v) = prefs.edit().putInt("airflow", v.coerceIn(1, 3)).apply()

    /** Temperature (°C) for the next A/C start, shared by Home and Climate. */
    var climateTemp: Int
        get() = prefs.getInt("climateTemp", 21).coerceIn(16, 28)
        set(v) = prefs.edit().putInt("climateTemp", v.coerceIn(16, 28)).apply()

    /**
     * Last state the app commanded per control (e.g. "climate.fan" = 1, "seat.frontRight" = 2), shown as
     * "last sent" where the car doesn't report the state itself.
     */
    var lastSentJson: String
        get() = prefs.getString("lastSent", null) ?: "{}"
        set(v) = prefs.edit().putString("lastSent", v).apply()

    /** App opened by the "Digital key" buttons; null = MG i-SMART ([DigitalKey.DEFAULT_PACKAGE]). */
    var keyAppPackage: String?
        get() = prefs.getString("keyAppPackage", null)
        set(v) = prefs.edit().putString("keyAppPackage", v).apply()

    /** Show distances in miles (default) or kilometres. */
    var distanceMiles: Boolean
        get() = prefs.getBoolean("distanceMiles", true)
        set(v) = prefs.edit().putBoolean("distanceMiles", v).apply()

    /** Background refresh interval in minutes (0 = off). WorkManager's minimum is 15. */
    var refreshMinutes: Int
        get() = prefs.getInt("refreshMinutes", 30)
        set(v) = prefs.edit().putInt("refreshMinutes", v).apply()

    /** Background refresh asks the car itself (wakes it) instead of reading SAIC's cached status. */
    var refreshWakesCar: Boolean
        get() = prefs.getBoolean("refreshWakesCar", false)
        set(v) = prefs.edit().putBoolean("refreshWakesCar", v).apply()

    /**
     * Charge port state from the last successful lock/unlock command (null = none sent).
     * Used only when the car doesn't report the cable lock itself, as some MG models don't.
     */
    var commandedPortLocked: Boolean?
        get() = when (prefs.getInt("commandedPortLocked", -1)) { 1 -> true; 0 -> false; else -> null }
        set(v) = prefs.edit().putInt("commandedPortLocked", when (v) { true -> 1; false -> 0; null -> -1 }).apply()

    /** When the charging reply ([lastChargeJson]) was fetched (local clock); 0 = unknown. */
    val chargeFetchedMillis: Long get() = prefs.getLong("chargeFetchedMillis", 0L)

    /** When a background refresh last started (local clock), whether or not it worked. */
    var lastBackgroundMillis: Long
        get() = prefs.getLong("lastBackgroundMillis", 0L)
        set(v) = prefs.edit().putLong("lastBackgroundMillis", v).apply()

    /** Calls [listener] on the main thread after any change. Keep a strong reference to it: prefs only hold a weak one. */
    fun observe(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun stopObserving(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    /** "13:02 · updated, car last reported 12:47": the last background refresh, shown in Settings. */
    var lastBackgroundRun: String?
        get() = prefs.getString("lastBackgroundRun", null)
        set(v) = prefs.edit().putString("lastBackgroundRun", v).apply()

    fun snapshot(): CarSnapshot {
        val status = lastStatusJson?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
        val charge = lastChargeJson?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
        // The status reply carries the car's own report time; the charging reply doesn't, so it's
        // dated by when it was fetched. Whichever is newer supplies battery % and range.
        val statusAt = status?.optLong("statusTime", 0L)?.takeIf { it > 0 }?.times(1000) ?: 0L
        val preferStatus = charge == null || statusAt >= chargeFetchedMillis
        val s = CarSnapshot.from(status, charge, preferStatus)
        val commanded = commandedPortLocked
        if (commanded == null || s.charging?.chargePortLocked != null) return s
        return s.copy(charging = (s.charging ?: ChargeSnapshot()).copy(chargePortLocked = commanded))
    }

    val isConfigured: Boolean
        get() = !email.isNullOrEmpty() && !vin.isNullOrEmpty() && !password.isNullOrEmpty()

    fun clear() = prefs.edit().clear().apply()
}
