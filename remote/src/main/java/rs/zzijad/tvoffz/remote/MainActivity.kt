package rs.zzijad.tvoffz.remote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {

    private var resumed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = C.Accent,
                    onPrimary = C.OnAccent,
                    background = C.Bg,
                    surface = C.Surface,
                    onSurface = C.Text,
                ),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(C.Bg),
                ) {
                    App(resumed)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }
}

@Composable
fun App(resumed: Boolean) {
    val ctx = LocalContext.current
    var box by remember { mutableStateOf(Store.load(ctx)) }
    val b = box
    if (b == null) {
        SetupScreen(onPaired = { nb ->
            Store.save(ctx, nb)
            box = nb
        })
    } else {
        ControlScreen(b, resumed, onForget = {
            Store.clear(ctx)
            box = null
        })
    }
}

// =====================================================================
// Uparivanje
// =====================================================================

@Composable
fun SetupScreen(onPaired: (Box) -> Unit) {
    val ctx = LocalContext.current
    val found = remember { mutableStateListOf<Box>() }
    var manual by remember { mutableStateOf("") }
    var pairing by remember { mutableStateOf<Box?>(null) }

    DisposableEffect(Unit) {
        val d = Discovery(ctx) { nb -> if (found.none { it.host == nb.host }) found.add(nb) }
        d.start()
        onDispose { d.stop() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(C.Surface),
            contentAlignment = Alignment.Center,
        ) { PowerIcon(Modifier.size(40.dp), C.Accent) }
        Text("TVOffZ Remote", color = C.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(
            "Telefon i box moraju biti na istoj Wi-Fi mreži.\nNa boxu mora biti postavljen PIN u TVOffZ-u.",
            color = C.Muted,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )

        Card(title = "PRONAĐENI BOXOVI") {
            if (found.isEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(color = C.Accent, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Tražim box na mreži…", color = C.Muted, fontSize = 15.sp)
                }
            }
            found.forEach { fb ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(C.Surface2)
                        .clickable { pairing = fb }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Dot(C.Ok)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(fb.name, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(fb.host, color = C.Muted, fontSize = 13.sp)
                    }
                    Text("Upari ›", color = C.Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Card(title = "RUČNO (IP ADRESA SA BOXA)") {
            OutlinedTextField(
                value = manual,
                onValueChange = { manual = it.trim() },
                singleLine = true,
                placeholder = { Text("npr. 192.168.0.5") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = RoundedCornerShape(22.dp),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Pill("Poveži", Modifier.fillMaxWidth(), primary = true, enabled = manual.isNotBlank()) {
                val host = manual.substringBefore(':')
                val port = manual.substringAfter(':', "8765").toIntOrNull() ?: 8765
                pairing = Box("Box", host, port)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "IP adresa piše na glavnom ekranu TVOffZ-a na boxu.",
                color = C.Muted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    pairing?.let { target ->
        PairDialog(target, onDismiss = { pairing = null }, onPaired = onPaired)
    }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = C.Text,
    unfocusedTextColor = C.Text,
    focusedBorderColor = C.Accent,
    unfocusedBorderColor = C.Outline,
    cursorColor = C.Accent,
    focusedPlaceholderColor = C.Muted,
    unfocusedPlaceholderColor = C.Muted,
)

@Composable
fun PairDialog(target: Box, onDismiss: () -> Unit, onPaired: (Box) -> Unit) {
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun submit() {
        if (busy || pin.length < 4) return
        busy = true
        error = null
        scope.launch {
            try {
                val r = BoxApi(target).pair(pin)
                onPaired(target.copy(name = r.optString("name", target.name), token = r.getString("token")))
            } catch (e: Exception) {
                error = e.message ?: "Greška"
                pin = ""
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.Surface,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                "Upari sa: ${target.name}",
                color = C.Text,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Unesi PIN koji je postavljen u TVOffZ-u na boxu.",
                    color = C.Muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { v -> if (v.length <= 4 && v.all { it.isDigit() }) pin = v },
                    singleLine = true,
                    placeholder = { Text("PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(22.dp),
                    colors = fieldColors(),
                    modifier = Modifier.width(160.dp),
                )
                error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = C.Danger, textAlign = TextAlign.Center)
                }
            }
        },
        confirmButton = {
            Pill(if (busy) "Uparujem…" else "Upari", primary = true, enabled = pin.length == 4 && !busy) { submit() }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Otkaži", color = C.Muted) }
        },
    )
}

// =====================================================================
// Upravljanje
// =====================================================================

private fun fmt(mins: Int) = "%02d:%02d".format(mins / 60, mins % 60)

private val STEPS = intArrayOf(0, 15, 30, 45, 60, 90, 120, 180)

private fun nextStep(mins: Int, dir: Int): Int {
    val i = STEPS.indexOfFirst { it >= mins }
    if (i < 0) return STEPS.last()
    if (STEPS[i] != mins) return if (dir > 0) STEPS[i] else STEPS[maxOf(0, i - 1)]
    return STEPS[(i + dir).coerceIn(0, STEPS.size - 1)]
}

@Composable
fun ControlScreen(box: Box, resumed: Boolean, onForget: () -> Unit) {
    val api = remember(box) { BoxApi(box) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var unauthorized by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmSleep by remember { mutableStateOf(false) }
    var addApp by remember { mutableStateOf(false) }
    val icons = remember { mutableStateMapOf<String, ImageBitmap>() }

    suspend fun refresh() {
        try {
            status = api.status()
            error = null
        } catch (e: BoxException) {
            if (e.code == 401) unauthorized = true
            error = e.message
        }
    }

    // Osvežava se na svake 3 s dok je aplikacija otvorena.
    LaunchedEffect(box, resumed) {
        if (!resumed) return@LaunchedEffect
        while (true) {
            refresh()
            delay(3_000)
        }
    }

    fun act(done: String? = null, block: suspend () -> JSONObject?) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val r = block()
                if (r != null && r.has("config")) status = r else refresh()
                if (done != null) message = done
            } catch (e: Exception) {
                message = e.message ?: "Greška"
            }
            busy = false
        }
    }

    val s = status
    val online = s != null && error == null
    val fg = s?.optJSONObject("fg")
    val fgPkg = fg?.optString("pkg")
    val fgHome = fg?.optBoolean("home", true) ?: true
    val screenOn = s?.optBoolean("screenOn", true) ?: false
    val appOpen = online && screenOn && fg != null && !fgHome

    LaunchedEffect(fgPkg) {
        val p = fgPkg ?: return@LaunchedEffect
        if (p !in icons) api.icon(p)?.let { icons[p] = it.asImageBitmap() }
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(3_500)
            message = null
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // ---- Zaglavlje ----
        Text("TVOffZ Remote", color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(if (online) C.Ok else C.Muted)
            Spacer(Modifier.width(8.dp))
            Text(
                if (online) "${box.name} · povezano" else "${box.name} · nije dostupan",
                color = C.Muted,
                fontSize = 14.sp,
            )
        }

        if (unauthorized) {
            Card {
                Text(
                    "Box više ne prepoznaje ovaj telefon (možda je TVOffZ ponovo instaliran). Upari ga ponovo.",
                    color = C.Text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Pill("Upari ponovo", Modifier.fillMaxWidth(), primary = true) { onForget() }
            }
        }

        // ---- Na TV-u sada ----
        Card(title = "NA TV-U SADA") {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val icon = fgPkg?.let { icons[it] }
                Box(
                    Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(C.Surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    if (appOpen && icon != null) {
                        Image(icon, contentDescription = null, modifier = Modifier.size(60.dp))
                    } else {
                        PowerIcon(Modifier.size(32.dp), if (online && screenOn) C.Accent else C.Muted)
                    }
                }
                Spacer(Modifier.height(12.dp))
                val title = when {
                    s == null && error == null -> "Povezujem…"
                    !online -> "Box nije dostupan"
                    !screenOn -> "Box je ugašen"
                    appOpen -> fg!!.optString("label")
                    else -> "Home ekran"
                }
                Text(
                    title,
                    color = C.Text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = if (s == null || !online) {
                    error ?: ""
                } else if (s.optBoolean("lockActive")) {
                    "Aplikacije zaključane do ${s.optString("lockUntil")}"
                } else if (s.has("next")) {
                    val n = s.optInt("nextInDays")
                    val d = when (n) { 0 -> "danas"; 1 -> "sutra"; else -> "za $n dana" }
                    val a = if (s.optJSONObject("config")?.optBoolean("shutdown") == true) "gašenje" else "izlaz na Home"
                    "Sledeće: ${s.optString("next")} ($a, $d)"
                } else {
                    ""
                }
                if (sub.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(sub, color = C.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("Zatvori", Modifier.weight(1f), primary = true, enabled = appOpen && !busy) {
                        act("Aplikacija je zatvorena") { api.post("/close") }
                    }
                    Pill("Blokiraj danas", Modifier.weight(1f), danger = true, enabled = appOpen && !busy) {
                        act("Zatvoreno i blokirano do ponoći") {
                            api.post("/close", JSONObject().put("block", true))
                        }
                    }
                }
            }
        }

        // ---- Gašenje ----
        PowerButton(enabled = online && screenOn && !busy) { confirmSleep = true }
        Text("Ugasi box", color = C.Muted, fontSize = 14.sp)

        val cfg = s?.optJSONObject("config")
        if (cfg != null) {
            fun setCfg(key: String, value: Any) = act { api.post("/config", JSONObject().put(key, value)) }
            val en = online && !busy

            // ---- Raspored ----
            Card(title = "RASPORED") {
                ToggleRow("Uključeno", cfg.optBoolean("enabled"), en) { setCfg("enabled", it) }
                StepperRow(
                    "Vreme",
                    fmt(cfg.optInt("actionMins")),
                    en,
                    onMinus = { setCfg("actionMins", (cfg.optInt("actionMins") + 1440 - 5) % 1440) },
                    onPlus = { setCfg("actionMins", (cfg.optInt("actionMins") + 5) % 1440) },
                )
                val lm = cfg.optInt("lockMins")
                StepperRow(
                    "Zaključano do",
                    if (lm == cfg.optInt("actionMins")) "—" else fmt(lm),
                    en,
                    onMinus = { setCfg("lockMins", (lm + 1440 - 15) % 1440) },
                    onPlus = { setCfg("lockMins", (lm + 15) % 1440) },
                )
                StepperRow(
                    "Odbrojavanje",
                    "${cfg.optInt("secs")} s",
                    en,
                    onMinus = { setCfg("secs", maxOf(10, cfg.optInt("secs") - 10)) },
                    onPlus = { setCfg("secs", minOf(300, cfg.optInt("secs") + 10)) },
                )
                Spacer(Modifier.height(8.dp))
                Segmented("Ugasi box", "Izlaz na Home", cfg.optBoolean("shutdown"), en) { setCfg("shutdown", it) }
                Spacer(Modifier.height(14.dp))
                DayChips(cfg.optInt("days"), en) { i -> setCfg("days", cfg.optInt("days") xor (1 shl i)) }
            }

            // ---- Zaštita ----
            Card(title = "ZAŠTITA") {
                ToggleRow("Zaštita od gašenja", cfg.optBoolean("pinToSleep"), en) { setCfg("pinToSleep", it) }
                ToggleRow("Nastavi poslednju aplikaciju", cfg.optBoolean("resumeLast"), en) { setCfg("resumeLast", it) }
            }

            // ---- Vreme za aplikacije ----
            Card(title = "VREME ZA APLIKACIJE") {
                val apps = s?.optJSONArray("apps") ?: JSONArray()
                if (apps.length() == 0) {
                    Text(
                        "Nijedna aplikacija nema dnevni limit.",
                        color = C.Muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                for (i in 0 until apps.length()) {
                    val a = apps.getJSONObject(i)
                    AppLimitRow(a, en,
                        onLimit = { m -> act { api.post("/limit", JSONObject().put("pkg", a.getString("pkg")).put("mins", m)) } },
                        onUnblock = { act("Otključano do kraja dana") { api.post("/unblock", JSONObject().put("pkg", a.getString("pkg"))) } },
                    )
                }
                Spacer(Modifier.height(10.dp))
                Pill("+ Dodaj aplikaciju", Modifier.fillMaxWidth(), enabled = en) { addApp = true }
            }
        }

        TextButton(onClick = {
            scope.launch { runCatching { api.post("/unpair") } }
            onForget()
        }) { Text("Odspoji ovaj telefon", color = C.Muted) }

        Spacer(Modifier.height(40.dp))
    }

    // ---- Poruka ----
    message?.let { m ->
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(20.dp), contentAlignment = Alignment.BottomCenter) {
            Text(
                m,
                color = C.OnAccent,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(C.Accent)
                    .padding(horizontal = 22.dp, vertical = 14.dp),
            )
        }
    }

    if (confirmSleep) {
        AlertDialog(
            onDismissRequest = { confirmSleep = false },
            containerColor = C.Surface,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Ugasiti box?", color = C.Text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
            text = {
                Text(
                    "Box odlazi u standby. Upališ ga daljinskim.",
                    color = C.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Pill("Ugasi", primary = true) {
                    confirmSleep = false
                    act("Box se gasi") { api.post("/sleep") }
                }
            },
            dismissButton = { TextButton(onClick = { confirmSleep = false }) { Text("Otkaži", color = C.Muted) } },
        )
    }

    if (addApp) {
        AddAppDialog(api, onDismiss = { addApp = false }, onPick = { pkg ->
            addApp = false
            act("Limit 30 min dodat") { api.post("/limit", JSONObject().put("pkg", pkg).put("mins", 30)) }
        })
    }
}

@Composable
fun AppLimitRow(a: JSONObject, enabled: Boolean, onLimit: (Int) -> Unit, onUnblock: () -> Unit) {
    val limit = a.optInt("limit")
    val usedMin = a.optInt("usedSec") / 60
    val blocked = a.optBoolean("blocked")
    val unlocked = a.optBoolean("unlocked")
    val exhausted = blocked || (limit > 0 && !unlocked && a.optInt("usedSec") >= limit * 60)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(C.Surface2)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                a.optString("label"),
                color = C.Text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val state = when {
                blocked -> "blokirano danas"
                unlocked -> "otključano danas"
                exhausted -> "vreme isteklo"
                limit > 0 -> "$usedMin / $limit min"
                else -> "$usedMin min"
            }
            Text(state, color = if (exhausted) C.Danger else C.Muted, fontSize = 14.sp)
        }
        if (limit > 0 && !blocked) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (a.optInt("usedSec").toFloat() / (limit * 60)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (exhausted) C.Danger else C.Accent,
                trackColor = C.Bg,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundStep("‹", enabled) { onLimit(nextStep(limit, -1)) }
            Text(
                if (limit == 0) "Bez limita" else "$limit min dnevno",
                color = C.Text,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            RoundStep("›", enabled) { onLimit(nextStep(limit, +1)) }
        }
        if (exhausted) {
            Spacer(Modifier.height(10.dp))
            Pill("Otključaj do kraja dana", Modifier.fillMaxWidth(), primary = true, enabled = enabled) { onUnblock() }
        }
    }
}

@Composable
fun AddAppDialog(api: BoxApi, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var apps by remember { mutableStateOf<JSONArray?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            apps = api.apps().getJSONArray("apps")
        } catch (e: Exception) {
            error = e.message
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.Surface,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Izaberi aplikaciju", color = C.Text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                val list = apps
                when {
                    error != null -> Text(error!!, color = C.Danger)
                    list == null -> CircularProgressIndicator(color = C.Accent, modifier = Modifier.align(Alignment.CenterHorizontally))
                    else -> for (i in 0 until list.length()) {
                        val a = list.getJSONObject(i)
                        if (a.optInt("limit") > 0) continue
                        Text(
                            a.optString("label"),
                            color = C.Text,
                            fontSize = 16.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onPick(a.getString("pkg")) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Zatvori", color = C.Muted) } },
    )
}
