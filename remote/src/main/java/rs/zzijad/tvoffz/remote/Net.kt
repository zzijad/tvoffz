package rs.zzijad.tvoffz.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Upareni box (čuva se na telefonu). */
data class Box(val name: String, val host: String, val port: Int, val token: String = "")

object Store {
    private fun sp(c: Context) = c.getSharedPreferences("remote", Context.MODE_PRIVATE)

    fun load(c: Context): Box? {
        val p = sp(c)
        val host = p.getString("host", null) ?: return null
        val token = p.getString("token", null) ?: return null
        return Box(p.getString("name", "Box") ?: "Box", host, p.getInt("port", 8765), token)
    }

    fun save(c: Context, b: Box) {
        sp(c).edit().putString("name", b.name).putString("host", b.host)
            .putInt("port", b.port).putString("token", b.token).apply()
    }

    fun clear(c: Context) = sp(c).edit().clear().apply()
}

/** Greška sa porukom koja se prikazuje korisniku. */
class BoxException(msg: String, val code: Int = 0) : IOException(msg)

class BoxApi(private val box: Box) {

    private fun call(method: String, path: String, body: JSONObject? = null): Pair<Int, ByteArray> {
        val c = URL("http://${box.host}:${box.port}$path").openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 3_000
            c.readTimeout = 6_000
            c.useCaches = false
            if (box.token.isNotEmpty()) c.setRequestProperty("X-TVOffZ-Token", box.token)
            if (body != null) {
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.setFixedLengthStreamingMode(bytes.size)
                c.outputStream.use { it.write(bytes) }
            }
            val code = c.responseCode
            val stream = if (code >= 400) c.errorStream else c.inputStream
            val data = stream?.use { it.readBytes() } ?: ByteArray(0)
            return code to data
        } catch (e: IOException) {
            if (e is BoxException) throw e
            throw BoxException("Box nije dostupan. Da li je upaljen i na istoj Wi-Fi mreži?")
        } finally {
            c.disconnect()
        }
    }

    private fun json(method: String, path: String, body: JSONObject? = null): JSONObject {
        val (code, data) = call(method, path, body)
        val o = runCatching { JSONObject(String(data, Charsets.UTF_8)) }.getOrNull()
            ?: throw BoxException("Neočekivan odgovor boxa ($code)", code)
        if (code >= 400 || !o.optBoolean("ok", false)) {
            throw BoxException(o.optString("error", "Greška ($code)"), code)
        }
        return o
    }

    suspend fun info(): JSONObject = withContext(Dispatchers.IO) { json("GET", "/info") }

    suspend fun pair(pin: String): JSONObject = withContext(Dispatchers.IO) {
        json("POST", "/pair", JSONObject().put("pin", pin).put("device", Build.MODEL))
    }

    suspend fun status(): JSONObject = withContext(Dispatchers.IO) { json("GET", "/status") }

    suspend fun apps(): JSONObject = withContext(Dispatchers.IO) { json("GET", "/apps") }

    suspend fun post(path: String, body: JSONObject = JSONObject()): JSONObject =
        withContext(Dispatchers.IO) { json("POST", path, body) }

    suspend fun icon(pkg: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val (code, data) = call("GET", "/icon?pkg=" + URLEncoder.encode(pkg, "UTF-8"))
            if (code == 200) BitmapFactory.decodeByteArray(data, 0, data.size) else null
        }.getOrNull()
    }
}

/** Traži TVOffZ boxove na kućnoj mreži (mDNS / NSD). */
class Discovery(context: Context, private val onFound: (Box) -> Unit) {

    private val app = context.applicationContext
    private val nsd = app.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private var lock: WifiManager.MulticastLock? = null
    private var listener: NsdManager.DiscoveryListener? = null

    // Android dozvoljava jedno razrešavanje u isto vreme, pa idu redom.
    private val queue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    fun start() {
        runCatching {
            val wifi = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
            lock = wifi.createMulticastLock("tvoffz").apply { setReferenceCounted(false); acquire() }
        }
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, code: Int) {}
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                main.post {
                    queue.addLast(info)
                    next()
                }
            }
        }
        listener = l
        runCatching { nsd.discoverServices("_tvoffz._tcp.", NsdManager.PROTOCOL_DNS_SD, l) }
    }

    private fun next() {
        if (resolving) return
        val info = queue.removeFirstOrNull() ?: return
        resolving = true
        @Suppress("DEPRECATION")
        nsd.resolveService(info, object : NsdManager.ResolveListener {
            override fun onResolveFailed(i: NsdServiceInfo, code: Int) {
                main.post { resolving = false; next() }
            }

            override fun onServiceResolved(i: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                val host = i.host?.hostAddress
                main.post {
                    if (host != null && !host.contains(':')) {
                        onFound(Box(i.serviceName.removePrefix("TVOffZ "), host, i.port))
                    }
                    resolving = false
                    next()
                }
            }
        })
    }

    fun stop() {
        listener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        listener = null
        runCatching { lock?.release() }
        lock = null
    }
}
