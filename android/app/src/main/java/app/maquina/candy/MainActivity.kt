@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.maquina.candy

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BG = Color(0xFF0D1117)
private val CARD = Color(0xFF1B212B)
private val CARD2 = Color(0xFF232B37)
private val LINE = Color(0xFF2C3644)
private val TX = Color(0xFFEEF2F7)
private val MU = Color(0xFF8B97A8)
private val AC = Color(0xFFFF6A3D)
private val AC2 = Color(0xFFFFB347)
private val OK = Color(0xFF35D0A0)
private val BAD = Color(0xFFFF5D6C)

private val scheme = darkColorScheme(
    primary = AC, onPrimary = Color.White, secondary = AC2, background = BG, onBackground = TX,
    surface = CARD, onSurface = TX, surfaceVariant = CARD2, onSurfaceVariant = MU, outline = LINE,
)

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = scheme) { AppRoot(vm) }
        }
    }
}

@Composable
private fun AppRoot(vm: MainViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // O estado so e lido com a app aberta: 2 s durante um ciclo, 30 s em repouso. Em segundo plano nao le nada.
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.refresh()
                val running = vm.view.mode == Mode.RUNNING || vm.view.mode == Mode.PAUSED
                delay(if (running) 2_000L else 30_000L)
            }
        }
    }

    Scaffold(
        containerColor = BG,
        bottomBar = {
            NavigationBar(containerColor = CARD) {
                val items = listOf("Estado" to "●", "Guiada" to "✦", "Programas" to "☰", "Definições" to "⚙")
                items.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Text(icon, fontSize = 20.sp) }, label = { Text(label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AC, selectedTextColor = AC, unselectedIconColor = MU, unselectedTextColor = MU, indicatorColor = CARD2,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (tab) {
                0 -> StatusScreen(vm, onGo = { tab = it })
                1 -> GuidedScreen(vm)
                2 -> ProgramsScreen(vm)
                else -> SettingsScreen(vm)
            }
            vm.busy?.let { BusyOverlay(it) }
            vm.message?.let { msg ->
                AlertDialog(
                    onDismissRequest = { vm.message = null },
                    confirmButton = { TextButton(onClick = { vm.message = null }) { Text("OK", color = AC) } },
                    text = { Text(msg) }, containerColor = CARD, textContentColor = TX,
                )
            }
        }
    }
}

@Composable
private fun BusyOverlay(text: String) {
    Box(Modifier.fillMaxSize().background(Color(0xBB000000)), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 18.sp)
    }
}

private fun fmtHm(sec: Int): String {
    val m = (sec + 59) / 60
    return "%d:%02d".format(m / 60, m % 60)
}

private fun fmtClock(sec: Int): String {
    val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

@Composable
private fun Card(modifier: Modifier = Modifier, border: Color = LINE, content: @Composable () -> Unit) {
    Surface(modifier, color = CARD, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, border)) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Surface(
        Modifier.heightIn(min = 40.dp).clickable(onClick = onClick),
        color = if (on) AC else CARD2, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, if (on) AC else LINE),
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(text, color = if (on) Color.White else TX, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp)
        }
    }
}

@Composable
private fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AC, contentColor = Color.White),
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

@Composable
private fun SecondaryButton(text: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, LINE),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = CARD2, contentColor = if (danger) BAD else TX),
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), color = MU, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

// ---- Estado --------------------------------------------------------------------------------------------------------

@Composable
private fun StatusScreen(vm: MainViewModel, onGo: (Int) -> Unit) {
    val v = vm.view
    var confirmStop by remember { mutableStateOf(false) }
    val running = v.mode == Mode.RUNNING || v.mode == Mode.PAUSED
    val remNow = v.remainingSec // so muda numa leitura da maquina
    val hms = SimpleDateFormat("HH:mm", Locale("pt", "PT"))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Candy Lava e Seca", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Surface(color = CARD2, shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.padding(horizontal = 11.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (v.online) OK else BAD))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        (if (v.online) "Ligada" else "Sem ligação") + if (vm.lastReadMs > 0L) " · " + hms.format(Date(vm.lastReadMs)) else "",
                        fontSize = 12.sp,
                    )
                }
            }
        }
        if (v.problem.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Surface(color = Color(0x22FFB347), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, AC2)) {
                Text("⚠ ${v.problem}", color = AC2, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
            }
        }
        if (running) {
            val total = maxOf(vm.totalSec, v.remainingSec, 1)
            val progress = 1f - remNow.toFloat() / total
            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(260.dp)) {
                    val stroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                    val inset = 7.dp.toPx()
                    val sz = Size(size.width - inset * 2, size.height - inset * 2)
                    drawArc(CARD2, -90f, 360f, false, Offset(inset, inset), sz, style = stroke)
                    drawArc(Brush.sweepGradient(listOf(AC, AC2, AC)), -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), sz, style = stroke)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(fmtHm(remNow), fontSize = 46.sp, fontWeight = FontWeight.Bold)
                    Text(v.programName, color = MU, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.width(190.dp))
                    Spacer(Modifier.height(6.dp))
                    Surface(color = Color(0x22FF6A3D), shape = RoundedCornerShape(12.dp)) {
                        Text(v.phase, color = AC2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    }
                }
            }
            Text(
                "Fim estimado às " + SimpleDateFormat("HH:mm", Locale("pt", "PT")).format(Date((if (vm.lastReadMs > 0L) vm.lastReadMs else System.currentTimeMillis()) + remNow * 1000L)),
                color = MU, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("Temperatura", if (v.temp > 0) "${v.temp}°" else "—", Modifier.weight(1f))
                Stat("Centrifugação", if (v.spin > 0) "${v.spin}" else "—", Modifier.weight(1f))
                Stat("Secagem", if (v.dry in 1..3) DRY_LABELS[v.dry] else "—", Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (v.mode == Mode.RUNNING) SecondaryButton("Pausa", Modifier.weight(1f)) { vm.pause() }
                else PrimaryButton("Retomar", Modifier.weight(1f)) { vm.resume() }
                SecondaryButton("Parar", Modifier.weight(1f), danger = true) { confirmStop = true }
            }
            if (vm.endAtMs != 0L) {
                Text("Aviso de fim ativo (cerca das ${SimpleDateFormat("HH:mm", Locale("pt", "PT")).format(Date(vm.endAtMs))}).", color = MU, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
            }
        } else {
            Spacer(Modifier.height(24.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🫧", fontSize = 56.sp)
                    Text(if (v.mode == Mode.END) "Ciclo terminado" else "Máquina livre", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Escolha um programa ou peça uma lavagem guiada.", color = MU, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp))
                    PrimaryButton("Ver programas", Modifier.fillMaxWidth()) { onGo(2) }
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Lavagem guiada", Modifier.fillMaxWidth()) { onGo(1) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SecondaryButton("↻ Refrescar", Modifier.fillMaxWidth()) { vm.reload() }
    }
    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            confirmButton = { TextButton(onClick = { confirmStop = false; vm.stopCycle() }) { Text("Parar", color = BAD) } },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Cancelar", color = MU) } },
            title = { Text("Parar o ciclo?") }, text = { Text("A máquina interrompe o ciclo em curso.") },
            containerColor = CARD, titleContentColor = TX, textContentColor = TX,
        )
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Surface(modifier, color = CARD, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, LINE)) {
        Column(Modifier.padding(10.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, color = MU, fontSize = 11.sp, maxLines = 1)
        }
    }
}

// ---- Programas -----------------------------------------------------------------------------------------------------

@Composable
private fun ProgramsScreen(vm: MainViewModel) {
    var group by remember { mutableStateOf<Group?>(null) }
    var open by remember { mutableStateOf<Program?>(null) }
    val list = PROGRAMS.filter { group == null || it.group == group }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Text("Todos os ciclos", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Todos", group == null) { group = null }
            Group.entries.forEach { g -> Chip(g.label, group == g) { group = g } }
        }
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(list) { p ->
                Surface(Modifier.clickable { open = p }, color = CARD, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, LINE)) {
                    Column(Modifier.padding(12.dp).heightIn(min = 84.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Text(p.icon, fontSize = 22.sp)
                        Text(p.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            (if (p.temps.isNotEmpty()) "${p.temps.first()}–${p.temps.last()}° · " else "") + fmtDur(p.base.toDouble()),
                            color = MU, fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
    open?.let { p -> ProgramSheet(p, defaultOptions(p), onDismiss = { open = null }, onStart = { vm.startCycle(it); open = null }) }
}

@Composable
private fun ProgramSheet(prog: Program, initial: Options, onDismiss: () -> Unit, onStart: (Options) -> Unit) {
    var o by remember { mutableStateOf(initial) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = BG) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp)) {
            Text("${prog.icon} ${prog.name}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (prog.temps.size > 1 || prog.temps.size == 1) {
                SectionLabel("Temperatura")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    prog.temps.forEach { t -> Chip("$t°", o.temp == t) { o = o.copy(temp = t) } }
                }
            }
            if (prog.spins.isNotEmpty()) {
                SectionLabel("Centrifugação")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    prog.spins.forEach { s -> Chip("$s rpm", o.spin == s) { o = o.copy(spin = s) } }
                }
            }
            if (prog.temps.isNotEmpty() && prog.group != Group.DRY) {
                SectionLabel("Sujidade")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SOIL_LABELS.forEachIndexed { i, s -> Chip(s, o.soil == i) { o = o.copy(soil = i) } }
                }
            }
            if (prog.steam) {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Vapor", modifier = Modifier.weight(1f))
                    Switch(checked = o.steam != 0, onCheckedChange = { o = o.copy(steam = if (it) 1 else 0) })
                }
            }
            if (prog.group == Group.WD || prog.group == Group.DRY) {
                SectionLabel("Secagem")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DRY_LABELS.forEachIndexed { i, s -> if (i != 0 || prog.group == Group.WD) Chip(s, o.dry == i) { o = o.copy(dry = i) } }
                }
            }
            SectionLabel("Arrancar daqui a")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DELAYS_H.forEach { h -> Chip(if (h == 0) "Agora" else "$h h", o.delay == h) { o = o.copy(delay = h) } }
            }
            val est = estimateMinutes(prog, o) + o.delay * 60
            Text("Duração estimada: ${fmtDur(est)}", color = MU, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
            PrimaryButton("Iniciar", Modifier.fillMaxWidth()) { onStart(clampOptions(o) ?: o) }
        }
    }
}

// ---- Lavagem guiada ------------------------------------------------------------------------------------------------

@Composable
private fun GuidedScreen(vm: MainViewModel) {
    var a by remember { mutableStateOf(GuidedAnswers()) }
    var alt by remember { mutableIntStateOf(0) }
    val needNivel = a.secar == "Sim"
    val done = a.tipo != null && a.cor != null && a.suj != null && a.pressa != null && a.secar != null && (!needNivel || a.nivel != null)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Lavagem guiada", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (!done) {
            val (q, opts, set) = when {
                a.tipo == null -> Triple("O que vai lavar?", GUIDED_TIPOS) { s: String -> a = a.copy(tipo = s) }
                a.cor == null -> Triple("Que cor?", GUIDED_CORES) { s: String -> a = a.copy(cor = s) }
                a.suj == null -> Triple("Quão suja?", GUIDED_SUJ) { s: String -> a = a.copy(suj = s) }
                a.pressa == null -> Triple("Tem pressa?", GUIDED_PRESSA) { s: String -> a = a.copy(pressa = s) }
                a.secar == null -> Triple("Quer secar?", GUIDED_SECAR) { s: String -> a = a.copy(secar = s) }
                else -> Triple("Secagem até…", GUIDED_NIVEL) { s: String -> a = a.copy(nivel = s) }
            }
            Text(q, fontSize = 22.sp, modifier = Modifier.padding(top = 18.dp, bottom = 14.dp))
            opts.forEach { s ->
                Surface(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp).clickable { set(s); alt = 0 }, color = CARD, shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(2.dp, LINE),
                ) { Text(s, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp)) }
            }
            if (a != GuidedAnswers()) TextButton(onClick = { a = GuidedAnswers() }) { Text("Recomeçar", color = MU) }
        } else {
            val prop = remember(a, alt) { guidedSuggest(a, alt) }
            val prog = programById(prop.o.p)!!
            Spacer(Modifier.height(14.dp))
            Card(Modifier.fillMaxWidth(), border = AC) {
                Text("${prog.icon} ${prog.name}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(optionsLine(prop.o), color = AC2, modifier = Modifier.padding(top = 4.dp))
                Text("Cerca de ${fmtDur(prop.minutes.toDouble())}", color = MU, modifier = Modifier.padding(top = 2.dp))
                Text(prop.why, modifier = Modifier.padding(top = 10.dp), fontSize = 14.sp)
                prop.warn.forEach { Text("⚠ $it", color = AC2, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton("Iniciar", Modifier.fillMaxWidth()) { vm.startCycle(prop.o) }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Outra sugestão", Modifier.weight(1f)) { alt += 1 }
                SecondaryButton("Recomeçar", Modifier.weight(1f)) { a = GuidedAnswers(); alt = 0 }
            }
        }
    }
}

// ---- Definicoes ----------------------------------------------------------------------------------------------------

@Composable
private fun SettingsScreen(vm: MainViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Definições", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        SectionLabel("Endereço da máquina")
        OutlinedTextField(value = vm.host, onValueChange = { vm.host = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("IP da máquina") })
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Guardar", Modifier.weight(1f)) { vm.saveHost() }
            SecondaryButton(if (vm.scanning) "A procurar…" else "Procurar na rede", Modifier.weight(1f)) { if (!vm.scanning) vm.scan() }
        }
        if (vm.scanDone) {
            if (vm.found.isEmpty()) Text("Nenhuma máquina encontrada. O telemóvel está no Wi-Fi de casa?", color = AC2, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            else {
                SectionLabel("Encontrada(s)")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { vm.found.forEach { h -> Chip(h, vm.host == h) { vm.pick(h) } } }
            }
        }
        SectionLabel("Chave da máquina")
        Text(if (vm.hasKey) "Recuperada do estado da máquina e guardada só neste telemóvel." else "Ainda por recuperar (acontece na primeira leitura com a máquina ligada).", color = MU, fontSize = 14.sp)
        if (vm.hasKey) TextButton(onClick = { vm.forgetKey() }) { Text("Esquecer chave", color = BAD) }
        SectionLabel("Sobre")
        Text(
            "Esta app fala só com a máquina na sua rede Wi-Fi: sem conta, sem nuvem. " +
                "O estado só é lido com a app aberta. O aviso de fim só existe para ciclos iniciados por esta app neste telemóvel.",
            color = MU, fontSize = 13.sp,
        )
    }
}
