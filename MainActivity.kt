package com.sonic.app

import android.Manifest
import android.bluetooth.*
import android.content.Intent
import android.media.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

data class Dev(val name: String, val label: String, val preset: String, val battery: Int? = null)

fun kind(n: String): Dev {
    val s = n.lowercase()
    return when {
        Regex("bud|pod|tws|airdots|earphone|wf-|liberty").containsMatchIn(s) -> Dev(n, "Tai nghe true wireless", "Cân bằng")
        Regex("head|wh-|qc|tune|studio|solo|jabra|elite").containsMatchIn(s) -> Dev(n, "Tai nghe chụp tai", "Cân bằng")
        Regex("speaker|boom|flip|charge|xtreme|soundlink|echo|loa|jbl|bar").containsMatchIn(s) -> Dev(n, "Loa Bluetooth", "Bass mạnh")
        else -> Dev(n, "Thiết bị âm thanh", "Cân bằng")
    }
}

class MainActivity : ComponentActivity() {
    private var dev by mutableStateOf<Dev?>(null)
    private var playing by mutableStateOf(false)
    private var keep by mutableStateOf(SonicService.running)
    private var mp: MediaPlayer? = null
    private lateinit var am: AudioManager

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        Fx.init(this)
        am = getSystemService(AudioManager::class.java)
        val perms = buildList { if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT); if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }.launch(perms.toTypedArray())
        val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u?.let { play(it) } }
        am.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(a: Array<out AudioDeviceInfo>) = refresh()
            override fun onAudioDevicesRemoved(a: Array<out AudioDeviceInfo>) = refresh()
        }, null)
        setContent {
            SonicTheme {
                SonicApp(dev, playing, keep, { on ->
                    keep = on
                    val i = Intent(this, SonicService::class.java)
                    if (on) ContextCompat.startForegroundService(this, i) else stopService(i)
                }, { picker.launch(arrayOf("audio/*")) }, { stop() })
            }
        }
    }

    override fun onResume() { super.onResume(); keep = SonicService.running; refresh() }

    private fun battery(addr: String?): Int? = try {
        val d = getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(addr)
        (BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(d) as Int).takeIf { it in 0..100 }
    } catch (_: Throwable) { null }

    // 7 = SCO, 8 = A2DP, 26 = BLE headset, 27 = BLE speaker
    private fun refresh() {
        val d = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type in setOf(7, 8, 26, 27) }
        val n = d?.productName?.toString()
        if (n == null) { dev = null; Fx.deviceName = ""; return }
        val k = kind(n).copy(battery = battery(d.address))
        if (n != dev?.name) Fx.load(n, k.preset)
        dev = k; Fx.deviceName = n
    }

    private fun play(u: Uri) {
        stop()
        mp = MediaPlayer().apply { setDataSource(this@MainActivity, u); isLooping = true; prepare(); Fx.attach(audioSessionId); start() }
        playing = true
    }

    private fun stop() { mp?.let { Fx.release(it.audioSessionId); it.release() }; mp = null; playing = false }
    override fun onDestroy() { stop(); super.onDestroy() }
}

private val Dark = darkColorScheme(primary = Color(0xFFFFB48A), onPrimary = Color(0xFF2A1408), secondary = Color(0xFF8EF0D0), onSecondary = Color(0xFF07281F),
    background = Color(0xFF1B1530), surface = Color(0xFF1B1530), onSurface = Color(0xFFF1ECFF), onSurfaceVariant = Color(0xFFA99FCC),
    surfaceContainer = Color(0xFF2A2147), surfaceContainerHigh = Color(0xFF362B5C), primaryContainer = Color(0xFF5A3550), onPrimaryContainer = Color(0xFFFFDCCB))
private val Light = lightColorScheme(primary = Color(0xFFB5501F), secondary = Color(0xFF0F9A76), background = Color(0xFFF3EFFF), surface = Color(0xFFF3EFFF))

@Composable
fun SonicTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme(); val ctx = LocalContext.current
    val cs = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark else -> Light
    }
    MaterialTheme(colorScheme = cs, content = content)
}

@Composable
fun SonicApp(dev: Dev?, playing: Boolean, keep: Boolean, onKeep: (Boolean) -> Unit, onPick: () -> Unit, onStop: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val c = MaterialTheme.colorScheme; val h = LocalHapticFeedback.current
    Scaffold(containerColor = c.background, bottomBar = {
        NavigationBar(containerColor = c.surfaceContainer) {
            listOf("🎧" to "Thiết bị", "🎚" to "Chỉnh âm", "▶" to "Nghe thử").forEachIndexed { i, (e, l) ->
                NavigationBarItem(tab == i, { tab = i; h.performHapticFeedback(HapticFeedbackType.TextHandleMove) }, { Text(e, fontSize = 20.sp) }, label = { Text(l) })
            }
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (tab) {
                0 -> item { Stage(Modifier.fillParentMaxHeight(), dev, keep, onKeep) { tab = 1 } }
                1 -> {
                    item {
                        Tile(Modifier.fillMaxWidth(), RoundedCornerShape(12.dp, 36.dp, 36.dp, 36.dp), c.surfaceContainer) {
                            Curve()
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                Fx.levels.forEachIndexed { i, v ->
                                    val f = Fx.freqs[i]
                                    VBand(v, if (f >= 1000) "%.1f".format(f / 1000f).removeSuffix(".0") + "k" else "$f", { Fx.setBand(i, it) }, { Fx.save() })
                                }
                            }
                        }
                    }
                    item {
                        Tile(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp, 36.dp, 12.dp, 36.dp), c.surfaceContainer) {
                            Text("Hồ sơ cho ${dev?.name ?: "thiết bị"}", color = c.onSurfaceVariant, fontSize = 13.sp)
                            var adding by remember { mutableStateOf(false) }
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Fx.slots.forEach { s -> FilterChip(Fx.slot == s, { h.performHapticFeedback(HapticFeedbackType.LongPress); Fx.selectSlot(s) }, { Text(s) }) }
                                AssistChip({ adding = true }, { Text("+ Thêm") })
                                if (Fx.slots.size > 1) AssistChip({ Fx.delSlot(Fx.slot) }, { Text("Xóa hồ sơ này") })
                            }
                            if (adding) NameDialog({ adding = false }) { Fx.addSlot(it); adding = false }
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Fx.PRESETS.keys.forEach { p ->
                                    FilterChip(Fx.preset == p, { h.performHapticFeedback(HapticFeedbackType.LongPress); Fx.applyPreset(p); Fx.save() }, { Text(p) })
                                }
                            }
                            FxSlider("Bass sâu", Fx.bass / 10f) { Fx.setFx(b = (it * 10).toInt()) }
                            FxSlider("Âm to rõ", Fx.loud / 30f) { Fx.setFx(l = (it * 30).toInt()) }
                            FxSlider("Âm không gian", Fx.spatial / 10f) { Fx.setFx(s = (it * 10).toInt()) }
                        }
                    }
                }
                else -> item {
                    Tile(Modifier.fillMaxWidth(), RoundedCornerShape(40.dp), c.surfaceContainer) {
                        Pulse(playing)
                        Text(if (playing) "Đang phát qua ${dev?.name ?: "loa máy"}" else "Chọn một bài để nghe thử bộ chỉnh âm", color = c.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onPick) { Text("Chọn bài nhạc") }
                            if (playing) FilledTonalButton(onStop) { Text("Dừng") }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Muốn chỉnh Spotify, YouTube Music...: mở app đó, vào cài đặt âm thanh và chọn bộ chỉnh âm hệ thống (nếu app hỗ trợ).", color = c.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun Tile(m: Modifier, shape: RoundedCornerShape, bg: Color, content: @Composable ColumnScope.() -> Unit) =
    Column(m.clip(shape).background(bg).padding(18.dp), content = content)

@Composable
fun Hero(dev: Dev?) {
    val c = MaterialTheme.colorScheme
    Tile(Modifier.fillMaxWidth(), RoundedCornerShape(44.dp, 44.dp, 44.dp, 12.dp), c.surfaceContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (dev != null) c.secondary else c.onSurfaceVariant))
            Spacer(Modifier.width(8.dp))
            Text(if (dev != null) "Đang kết nối" else "Chưa có thiết bị", color = c.onSurfaceVariant, fontSize = 14.sp)
        }
        Text(dev?.name ?: "Kết nối tai nghe hoặc loa", fontSize = 38.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, color = c.onSurface, modifier = Modifier.padding(top = 12.dp))
        Text(dev?.label ?: "Ghép đôi trong Cài đặt Bluetooth, Sonic tự nhận diện bất kể hãng nào.", color = c.onSurfaceVariant, fontSize = 14.sp)
    }
}

@Composable
fun Ring(p: Int?) {
    val c = MaterialTheme.colorScheme; val track = c.surfaceContainer; val col = c.secondary
    val a by animateFloatAsState((p ?: 0) / 100f, spring(0.7f, Spring.StiffnessLow), label = "bat")
    Box(Modifier.size(84.dp), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = Stroke(10.dp.toPx(), cap = StrokeCap.Round)
            drawArc(track, 0f, 360f, false, style = s); drawArc(col, -90f, 360f * a, false, style = s)
        }
        Text(if (p != null) "$p%" else "—", color = c.onSurface, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
    }
}

@Composable
fun Pulse(on: Boolean) {
    val c = MaterialTheme.colorScheme
    val s by rememberInfiniteTransition(label = "pulse").animateFloat(1f, 1.3f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "s")
    Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) {
        Box(Modifier.size(64.dp).scale(if (on) s else 1f).clip(CircleShape).background(c.primary.copy(alpha = .25f)))
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (on) c.primary else c.onSurfaceVariant))
    }
}

@Composable
fun FxSlider(label: String, v: Float, on: (Float) -> Unit) {
    Column {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        Slider(v, on, valueRange = 0f..100f, onValueChangeFinished = { Fx.save() })
    }
}

@Composable
fun Curve() {
    val c = MaterialTheme.colorScheme; val ac = c.primary; val tx = c.onSurface; val bg = c.surfaceContainerHigh; val hi = Fx.hi.toFloat()
    val lv = Fx.levels.map { animateFloatAsState(it.toFloat(), spring(0.55f, Spring.StiffnessMediumLow), label = "b").value }
    Canvas(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(24.dp)).background(bg)) {
        val n = lv.size
        val pts = lv.mapIndexed { i, v -> Offset(i * size.width / (n - 1).coerceAtLeast(1), size.height / 2 - v / hi * size.height * .4f) }
        drawLine(tx.copy(alpha = .2f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2f)
        val p = Path().apply {
            moveTo(0f, pts[0].y); lineTo(pts[0].x, pts[0].y)
            for (i in 1 until n) { val mx = (pts[i - 1].x + pts[i].x) / 2; cubicTo(mx, pts[i - 1].y, mx, pts[i].y, pts[i].x, pts[i].y) }
            lineTo(size.width, pts.last().y)
        }
        drawPath(Path().apply { addPath(p); lineTo(size.width, size.height); lineTo(0f, size.height); close() }, Brush.verticalGradient(listOf(ac.copy(alpha = .4f), Color.Transparent)))
        drawPath(p, ac, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        pts.forEach { drawCircle(tx, 6.dp.toPx(), it); drawCircle(ac, 3.5.dp.toPx(), it) }
    }
}

@Composable
fun VBand(v: Int, label: String, onChange: (Int) -> Unit, onDone: () -> Unit) {
    val c = MaterialTheme.colorScheme; val ac = c.primary; val tr = c.surfaceContainerHigh; val tx = c.onSurface; val h = LocalHapticFeedback.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("%+.0f".format(v / 100f), color = ac, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Canvas(Modifier.width(44.dp).height(170.dp).pointerInput(Unit) {
            fun set(y: Float) { val f = 1f - (y / size.height).coerceIn(0f, 1f); onChange((Fx.lo + f * (Fx.hi - Fx.lo)).toInt()) }
            detectVerticalDragGestures(onDragStart = { h.performHapticFeedback(HapticFeedbackType.TextHandleMove); set(it.y) }, onDragEnd = onDone) { ch, _ -> set(ch.position.y) }
        }) {
            val cx = size.width / 2; val f = (v - Fx.lo).toFloat() / (Fx.hi - Fx.lo); val y = size.height * (1 - f); val w = 12.dp.toPx()
            drawRoundRect(tr, Offset(cx - w / 2, 0f), Size(w, size.height), CornerRadius(w / 2))
            drawRoundRect(ac, Offset(cx - w / 2, minOf(y, size.height / 2)), Size(w, kotlin.math.abs(y - size.height / 2)), CornerRadius(w / 2))
            drawCircle(tx, 12.dp.toPx(), Offset(cx, y)); drawCircle(ac, 7.dp.toPx(), Offset(cx, y))
        }
        Text(label, color = c.onSurfaceVariant, fontSize = 12.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Stage(m: Modifier, dev: Dev?, keep: Boolean, onKeep: (Boolean) -> Unit, toEq: () -> Unit) {
    val c = MaterialTheme.colorScheme; val has = dev != null
    fun st(on: Boolean) = if (!has) "Chờ thiết bị" else if (on) "Đang bật" else "Chờ bật"
    Column(m.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        DeviceArt(dev?.label, has)
        Text(dev?.name ?: "Đang chờ thiết bị", fontSize = 30.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, color = c.onSurface)
        Text(if (dev != null) "Đang kết nối · ${dev.label}" else "Ghép đôi tai nghe hoặc loa trong Cài đặt Bluetooth", color = c.onSurfaceVariant, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("EQ · ${Fx.preset}", st(true), has, toEq)
            Pill("Bass sâu", st(Fx.bass > 0), has && Fx.bass > 0) { if (has) { Fx.setFx(b = if (Fx.bass > 0) 0 else 500); Fx.save() } }
            Pill("Âm to rõ", st(Fx.loud > 0), has && Fx.loud > 0) { if (has) { Fx.setFx(l = if (Fx.loud > 0) 0 else 1500); Fx.save() } }
            Pill("Âm không gian", st(Fx.spatial > 0), has && Fx.spatial > 0) { if (has) { Fx.setFx(s = if (Fx.spatial > 0) 0 else 600); Fx.save() } }
            Pill("Chạy nền", if (keep) "Đang bật" else "Chờ bật", keep) { onKeep(!keep) }
            dev?.battery?.let { Pill("Pin", "$it%", true, null) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun Pill(name: String, state: String, on: Boolean, onClick: (() -> Unit)?) {
    val c = MaterialTheme.colorScheme; val sh = RoundedCornerShape(16.dp)
    Column(Modifier.clip(sh).background(if (on) c.secondary.copy(alpha = .18f) else Color.Transparent)
        .border(1.dp, if (on) c.secondary else c.onSurfaceVariant.copy(alpha = .4f), sh)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(12.dp, 7.dp)) {
        Text(name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) c.onSurface else c.onSurfaceVariant)
        Text(state, fontSize = 10.sp, color = if (on) c.secondary else c.onSurfaceVariant)
    }
}

/** Hình thiết bị vẽ bằng vector: tai nghe chụp tai, true wireless hoặc loa. Đang chờ = nét đứt. */
@Composable
fun DeviceArt(label: String?, on: Boolean) {
    val c = MaterialTheme.colorScheme; val ac = c.primary; val body = c.surfaceContainerHigh; val sg = c.secondary
    val line = if (on) ac else c.onSurfaceVariant
    val g by rememberInfiniteTransition(label = "art").animateFloat(.9f, 1.12f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "g")
    Canvas(Modifier.size(280.dp)) {
        val w = size.width
        drawCircle(Brush.radialGradient(listOf(ac.copy(alpha = if (on) .35f else .14f), Color.Transparent), center, w / 2 * g), w / 2 * g, center)
        val dash = if (on) null else PathEffect.dashPathEffect(floatArrayOf(18f, 14f))
        val st = Stroke(6.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash)
        fun rr(x: Float, y: Float, a: Float, b: Float, r: Float) {
            if (on) drawRoundRect(body, Offset(w * x, w * y), Size(w * a, w * b), CornerRadius(w * r))
            drawRoundRect(line, Offset(w * x, w * y), Size(w * a, w * b), CornerRadius(w * r), style = st)
        }
        fun ring(x: Float, y: Float, r: Float, dot: Boolean) {
            if (on) drawCircle(body, w * r, Offset(w * x, w * y))
            drawCircle(line, w * r, Offset(w * x, w * y), style = st)
            if (on && dot) drawCircle(sg, w * r * .35f, Offset(w * x, w * y))
        }
        when {
            label?.contains("true wireless") == true -> for (d in listOf(-1, 1)) {
                val cx = .5f + d * .2f
                rr(cx - .04f + d * .08f, .4f, .08f, .32f, .04f); ring(cx, .38f, .12f, true)
            }
            label?.contains("Loa") == true -> { rr(.27f, .12f, .46f, .76f, .12f); ring(.5f, .28f, .07f, true); ring(.5f, .6f, .15f, true) }
            else -> {
                drawArc(line, 180f, 180f, false, Offset(w * .2f, w * .16f), Size(w * .6f, w * .6f), style = Stroke(14.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
                rr(.14f, .44f, .2f, .34f, .08f); rr(.66f, .44f, .2f, .34f, .08f)
                if (on) { drawCircle(sg, w * .035f, Offset(w * .24f, w * .61f)); drawCircle(sg, w * .035f, Offset(w * .76f, w * .61f)) }
            }
        }
    }
}

@Composable
fun NameDialog(onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var t by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Tên hồ sơ mới") },
        text = { OutlinedTextField(t, { t = it.take(16) }, singleLine = true, placeholder = { Text("Ví dụ: Chơi game") }) },
        confirmButton = { TextButton({ onOk(t) }) { Text("Thêm") } },
        dismissButton = { TextButton(onDismiss) { Text("Hủy") } })
}
