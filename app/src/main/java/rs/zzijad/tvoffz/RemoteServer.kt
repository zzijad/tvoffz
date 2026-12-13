package rs.zzijad.tvoffz

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Server za TVOffZ Remote (aplikaciju na telefonu) na kućnoj mreži.
 * Telefon pronalazi box preko mDNS-a (_tvoffz._tcp), upari se PIN-om i dobije token.
 */
class RemoteServer(private val svc: TvOffService) {

    companion object {
        const val PORT = 8765
        const val SERVICE_TYPE = "_tvoffz._tcp."
        private const val TOKENS = "remoteTokens"

        /** IPv4 adresa boxa na lokalnoj mreži (za ručno unošenje na telefonu). */
        fun localIp(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .map { it.hostAddress }
                .firstOrNull { it != null && (it.startsWith("192.168.") || it.startsWith("10.") || it.startsWith("172.")) }
        }.getOrNull()
    }

    private var server: ServerSocket? = null
    private val pool = Executors.newFixedThreadPool(3)
    private var nsd: NsdManager? = null
    private var nsdListener: NsdManager.RegistrationListener? = null

    private fun prefs() = svc.getSharedPreferences("remote", Context.MODE_PRIVATE)

    fun start() {
        Thread({
            try {
                val s = ServerSocket().apply {
                    reuseAddress = true
                    bind(java.net.InetSocketAddress(PORT))
                }
                server = s
                EventLog.add("Daljinski: server na portu $PORT (${localIp() ?: "bez mreže"})")
                while (!s.isClosed) {
                    val sock = s.accept()
                    pool.execute { handle(sock) }
                }
            } catch (e: Exception) {
                if (server?.isClosed != true) EventLog.add("Daljinski: server stao (${e.message})")
            }
        }, "tvoffz-remote").start()
        registerNsd()
    }

    fun stop() {
        runCatching { server?.close() }
        pool.shutdownNow()
        nsdListener?.let { l -> runCatching { nsd?.unregisterService(l) } }
        nsdListener = null
    }

    private fun registerNsd() {
        val info = NsdServiceInfo().apply {
            serviceName = "TVOffZ " + Build.MODEL
            serviceType = SERVICE_TYPE
            port = PORT
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) = EventLog.add("Daljinski: vidljiv kao \"${i.serviceName}\"")
            override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) = EventLog.add("Daljinski: mDNS greška $code")
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) {}
        }
        runCatching {
            nsd = svc.getSystemService(Context.NSD_SERVICE) as NsdManager
            nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, l)
            nsdListener = l
        }
    }

    private fun handle(sock: Socket) {
        runCatching {
            sock.use { s ->
                s.soTimeout = 10_000
                val req = Http.parse(s.getInputStream())
                val res = if (req == null) err(400, "Neispravan zahtev") else route(req)
                Http.write(s.getOutputStream(), res)
            }
        }
    }

    // ------------------------------------------------------------------

    private fun ok(o: JSONObject = JSONObject()) = HttpResponse.json(200, o.put("ok", true).toString())
    private fun err(code: Int, msg: String) =
        HttpResponse.json(code, JSONObject().put("ok", false).put("error", msg).toString())

    private fun authorized(req: HttpRequest): Boolean {
        val t = req.headers["x-tvoffz-token"] ?: return false
        return t.isNotEmpty() && t in (prefs().getStringSet(TOKENS, emptySet()) ?: emptySet())
    }

    private fun body(req: HttpRequest): JSONObject =
        runCatching { JSONObject(req.body.ifBlank { "{}" }) }.getOrDefault(JSONObject())

    private fun route(req: HttpRequest): HttpResponse {
        if (req.method == "GET" && req.path == "/info") return info()
        if (req.method == "POST" && req.path == "/pair") return pair(body(req))
        if (!authorized(req)) return err(401, "Telefon nije uparen sa ovim boxom")
        return when ("${req.method} ${req.path}") {
            "GET /status" -> ok(status())
            "GET /apps" -> ok(JSONObject().put("apps", apps()))
            "GET /icon" -> icon(req.query["pkg"] ?: "")
            "POST /close" -> close(body(req).optBoolean("block", false))
            "POST /sleep" -> { svc.onMain { svc.sleepNow() }; ok() }
            "POST /config" -> { config(body(req)); ok(status()) }
            "POST /limit" -> {
                val b = body(req)
                Limits.set(svc, b.optString("pkg"), b.optInt("mins", 0).coerceIn(0, 600))
                ok(status())
            }
            "POST /unblock" -> { Limits.unlock(svc, body(req).optString("pkg")); ok(status()) }
            "POST /block" -> { Limits.blockToday(svc, body(req).optString("pkg")); ok(status()) }
            "POST /unpair" -> {
                val t = req.headers["x-tvoffz-token"]
                val set = (prefs().getStringSet(TOKENS, emptySet()) ?: emptySet()).toMutableSet()
                set.remove(t)
                prefs().edit().putStringSet(TOKENS, set).apply()
                ok()
            }
            else -> err(404, "Nepoznata komanda")
        }
    }

    private fun info(): HttpResponse = ok(
        JSONObject()
            .put("app", "TVOffZ")
            .put("name", Build.MODEL)
            .put("hasPin", Prefs.hasPin(svc)),
    )

    private fun pair(b: JSONObject): HttpResponse {
        if (!Prefs.hasPin(svc)) return err(409, "Na boxu prvo postavi PIN u TVOffZ-u")
        return when (Prefs.tryPin(svc, b.optString("pin"))) {
            PinResult.OK -> {
                val token = UUID.randomUUID().toString()
                val set = (prefs().getStringSet(TOKENS, emptySet()) ?: emptySet()).toMutableSet()
                set.add(token)
                prefs().edit().putStringSet(TOKENS, set).apply()
                EventLog.add("Daljinski: uparen telefon ${b.optString("device")}")
                ok(JSONObject().put("token", token).put("name", Build.MODEL))
            }
            PinResult.WRONG -> err(403, "Pogrešan PIN")
            PinResult.LOCKED -> err(429, "Previše pokušaja. Sačekaj ${Prefs.pinLockLeftSec(svc)} s.")
        }
    }

    private fun status(): JSONObject {
        val cfg = Prefs.load(svc)
        val now = System.currentTimeMillis()
        val fg = svc.foreground()
        val o = JSONObject()
            .put("name", Build.MODEL)
            .put("screenOn", svc.isScreenOn())
            .put(
                "config",
                JSONObject()
                    .put("enabled", cfg.enabled)
                    .put("actionMins", cfg.actionMins)
                    .put("lockMins", cfg.lockMins)
                    .put("shutdown", cfg.shutdown)
                    .put("secs", cfg.secs)
                    .put("days", cfg.days)
                    .put("pinToSleep", cfg.pinToSleep)
                    .put("resumeLast", cfg.resumeLast),
            )
        if (fg != null) {
            o.put(
                "fg",
                JSONObject()
                    .put("pkg", fg)
                    .put("label", svc.appLabel(fg))
                    .put("home", svc.isHome(fg)),
            )
        }
        val lockEnd = if (now >= Prefs.unlockedUntil(svc)) Schedule.lockEnd(cfg, now) else null
        o.put("lockActive", lockEnd != null)
        if (lockEnd != null) o.put("lockUntil", Schedule.fmt(Schedule.minsOf(lockEnd)))
        Schedule.nextAction(cfg, now)?.let {
            o.put("next", Schedule.fmt(cfg.actionMins)).put("nextInDays", Schedule.daysFromToday(now, it))
        }
        // Aplikacije sa limitom ili blokadom za danas
        val pkgs = (svc.getSharedPreferences("limits", Context.MODE_PRIVATE).all.keys + Limits.blockedToday(svc)).toSortedSet()
        val arr = JSONArray()
        pkgs.forEach { p ->
            arr.put(
                JSONObject()
                    .put("pkg", p)
                    .put("label", svc.appLabel(p))
                    .put("limit", Limits.get(svc, p))
                    .put("usedSec", Limits.usedSec(svc, p))
                    .put("unlocked", Limits.isUnlocked(svc, p))
                    .put("blocked", Limits.isBlockedToday(svc, p)),
            )
        }
        o.put("apps", arr)
        return o
    }

    private fun apps(): JSONArray {
        val pm = svc.packageManager
        val found = linkedMapOf<String, String>()
        for (cat in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0).forEach { r ->
                val p = r.activityInfo.packageName
                if (p != svc.packageName && p !in found) found[p] = r.loadLabel(pm).toString()
            }
        }
        val arr = JSONArray()
        found.entries.sortedBy { it.value.lowercase() }.forEach { (p, l) ->
            arr.put(JSONObject().put("pkg", p).put("label", l).put("limit", Limits.get(svc, p)))
        }
        return arr
    }

    private fun icon(pkg: String): HttpResponse {
        val png = runCatching {
            val d = svc.packageManager.getApplicationIcon(pkg)
            val size = 128
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, size, size)
            d.draw(Canvas(bmp))
            ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }.getOrNull() ?: return err(404, "Nema ikonice")
        return HttpResponse(200, "image/png", png)
    }

    private fun close(block: Boolean): HttpResponse {
        val pkg = svc.foreground()
        if (pkg == null || svc.isHome(pkg)) return err(409, "Na TV-u nije otvorena nijedna aplikacija")
        if (block) Limits.blockToday(svc, pkg)
        svc.onMain { svc.closeFromRemote(pkg, block) }
        return ok(JSONObject().put("pkg", pkg).put("label", svc.appLabel(pkg)))
    }

    private fun config(b: JSONObject) {
        var c = Prefs.load(svc)
        if (b.has("enabled")) c = c.copy(enabled = b.getBoolean("enabled"))
        if (b.has("actionMins")) c = c.copy(actionMins = b.getInt("actionMins").mod(1440))
        if (b.has("lockMins")) c = c.copy(lockMins = b.getInt("lockMins").mod(1440))
        if (b.has("shutdown")) c = c.copy(shutdown = b.getBoolean("shutdown"))
        if (b.has("secs")) c = c.copy(secs = b.getInt("secs").coerceIn(10, 300))
        if (b.has("days")) c = c.copy(days = b.getInt("days") and 0b1111111)
        if (b.has("pinToSleep")) c = c.copy(pinToSleep = b.getBoolean("pinToSleep"))
        if (b.has("resumeLast")) c = c.copy(resumeLast = b.getBoolean("resumeLast"))
        Prefs.save(svc, c)
        EventLog.add("Daljinski: podešavanja promenjena")
    }
}
