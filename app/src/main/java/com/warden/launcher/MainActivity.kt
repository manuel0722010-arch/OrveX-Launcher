package com.warden.launcher

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

private val Purple = Color(0xFF8B5CF6)

object Mc {
    val versions = mutableStateListOf<Pair<String, String>>()
    var status by mutableStateOf("")
    var progress by mutableFloatStateOf(0f)
    var busy by mutableStateOf(false)
    var tick by mutableIntStateOf(0)
    var selected by mutableStateOf("")

    private fun get(u: String) = URL(u).openStream().bufferedReader().use { it.readText() }

    fun root(ctx: Context) = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "minecraft")

    fun installed(ctx: Context, id: String) = File(root(ctx), "versions/$id/$id.done").exists()

    fun loadVersions() {
        if (versions.isNotEmpty()) return
        Thread {
            try {
                val arr = JSONObject(get("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")).getJSONArray("versions")
                val list = ArrayList<Pair<String, String>>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (o.getString("type") == "release") list.add(o.getString("id") to o.getString("url"))
                }
                versions.addAll(list)
                if (selected.isEmpty() && list.isNotEmpty()) selected = list[0].first
                status = ""
            } catch (e: Exception) {
                status = "Sin conexión: ${e.message}"
            }
        }.start()
    }

    private fun allowed(l: JSONObject): Boolean {
        val r = l.optJSONArray("rules") ?: return true
        var ok = false
        for (i in 0 until r.length()) {
            val x = r.getJSONObject(i)
            val os = x.optJSONObject("os")?.optString("name")
            if (os == null || os == "linux") ok = x.getString("action") == "allow"
        }
        return ok
    }

    private fun fetch(u: String, f: File) {
        if (f.exists() && f.length() > 0) return
        f.parentFile?.mkdirs()
        val tmp = File(f.path + ".tmp")
        URL(u).openStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        tmp.renameTo(f)
    }

    fun download(ctx: Context, id: String, vurl: String) {
        if (busy) return
        busy = true
        progress = 0f
        status = "Preparando $id..."
        val root = root(ctx)
        Thread {
            try {
                val dir = File(root, "versions/$id").apply { mkdirs() }
                val vtext = get(vurl)
                File(dir, "$id.json").writeText(vtext)
                val vj = JSONObject(vtext)
                val jobs = ArrayList<Pair<String, File>>()
                jobs.add(vj.getJSONObject("downloads").getJSONObject("client").getString("url") to File(dir, "$id.jar"))
                val libs = vj.getJSONArray("libraries")
                for (i in 0 until libs.length()) {
                    val l = libs.getJSONObject(i)
                    if (!allowed(l)) continue
                    val a = l.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
                    jobs.add(a.getString("url") to File(root, "libraries/" + a.getString("path")))
                }
                val ai = vj.getJSONObject("assetIndex")
                val aid = ai.getString("id")
                val atext = get(ai.getString("url"))
                File(root, "assets/indexes").mkdirs()
                File(root, "assets/indexes/$aid.json").writeText(atext)
                val objs = JSONObject(atext).getJSONObject("objects")
                for (k in objs.keys()) {
                    val h = objs.getJSONObject(k).getString("hash")
                    jobs.add("https://resources.download.minecraft.net/${h.take(2)}/$h" to File(root, "assets/objects/${h.take(2)}/$h"))
                }
                val done = AtomicInteger(0)
                val fail = AtomicInteger(0)
                val pool = Executors.newFixedThreadPool(6)
                pool.invokeAll(jobs.map { (u, f) ->
                    Callable<Unit> {
                        try { fetch(u, f) } catch (e: Exception) { fail.incrementAndGet() }
                        val d = done.incrementAndGet()
                        progress = d / jobs.size.toFloat()
                        status = "Descargando $id: $d/${jobs.size}"
                    }
                })
                pool.shutdown()
                if (fail.get() == 0) {
                    File(dir, "$id.done").writeText("ok")
                    status = "Minecraft $id descargado"
                } else {
                    status = "Fallaron ${fail.get()} archivos, intenta de nuevo"
                }
            } catch (e: Exception) {
                status = "Error: ${e.message}"
            }
            busy = false
            tick++
        }.start()
    }
}

object Account {
    var name by mutableStateOf("")
    var premium by mutableStateOf(false)

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("account", Context.MODE_PRIVATE)
        name = p.getString("name", "") ?: ""
        premium = p.getBoolean("premium", false)
    }

    fun save(ctx: Context, n: String, prem: Boolean) {
        ctx.getSharedPreferences("account", Context.MODE_PRIVATE)
            .edit().putString("name", n).putBoolean("premium", prem).apply()
        name = n
        premium = prem
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences("account", Context.MODE_PRIVATE).edit().clear().apply()
        name = ""
        premium = false
    }

    fun valid(n: String) = Regex("^[A-Za-z0-9_]{3,16}$").matches(n)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        Account.load(this)
        Mc.loadVersions()
        setContent {
            var stage by remember { mutableIntStateOf(0) }
            Crossfade(targetState = stage, animationSpec = tween(500), label = "stage") { s ->
                when {
                    s == 0 -> SplashScreen { stage = 1 }
                    s == 1 -> EnterScreen { stage = 2 }
                    Account.name.isEmpty() -> LoginScreen()
                    else -> App()
                }
            }
        }
    }
}

@Composable
fun Glass(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val s = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(s)
            .background(Color(0x26FFFFFF))
            .border(1.dp, Color(0x66FFFFFF), s)
            .padding(16.dp),
        content = content
    )
}

@Composable
fun NavItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val s = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(s)
            .background(if (selected) Purple.copy(alpha = 0.55f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) { Text(label, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun App() {
    var tab by remember { mutableIntStateOf(0) }
    MaterialTheme(colorScheme = darkColorScheme(primary = Purple)) {
        Surface(color = Color.Black, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                Image(
                    painterResource(R.drawable.bg_forest), null,
                    Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                )
                Box(Modifier.fillMaxSize().background(Color(0x55000000)))
                Row(
                    Modifier.fillMaxSize().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Glass(Modifier.width(180.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        Image(
                            painterResource(R.drawable.logo_rz), null,
                            Modifier.size(64.dp).clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("RZ Launcher", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(Account.name + if (Account.premium) " · Premium" else " · Offline", fontSize = 12.sp)
                        Spacer(Modifier.height(16.dp))
                        NavItem("Jugar", tab == 0) { tab = 0 }
                        NavItem("Versiones", tab == 1) { tab = 1 }
                        NavItem("Ajustes", tab == 2) { tab = 2 }
                        NavItem("Prueba Java", tab == 3) { tab = 3 }
                    }
                    Glass(Modifier.weight(1f).fillMaxHeight()) {
                        when (tab) {
                            0 -> PlayScreen()
                            1 -> VersionsScreen()
                            2 -> SettingsScreen()
                            else -> JavaScreen()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlayScreen() {
    val ctx = LocalContext.current
    val ready = Mc.tick >= 0 && Mc.selected.isNotEmpty() && Mc.installed(ctx, Mc.selected)
    Text("Jugar", fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Text(if (Mc.selected.isEmpty()) "Cargando versiones..." else "Versión: Minecraft ${Mc.selected}")
    Text(if (ready) "Lista para jugar" else "Aún no descargada (ve a Versiones)")
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = {
            Mc.status = if (!ready) "Primero descarga ${Mc.selected} en Versiones"
            else "Los archivos están listos. El motor para abrir el juego es la Fase 3."
        },
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) { Text("JUGAR", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    Spacer(Modifier.height(12.dp))
    if (Mc.busy) LinearProgressIndicator(progress = { Mc.progress }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    Text(Mc.status)
}

@Composable
fun VersionsScreen() {
    val ctx = LocalContext.current
    val t = Mc.tick
    Text("Versiones", fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Text(if (Mc.busy || Mc.status.isNotEmpty()) Mc.status else "Toca Descargar en la que quieras")
    if (Mc.busy) LinearProgressIndicator(progress = { Mc.progress }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Mc.versions) { (id, url) ->
            val inst = t >= 0 && Mc.installed(ctx, id)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x1AFFFFFF)).padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Minecraft $id", fontWeight = FontWeight.SemiBold)
                if (inst) Button(onClick = { Mc.selected = id }) { Text(if (Mc.selected == id) "Elegida" else "Elegir") }
                else Button(enabled = !Mc.busy, onClick = { Mc.selected = id; Mc.download(ctx, id, url) }) { Text("Descargar") }
            }
        }
    }
}

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    var lowRes by remember { mutableStateOf(true) }
    var lowRender by remember { mutableStateOf(true) }
    Text("Ajustes", fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Resolución reducida"); Switch(lowRes, { lowRes = it })
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Distancia de render baja"); Switch(lowRender, { lowRender = it })
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = { Account.clear(ctx) }) { Text("Cambiar cuenta") }
    Spacer(Modifier.height(8.dp))
    Text("Estos ajustes se aplicarán cuando el juego pueda abrirse (Fase 3).")
}

@Composable
fun LoginScreen() {
    val ctx = LocalContext.current
    var n by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    MaterialTheme(colorScheme = darkColorScheme(primary = Purple)) {
        Surface(color = Color.Black, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Image(
                    painterResource(R.drawable.bg_forest), null,
                    Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                )
                Box(Modifier.fillMaxSize().background(Color(0x55000000)))
                Glass(Modifier.width(420.dp)) {
                    Text("Bienvenido a RZ Launcher", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = n,
                        onValueChange = { n = it.take(16) },
                        label = { Text("Nombre de Minecraft") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (Account.valid(n)) Account.save(ctx, n, false)
                            else msg = "Usa de 3 a 16 letras, números o _"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Entrar sin premium") }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { msg = "El inicio con cuenta Microsoft (premium) llega en la Fase 3" },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Entrar con Microsoft (premium)") }
                    Spacer(Modifier.height(6.dp))
                    Text(msg, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun JavaScreen() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { JavaTest.loadPrevious(ctx) }
    Text("Prueba de Java", fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Button(enabled = !JavaTest.running, onClick = { JavaTest.run(ctx) }) {
        Text(if (JavaTest.running) "Trabajando..." else "Probar Java")
    }
    Spacer(Modifier.height(8.dp))
    Column(Modifier.fillMaxWidth().heightIn(max = 230.dp).verticalScroll(rememberScrollState())) {
        Text(JavaTest.log, fontSize = 12.sp)
    }
}

@Composable
fun SplashScreen(onDone: () -> Unit) {
    var go by remember { mutableStateOf(false) }
    val a by animateFloatAsState(if (go) 1f else 0f, tween(900), label = "a")
    val sc by animateFloatAsState(if (go) 1f else 0.7f, tween(900), label = "sc")
    val prog by animateFloatAsState(if (go) 1f else 0f, tween(2200), label = "prog")
    LaunchedEffect(Unit) {
        go = true
        delay(2500)
        onDone()
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Purple)) {
        Surface(color = Color.Black, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer { alpha = a; scaleX = sc; scaleY = sc }
                ) {
                    Image(
                        painterResource(R.drawable.logo_rz), null,
                        Modifier.size(110.dp).clip(RoundedCornerShape(24.dp))
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("RZ Launcher", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.fillMaxSize().padding(bottom = 32.dp), contentAlignment = Alignment.BottomCenter) {
                    LinearProgressIndicator(
                        progress = { prog },
                        modifier = Modifier.width(220.dp),
                        color = Purple,
                        trackColor = Color(0x33FFFFFF)
                    )
                }
            }
        }
    }
}

@Composable
fun EnterScreen(onEnter: () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Purple)) {
        Surface(color = Color.Black, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Image(
                    painterResource(R.drawable.bg_forest), null,
                    Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                )
                Box(Modifier.fillMaxSize().background(Color(0x66000000)))
                Glass(Modifier.width(380.dp)) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painterResource(R.drawable.logo_rz), null,
                            Modifier.size(72.dp).clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("RZ Launcher", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text("Minecraft Java en tu celular", fontSize = 13.sp)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onEnter, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                            Text("ENTRAR", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(
                    "Usa componentes de PojavLauncher (LGPL-3.0)",
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)
                )
            }
        }
    }
}
