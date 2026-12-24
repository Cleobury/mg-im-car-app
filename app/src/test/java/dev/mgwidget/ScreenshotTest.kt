package dev.mgwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Insets
import android.view.WindowInsets
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import dev.mgwidget.ui.MainActivity
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.spec.AlgorithmParameterSpec
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/** Renders every screen with made-up data to app/build/screenshots, and fails if one crashes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h923dp-420dpi")
abstract class ScreenshotBase {
    @get:Rule val rule = createEmptyComposeRule()

    protected val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun setUp() {
        // Lifecycle keeps the first Application for the whole process, so later tests would read the first one's data.
        ViewModelProvider.AndroidViewModelFactory::class.java.let { c ->
            c.declaredFields.single { it.type == c }.apply { isAccessible = true }.set(null, null)
        }
        if (Security.getProvider("AndroidKeyStore") == null) Security.addProvider(FakeKeyStore())
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val now = System.currentTimeMillis()
        Store(ctx).apply {
            email = "driver@example.com"
            password = "not-a-real-password"
            vin = "TESTVIN0000000001"
            vehicleName = "MG IM6"
            registration = "AB12 CDE"
            lastFetchMillis = now
            setStatus("Locked")
            lastStatusJson = """{"statusTime":${now / 1000 - 600},"basicVehicleStatus":{"lockStatus":1,"extendedData1":78,
                "mileage":48210,"fuelRangeElec":4180,"driverDoor":0,"passengerDoor":0,"rearLeftDoor":0,"rearRightDoor":0,
                "driverWindow":0,"passengerWindow":0,"rearLeftWindow":0,"rearRightWindow":0,"bonnetStatus":0,"bootStatus":0,
                "sunroofStatus":0,"frontLeftTyrePressure":63,"frontRightTyrePressure":64,"rearLeftTyrePressure":70,
                "rearRightTyrePressure":69,"interiorTemperature":14,"exteriorTemperature":6,"batteryVoltage":128,
                "remoteClimateStatus":0,"frontLeftSeatHeatLevel":0,"frontRightSeatHeatLevel":2,"steeringHeatLevel":0},
                "gpsPosition":{"gpsStatus":3,"wayPoint":{"position":{"latitude":51501000,"longitude":-142000}}}}"""
            lastChargeJson = """{"chrgMgmtData":{"bmsPackSOCDsp":780,"bmsChrgSts":0,"bmsPackVol":1600,"bmsPackCrnt":20000,
                "bmsOnBdChrgTrgtSOCDspCmd":5,"bmsReserCtrlDspCmd":1,"bmsReserStHourDspCmd":0,"bmsReserStMintueDspCmd":30,
                "bmsReserSpHourDspCmd":5,"bmsReserSpMintueDspCmd":30,"ccuOnbdChrgrPlugOn":0},
                "rvsChargeStatus":{"fuelRangeElec":4180,"mileage":48210}}"""
        }
        val day = 86_400_000L
        File(ctx.filesDir, "history-TESTVIN0000000001.csv").writeText(
            listOf(
                Reading(now - 9 * day, 4500.0, 500.0, 92), Reading(now - 7 * day, 4610.0, 370.0, 69),
                Reading(now - 6 * day, 4655.0, 318.0, 59), Reading(now - 5 * day, 4655.0, 485.0, 90),
                Reading(now - 2 * day, 4760.0, 455.0, 84), Reading(now - day / 2, 4821.0, 418.0, 78),
            ).joinToString("") { it.toLine() + "\n" },
        )
    }

    protected fun shoot(name: String, scenario: ActivityScenario<MainActivity>) {
        rule.waitForIdle()
        scenario.onActivity { a ->
            val v = a.window.decorView
            // The bars of a Pixel 10 (measured from a screenshot), which Robolectric leaves out.
            val dp = v.resources.displayMetrics.density
            val bars = WindowInsets.Builder()
                .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, (66 * dp).toInt(), 0, 0))
                .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, (37 * dp).toInt())).build()
            v.dispatchApplyWindowInsets(bars)
        }
        rule.waitForIdle()
        scenario.onActivity { a ->
            val v = a.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            val f = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
            f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    protected fun inner(theme: String) {
        RuntimeEnvironment.setQualifiers("+h2100dp")
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            rule.onNodeWithContentDescription("Settings").performClick()
            rule.onNodeWithText(theme.replaceFirstChar { it.uppercase() }).performScrollTo().performClick()
            shoot("$theme-tall-settings", sc)
            rule.onNodeWithText("Diagnostics").performScrollTo().performClick()
            shoot("$theme-tall-diagnostics", sc)
            rule.onNodeWithContentDescription("Back").performClick()
            rule.onNodeWithContentDescription("Back").performClick()
            rule.onNodeWithContentDescription("Efficiency details", substring = true).performClick()
            shoot("$theme-tall-efficiency", sc)
            rule.onNodeWithContentDescription("Back").performClick()
            rule.onNodeWithContentDescription("Car details", substring = true).performClick()
            shoot("$theme-tall-details", sc)
        }
    }

    /** Home with things going on: unlocked, charging, A/C and defrost on, a door open. */
    protected fun busyHome(theme: String) {
        Store(ctx).apply {
            darkTheme = theme
            lastStatusJson = lastStatusJson!!.replace("\"lockStatus\":1", "\"lockStatus\":0").replace("\"driverDoor\":0", "\"driverDoor\":1")
                .replace("\"remoteClimateStatus\":0", "\"remoteClimateStatus\":2")
            lastChargeJson = lastChargeJson!!.replace("\"bmsChrgSts\":0", "\"bmsChrgSts\":1").replace("\"ccuOnbdChrgrPlugOn\":0", "\"ccuOnbdChrgrPlugOn\":1")
            setStatus("Failed: the car did not answer")
        }
        ActivityScenario.launch(MainActivity::class.java).use { shoot("$theme-phone-busy", it) }
    }

    /** These should fit a Pixel 10 with no scrolling. */
    private fun assertFits(name: String) {
        val over = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNodes()
            .maxOf { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() }
        println("$name scrolls by $over px")
        org.junit.Assert.assertEquals("$name should not scroll", 0f, over, 0f)
    }

    protected fun tour(theme: String, tall: Boolean) {
        if (tall) RuntimeEnvironment.setQualifiers("+h2100dp")
        val size = if (tall) "tall" else "phone"
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            // Through Settings, as a person would, so switching theme is tested too.
            rule.onNodeWithContentDescription("Settings").performClick()
            rule.onNodeWithText(theme.replaceFirstChar { it.uppercase() }).performScrollTo().performClick()
            rule.onNodeWithContentDescription("Back").performClick()
            shoot("$theme-$size-home", sc)
            if (!tall) assertFits("Home")
            listOf("Controls", "Climate", "Charging", "Map").forEach {
                rule.onNodeWithContentDescription(it).performClick()
                shoot("$theme-$size-${it.lowercase()}", sc)
                if (!tall && it == "Controls") assertFits(it)
            }
        }
    }
}

// Separate classes so they run at the same time.
class DarkScreenshotTest : ScreenshotBase() {
    @Test fun phone() = tour("dark", tall = false)
    @Test fun tall() = tour("dark", tall = true)
    @Test fun inner() = inner("dark")
    @Test fun busy() = busyHome("dark")
}

class LightScreenshotTest : ScreenshotBase() {
    @Test fun phone() = tour("light", tall = false)
    @Test fun tall() = tour("light", tall = true)
    @Test fun inner() = inner("light")
    @Test fun busy() = busyHome("light")
}

class OtherScreenshotTest : ScreenshotBase() {
    /** The app icon as a launcher draws it, then the bare logo. */
    @Test fun icon() {
        val b = Bitmap.createBitmap(1080, 540, Bitmap.Config.ARGB_8888)
        val c = Canvas(b).apply { drawColor(android.graphics.Color.LTGRAY) }
        val icon = ctx.getDrawable(R.mipmap.ic_launcher) as android.graphics.drawable.AdaptiveIconDrawable
        c.save()
        c.clipPath(android.graphics.Path().apply { addCircle(270f, 270f, 240f, android.graphics.Path.Direction.CW) })
        for (layer in listOf(icon.background, icon.foreground)) layer.apply { setBounds(-90, -90, 630, 630); draw(c) }
        c.restore()
        icon.foreground.apply { setTint(android.graphics.Color.BLACK); setBounds(450, -90, 1170, 630); draw(c) }
        File("build/screenshots/icon.png").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The tab bar's blur only shows when drawn by the graphics engine, not in the plain renders. */
    @Test fun blurredTabBar() {
        System.setProperty("robolectric.pixelCopyRenderMode", "hardware")
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            rule.onNodeWithContentDescription("Climate").performClick()
            rule.waitForIdle()
            sc.onActivity { a ->
                val v = a.window.decorView
                val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
                android.view.PixelCopy.request(a.window, b, { r -> println("copied $r") }, android.os.Handler(android.os.Looper.getMainLooper()))
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                File("build/screenshots/dark-phone-blur.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    /** No sign-in, nothing saved: the first-run screen. */
    @Test fun firstRun() {
        Store(ctx).clear()
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitForIdle()
            rule.onNodeWithText("Password").assertExists()
            shoot("dark-phone-firstrun", it)
        }
    }
}

/** Just enough of the Android Keystore for [Store] to encrypt and decrypt in a test. */
class FakeKeyStore : Provider("AndroidKeyStore", 1.0, "test") {
    init {
        put("KeyStore.AndroidKeyStore", Ks::class.java.name)
        put("KeyGenerator.AES", Gen::class.java.name)
    }

    class Gen : KeyGeneratorSpi() {
        override fun engineInit(r: SecureRandom?) = Unit
        override fun engineInit(p: AlgorithmParameterSpec?, r: SecureRandom?) = Unit
        override fun engineInit(size: Int, r: SecureRandom?) = Unit
        override fun engineGenerateKey(): SecretKey = KEY
    }

    class Ks : KeyStoreSpi() {
        override fun engineGetKey(a: String?, p: CharArray?): Key = KEY
        override fun engineGetCertificateChain(a: String?) = null
        override fun engineGetCertificate(a: String?) = null
        override fun engineGetCreationDate(a: String?) = null
        override fun engineSetKeyEntry(a: String?, k: Key?, p: CharArray?, c: Array<out java.security.cert.Certificate>?) = Unit
        override fun engineSetKeyEntry(a: String?, k: ByteArray?, c: Array<out java.security.cert.Certificate>?) = Unit
        override fun engineSetCertificateEntry(a: String?, c: java.security.cert.Certificate?) = Unit
        override fun engineDeleteEntry(a: String?) = Unit
        override fun engineAliases() = java.util.Collections.emptyEnumeration<String>()
        override fun engineContainsAlias(a: String?) = true
        override fun engineSize() = 1
        override fun engineIsKeyEntry(a: String?) = true
        override fun engineIsCertificateEntry(a: String?) = false
        override fun engineGetCertificateAlias(c: java.security.cert.Certificate?) = null
        override fun engineStore(s: java.io.OutputStream?, p: CharArray?) = Unit
        override fun engineLoad(s: java.io.InputStream?, p: CharArray?) = Unit
    }

    companion object {
        private val KEY = SecretKeySpec(ByteArray(16) { it.toByte() }, "AES")
    }
}
