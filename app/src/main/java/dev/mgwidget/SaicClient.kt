package dev.mgwidget

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Region(
    val key: String,
    val label: String,
    val baseUri: String,
    val region: String,
    val tenantId: String = "459771",
    val appId: String = "com.saicmotor.europecar",
)

object Regions {
    val all = listOf(
        Region("eu", "MG Europe / UK", "https://gateway-mg-eu.soimt.com/api.app/v1/", "eu"),
        Region("im-eu", "IM Motors Europe / UK", "https://gateway-im-eu.soimt.com/api.app/v1/", "eu"),
        Region("au", "Australia / NZ", "https://gateway-mg-au.soimt.com/api.app/v1/", "au"),
        Region("il", "Israel", "https://gateway-mg-il.soimt.com/api.app/v1/", "il"),
        Region("th", "Thailand", "https://gateway-mg-th.soimt.com/api.app/v1/", "th"),
        Region("sa", "Saudi / Middle East", "https://gateway-mg-sa.soimt.com/api.app/v1/", "sa"),
        Region("za", "South Africa", "https://gateway-mg-za.soimt.com/api.app/v1/", "za"),
        Region("tr", "Turkey", "https://gateway-mg-tr.soimt.com/api.app/v1/", "tr"),
        Region("br", "Brazil", "https://gateway-mg-br.soimt.com/api.app/v1/", "br"),
    )

    fun byKey(key: String?): Region = all.firstOrNull { it.key == key } ?: all[0]

    /** SAIC return codes meaning "this account doesn't exist on this regional backend". */
    fun isNotRegistered(e: SaicApiException) = e.code == 1000036 || e.code == 15011
}

open class SaicApiException(message: String, val code: Int) : Exception(message)
class SaicAuthException(message: String, code: Int) : SaicApiException(message, code)
private class SaicRetryException(message: String, code: Int, val eventId: String) :
    SaicApiException(message, code)

data class Vehicle(val vin: String, val name: String)
data class LoginResult(val token: String, val expiresAtMillis: Long)

/**
 * Minimal client for the unofficial MG iSmart (SAIC) API: login, vehicle list, status, lock/unlock.
 * Protocol ported from saic-python-client-ng (MIT, see licenses/). Blocking: call from a background thread.
 */
class SaicClient(private val region: Region, var token: String = "") {

    fun login(email: String, password: String): LoginResult {
        val deviceId = "simulator" + "*".repeat(46) +
            (System.currentTimeMillis() / 1000) + "###" + region.appId
        val form = linkedMapOf(
            "grant_type" to "password",
            "username" to email,
            "password" to SaicCrypto.sha1Hex(password),
            "scope" to "all",
            "deviceId" to deviceId,
            "deviceType" to "0",
            "language" to "EN",
            "loginType" to "2", // username is an email address
        )
        val body = form.entries.joinToString("&") { enc(it.key) + "=" + enc(it.value) }
        token = ""
        val data = call(
            method = "POST",
            path = "oauth/token",
            query = null,
            body = body,
            callerContentType = "application/x-www-form-urlencoded",
            extraHeaders = mapOf("Authorization" to "Basic c3dvcmQ6c3dvcmRfc2VjcmV0"),
            eventId = null,
        ) as? JSONObject
        val access = data?.optString("access_token").orEmpty()
        val expiresIn = data?.optLong("expires_in", 0L) ?: 0L
        if (access.isEmpty() || expiresIn <= 0) {
            throw SaicAuthException("Login failed. Check your email and password.", -1)
        }
        token = access
        return LoginResult(access, System.currentTimeMillis() + expiresIn * 1000)
    }

    fun listVehicles(): List<Vehicle> {
        val data = call("GET", "vehicle/list", null, null, null, emptyMap(), null) as? JSONObject
        val arr = data?.optJSONArray("vinList") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val v = arr.optJSONObject(i) ?: return@mapNotNull null
            val vin = v.optString("vin")
            if (vin.isEmpty()) return@mapNotNull null
            val name = listOf("name", "modelName", "series")
                .map { v.optString(it) }
                .firstOrNull { it.isNotBlank() && it != "null" } ?: "MG"
            Vehicle(vin, name)
        }
    }

    /** Returns basicVehicleStatus.lockStatus (1 = locked, as interpreted by the community clients), or null. */
    fun lockStatus(vin: String): Int? {
        val data = callWithEventId(
            method = "GET",
            path = "vehicle/status",
            query = "vin=${SaicCrypto.sha256Hex(vin)}&vehStatusReqType=2",
            body = null,
            waitMs = 3_000,
            timeoutMs = 45_000,
        ) as? JSONObject
        return data?.optJSONObject("basicVehicleStatus")?.optIntOrNull("lockStatus")
    }

    // ------------------------------------------------------------ read-only data
    // These only read data. None of them sends a remote command to the car.

    /** Full live status (`basicVehicleStatus`, `gpsPosition`, `statusTime`). May wake the car. */
    fun vehicleStatus(vin: String): JSONObject? = callWithEventId(
        method = "GET",
        path = "vehicle/status",
        query = "vin=${SaicCrypto.sha256Hex(vin)}&vehStatusReqType=2",
        body = null,
        waitMs = 3_000,
        timeoutMs = 45_000,
    ) as? JSONObject

    /** Last status SAIC stored for the car. Does not wake the car; a reduced field set. */
    fun vehicleStatusCached(vin: String): JSONObject? = call(
        "GET", "vehicle/status/cache",
        "vin=${SaicCrypto.sha256Hex(vin)}&vehStatusReqType=2",
        null, null, emptyMap(), null,
    ) as? JSONObject

    /** Battery management data (`chrgMgmtData`, `rvsChargeStatus`). May wake the car. */
    fun chargingMgmtData(vin: String): JSONObject? = callWithEventId(
        method = "GET",
        path = "vehicle/charging/mgmtData",
        query = "vin=${SaicCrypto.sha256Hex(vin)}",
        body = null,
        waitMs = 3_000,
        timeoutMs = 45_000,
    ) as? JSONObject

    /** Charging status (`chargingStatus`, `gpsPosition`, `statusTime`). May wake the car. */
    fun chargingStatus(vin: String): JSONObject? = callWithEventId(
        method = "GET",
        path = "vehicle/charging/status",
        query = "vin=${SaicCrypto.sha256Hex(vin)}",
        body = null,
        waitMs = 3_000,
        timeoutMs = 45_000,
    ) as? JSONObject

    /** The raw vehicle list, including model configuration. */
    fun vehicleListRaw(): JSONObject? =
        call("GET", "vehicle/list", null, null, null, emptyMap(), null) as? JSONObject

    /** Sends a lock or unlock command and waits for the car to confirm. Returns reported lockStatus if any. */
    fun setLocked(vin: String, lock: Boolean): Int? {
        val body = JSONObject()
        if (lock) {
            body.put("rvcParams", JSONObject.NULL)
        } else {
            val params = JSONArray()
            // 4,5,6 = unknown zero params; 7 = lock id (3 = doors); 255 = params terminator.
            listOf(4 to "AA==", 5 to "AA==", 6 to "AA==", 7 to "Aw==", 255 to "AAAAAA==").forEach { (id, v) ->
                params.put(JSONObject().put("paramId", id).put("paramValue", v))
            }
            body.put("rvcParams", params)
        }
        body.put("rvcReqType", if (lock) "1" else "2")
        body.put("vin", SaicCrypto.sha256Hex(vin))

        val data = callWithEventId(
            method = "POST",
            path = "vehicle/control",
            query = null,
            body = body.toString(),
            waitMs = 1_000,
            timeoutMs = 60_000,
        ) as? JSONObject
        return data?.optJSONObject("basicVehicleStatus")?.optIntOrNull("lockStatus")
    }

    // ------------------------------------------------- remote commands
    // Message formats ported from saic-python-client-ng (api/vehicle/*, api/vehicle_charging).
    // CommandCatalog says which are verified on the IM6. Each returns the raw `data` of the reply.

    /** POST vehicle/control with a request type and (paramId, bytes) parameters. */
    fun vehicleControl(vin: String, reqType: String, params: List<Pair<Int, ByteArray>>?, terminator: Boolean = true): JSONObject? {
        val body = JSONObject()
        if (params == null) {
            body.put("rvcParams", JSONObject.NULL)
        } else {
            val arr = JSONArray()
            val all = if (terminator) params + (PARAMS_MAX to byteArrayOf(0, 0, 0, 0)) else params
            all.forEach { (id, v) ->
                arr.put(JSONObject().put("paramId", id).put("paramValue", b64(v)))
            }
            body.put("rvcParams", arr)
        }
        body.put("rvcReqType", reqType)
        body.put("vin", SaicCrypto.sha256Hex(vin))
        return callWithEventId("POST", "vehicle/control", null, body.toString(), waitMs = 1_000, timeoutMs = 60_000) as? JSONObject
    }

    /** Unlock with a lock id (2 = tailgate, 3 = doors). */
    fun unlockLock(vin: String, lockId: Int): JSONObject? = vehicleControl(
        vin, "2",
        listOf(4 to byte(0), 5 to byte(0), 6 to byte(0), 7 to byte(lockId)),
    )

    /** Power tailgate: action 1 = open, 2 = close. Request type 9, param 31, no terminator (S6 EV traffic). */
    fun powerTailgate(vin: String, action: Int): JSONObject? =
        vehicleControl(vin, "9", listOf(31 to byte(action)), terminator = false)

    fun findMyCar(vin: String, stop: Boolean, horn: Boolean, lights: Boolean): JSONObject? = vehicleControl(
        vin, "0",
        listOf(
            1 to byte(if (stop) 0 else 1),
            2 to byte(if (!stop && horn) 1 else 0),
            3 to byte(if (!stop && lights) 1 else 0),
        ),
    )

    /** control_windows: selected windows (8 sunroof, 9..12 doors) set to 1; 13 = 3 open / 0 close. No terminator. */
    fun windows(vin: String, open: Boolean, sunroof: Boolean, doors: Boolean): JSONObject? {
        val params = listOf(8 to sunroof, 9 to doors, 10 to doors, 11 to doors, 12 to doors)
            .map { (id, on) -> id to byte(if (on) 1 else 0) } + (13 to byte(if (open) 3 else 0))
        return vehicleControl(vin, "3", params, terminator = false)
    }

    /** control_door_windows: all four door windows, action 0 close, 1 ventilate, 2 fully open (S6 EV values). */
    fun doorWindows(vin: String, action: Int): JSONObject? {
        val params = listOf(8 to byte(0), 9 to byte(1), 10 to byte(1), 11 to byte(1), 12 to byte(1), 13 to byte(action))
        return vehicleControl(vin, "3", params, terminator = false)
    }

    /** control_climate. fanSpeed 0 = off. acOn null = leave the parameter out. */
    fun climate(vin: String, fanSpeed: Int, acOn: Boolean?, temperatureIdx: Int): JSONObject? {
        var ac = acOn
        var idx = temperatureIdx
        if (fanSpeed == 0) { ac = false; idx = 8 }
        val params = mutableListOf(19 to byte(fanSpeed))
        if (fanSpeed > 0 || idx == 0) params += 20 to byte(idx)
        if (ac != null) params += 22 to byte(if (ac) 1 else 0)
        return vehicleControl(vin, "6", params)
    }

    /** One heated seat: 17 front left, 18 front right (physical sides). Level 0-3. */
    fun heatedSeat(vin: String, seatParam: Int, level: Int): JSONObject? {
        require(level in 0..3) { "Heated seat level must be 0-3" }
        return vehicleControl(vin, "5", listOf(seatParam to byte(level)))
    }

    /** Seat ventilation (library draft PR #59): request type 22, 27 front left, 28 front right. Level 0-3. */
    fun ventilatedSeat(vin: String, seatParam: Int, level: Int): JSONObject? {
        require(level in 0..3) { "Seat ventilation level must be 0-3" }
        return vehicleControl(vin, "22", listOf(seatParam to byte(level)))
    }

    fun heatedSteeringWheel(vin: String, on: Boolean): JSONObject? =
        vehicleControl(vin, "8", listOf(24 to byte(if (on) 1 else 0)))

    fun rearWindowHeat(vin: String, on: Boolean): JSONObject? =
        vehicleControl(vin, "32", listOf(23 to byte(if (on) 1 else 0)))

    /** vehicle/charging/control. chrgCtrlReq 1 start / 2 stop; tboxEleccLckCtrlReq 1 lock / 2 unlock port. */
    fun chargingControl(vin: String, chrgCtrlReq: Int, portLockReq: Int): JSONObject? {
        val body = JSONObject()
            .put("chrgCtrlReq", chrgCtrlReq)
            .put("tboxEleccLckCtrlReq", portLockReq)
            .put("tboxV2XReq", 0)
            .put("vin", SaicCrypto.sha256Hex(vin))
        return callWithEventId("POST", "vehicle/charging/control", null, body.toString(), 3_000, 60_000) as? JSONObject
    }

    /** vehicle/charging/setting. targetCode: 1=40% ... 7=100% (0 = leave alone). */
    fun chargingSetting(vin: String, targetCode: Int): JSONObject? {
        val body = JSONObject()
            .put("altngChrgCrntReq", 0)
            .put("onBdChrgTrgtSOCReq", targetCode)
            .put("tboxV2XSpSOCReq", 0)
            .put("vin", SaicCrypto.sha256Hex(vin))
        return callWithEventId("POST", "vehicle/charging/setting", null, body.toString(), 3_000, 60_000) as? JSONObject
    }

    /**
     * vehicle/charging/reservation (set_schedule_charging). mode: 1 = charge between the times,
     * 2 = schedule off, 3 = start at the time and charge to the target. tboxAdpPubChrgSttnReq is 1 as in the library.
     */
    fun chargingSchedule(vin: String, startHour: Int, startMinute: Int, endHour: Int, endMinute: Int, mode: Int): JSONObject? {
        val body = JSONObject()
            .put("rsvanSpHour", endHour)
            .put("rsvanSpMintue", endMinute)
            .put("rsvanStHour", startHour)
            .put("rsvanStMintue", startMinute)
            .put("tboxAdpPubChrgSttnReq", 1)
            .put("tboxReserCtrlReq", mode)
            .put("vin", SaicCrypto.sha256Hex(vin))
        return callWithEventId("POST", "vehicle/charging/reservation", null, body.toString(), 3_000, 60_000) as? JSONObject
    }

    /** vehicle/charging/ptcHeat: 1 = start battery heating, 2 = stop. */
    fun batteryHeating(vin: String, on: Boolean): JSONObject? {
        val body = JSONObject().put("ptcHeatReq", if (on) 1 else 2).put("vin", SaicCrypto.sha256Hex(vin))
        return callWithEventId("POST", "vehicle/charging/ptcHeat", null, body.toString(), 3_000, 60_000) as? JSONObject
    }

    private fun byte(v: Int) = byteArrayOf(v.toByte())
    private fun b64(v: ByteArray) = android.util.Base64.encodeToString(v, android.util.Base64.NO_WRAP)

    // ---------------------------------------------------------------- internals

    private fun callWithEventId(
        method: String, path: String, query: String?, body: String?, waitMs: Long, timeoutMs: Long,
    ): Any? {
        val deadline = System.currentTimeMillis() + timeoutMs
        var eventId = "0"
        while (true) {
            try {
                return call(method, path, query, body, null, emptyMap(), eventId)
            } catch (e: SaicRetryException) {
                if (System.currentTimeMillis() + waitMs > deadline) {
                    throw SaicApiException(
                        "The car didn't respond in time. It may be asleep or have no signal.", e.code,
                    )
                }
                eventId = e.eventId
                Thread.sleep(waitMs)
            }
        }
    }

    private fun call(
        method: String,
        path: String,
        query: String?,
        body: String?,
        callerContentType: String?,
        extraHeaders: Map<String, String>,
        eventId: String?,
    ): Any? {
        val pathAndQuery = path.removePrefix("/") + (if (query != null) "?$query" else "")
        val url = region.baseUri + pathAndQuery
        val requestPath = "/$pathAndQuery" // signature covers the query string too
        val ts = System.currentTimeMillis().toString()

        var contentType = callerContentType ?: "application/json"
        var plain = ""
        if (!body.isNullOrEmpty() && (callerContentType == null || !callerContentType.contains("multipart"))) {
            contentType = SaicCrypto.normalizeContentType(callerContentType)
            plain = body.trim()
        }

        val tenant = region.tenantId
        val key = SaicCrypto.md5Hex(SaicCrypto.md5Hex(requestPath + tenant + token + "app") + ts + "1" + contentType)
        val iv = SaicCrypto.md5Hex(ts)
        val encrypted = if (plain.isNotEmpty()) SaicCrypto.aesEncryptHex(plain, key, iv) else ""
        val wireBody: String? = when {
            plain.isNotEmpty() -> encrypted
            !body.isNullOrEmpty() -> body
            else -> null
        }
        val signature = SaicCrypto.hmacSha256Hex(
            SaicCrypto.md5Hex(key + ts),
            requestPath + tenant + token + "app" + ts + "1" + contentType + encrypted,
        )

        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw SaicApiException("Network error: ${e.message}", 500)
        }
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.useCaches = false
            extraHeaders.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            conn.setRequestProperty("User-Agent", "Europe/2.1.0 (iPad; iOS 18.5; Scale/2.00)")
            conn.setRequestProperty("Content-Type", "$contentType;charset=utf-8")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("REGION", region.region)
            conn.setRequestProperty("APP-SEND-DATE", ts)
            conn.setRequestProperty("APP-CONTENT-ENCRYPTED", "1")
            conn.setRequestProperty("tenant-id", tenant)
            conn.setRequestProperty("User-Type", "app")
            conn.setRequestProperty("APP-LANGUAGE-TYPE", "en")
            if (token.isNotEmpty()) conn.setRequestProperty("blade-auth", token)
            conn.setRequestProperty("APP-VERIFICATION-STRING", signature)
            conn.setRequestProperty("ORIGINAL-CONTENT-TYPE", contentType)
            if (eventId != null) conn.setRequestProperty("event-id", eventId)

            if (wireBody != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(wireBody.toByteArray(Charsets.UTF_8)) }
            }

            val status = conn.responseCode
            val ok = status in 200..299
            val stream = if (ok) conn.inputStream else conn.errorStream
            var text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }?.trim().orEmpty()

            if (ok && text.isNotEmpty()) {
                val sendDate = conn.getHeaderField("APP-SEND-DATE")
                val originalCt = conn.getHeaderField("ORIGINAL-CONTENT-TYPE")
                if (!sendDate.isNullOrEmpty() && !originalCt.isNullOrEmpty()) {
                    runCatching {
                        SaicCrypto.aesDecryptHex(
                            text, SaicCrypto.md5Hex(sendDate + "1" + originalCt), SaicCrypto.md5Hex(sendDate),
                        )
                    }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { text = it }
                }
            }

            val json = try {
                JSONObject(text)
            } catch (e: Exception) {
                if (status == 401 || status == 403) throw SaicAuthException("Session expired", status)
                throw SaicApiException("Unexpected response from MG servers (HTTP $status)", status)
            }
            return parse(json, status, eventId, conn.getHeaderField("event-id"))
        } catch (e: IOException) {
            throw SaicApiException("Network error: ${e.message}", 500)
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(json: JSONObject, httpStatus: Int, requestEventId: String?, responseEventId: String?): Any? {
        val code = json.optInt("code", -1)
        val message = json.optString("message", "Unknown error")
        if (code == 401 || code == 403 || httpStatus == 401 || httpStatus == 403) {
            token = ""
            throw SaicAuthException(message, code)
        }
        if (code == 2 || code == 3 || code == 7) throw SaicApiException(message, code)
        if (responseEventId != null && !json.has("data")) {
            throw SaicRetryException(message, code, responseEventId)
        }
        if (code != 0) {
            if (requestEventId != null && requestEventId != "0") {
                throw SaicRetryException(message, code, requestEventId)
            }
            throw SaicApiException(message, code)
        }
        return if (json.isNull("data")) null else json.get("data")
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    companion object {
        const val PARAMS_MAX = 255
    }
}

private fun JSONObject.optIntOrNull(name: String): Int? =
    if (has(name) && !isNull(name)) optInt(name) else null
