package app.maquina.candy

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.Inet4Address
import java.net.HttpURLConnection
import java.net.URL

enum class Mode { IDLE, RUNNING, PAUSED, END, ERROR, OFFLINE }

data class MachineView(
    val online: Boolean = false,
    val problem: String = "",
    val mode: Mode = Mode.OFFLINE,
    val pr: Int = 0,
    val programName: String = "",
    val phase: String = "",
    val remainingSec: Int = 0,
    val temp: Int = 0,
    val spin: Int = 0,
    val dry: Int = 0,
    val err: Int = 0,
    val machMd: Int = 0,
    val atMs: Long = 0,
)

data class CmdResult(val ok: Boolean, val message: String, val view: MachineView? = null, val selectorOff: Boolean = false)

/** Cliente da maquina: le o estado, envia pausa/retomar/parar/arrancar e procura a maquina na rede. */
class Machine(private val store: Store) {
    private val phases = mapOf(0 to "Parado", 1 to "Pré-lavagem", 2 to "Lavagem", 3 to "Enxaguamento", 4 to "Último enxaguamento", 5 to "Fim", 6 to "Secagem", 7 to "Erro", 8 to "Vapor", 9 to "Boa noite", 10 to "Centrifugação")

    private fun httpGet(host: String, pathAndQuery: String, timeoutMs: Int = 2500): String {
        val c = URL("http://$host$pathAndQuery").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.setRequestProperty("Connection", "close")
            val body = c.inputStream.use { it.readBytes(64 * 1024) }
            return String(body, Charsets.UTF_8)
        } finally {
            c.disconnect()
        }
    }

    private fun java.io.InputStream.readBytes(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (true) {
            val n = read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > max) throw java.io.IOException("resposta demasiado longa")
        }
        return out.toByteArray()
    }

    private fun num(o: JSONObject, k: String): Int = o.optString(k, "0").trim().toDoubleOrNull()?.toInt() ?: 0

    /** Le o estado uma vez. So leitura (http-read.json). Recupera e guarda a chave se for preciso. */
    suspend fun read(): MachineView = withContext(Dispatchers.IO) {
        if (store.host.isBlank()) return@withContext MachineView(problem = "Defina o endereço da máquina nas Definições (ou use \"Procurar na rede\").", atMs = System.currentTimeMillis())
        val text = try {
            httpGet(store.host, "/http-read.json?encrypted=1")
        } catch (_: Exception) {
            return@withContext MachineView(problem = "A máquina não está a responder. Está ligada, com o Wi-Fi ativo e o telemóvel no Wi-Fi de casa? (Pode estar a dormir: abra a porta ou rode o seletor.)", atMs = System.currentTimeMillis())
        }
        var st = store.key?.let { Codec.parseStatus(Codec.unxorHex(text, it)) }
        if (st == null) {
            // Chave em falta ou errada: recuperar do proprio estado da maquina.
            val k = Codec.recoverKey(text)
            if (k != null) { store.key = k; st = Codec.parseStatus(Codec.unxorHex(text, k)) }
        }
        if (st == null) st = Codec.parseStatus(text)
        if (st == null) {
            return@withContext MachineView(problem = "A máquina respondeu algo que não percebo (firmware diferente?). Tente \"Esquecer chave\" nas Definições.", atMs = System.currentTimeMillis())
        }
        map(st)
    }

    private fun map(st: JSONObject): MachineView {
        val machMd = num(st, "MachMd")
        val err = num(st, "Err")
        val rem = maxOf(0, num(st, "RemTime"))
        val pr = num(st, "Pr")
        val prog = programById(pr)
        val mode = when {
            err != 0 -> Mode.ERROR
            machMd == 7 || machMd == 8 -> Mode.END
            machMd == 0 || machMd == 1 || machMd == 4 || machMd == 5 || rem == 0 -> Mode.IDLE
            machMd == 3 || num(st, "Pause") == 1 -> Mode.PAUSED
            else -> Mode.RUNNING
        }
        return MachineView(
            online = true,
            problem = if (err != 0) "A máquina indica o erro $err. Verifique a porta e o seletor." else "",
            mode = mode, pr = pr,
            programName = prog?.name ?: if (pr != 0) "Programa $pr" else "",
            phase = when {
                mode == Mode.END -> "Terminado"
                machMd == 4 || machMd == 5 -> "Início programado"
                mode == Mode.PAUSED -> "Em pausa"
                mode == Mode.RUNNING -> phases[num(st, "PrPh")] ?: "Lavagem"
                else -> ""
            },
            remainingSec = rem, temp = num(st, "Temp"), spin = num(st, "SpinSp") * 100, dry = num(st, "DryT"),
            err = err, machMd = machMd, atMs = System.currentTimeMillis(),
        )
    }

    // ---- comandos (formato por confirmar na maquina real: ver README) ----------------------------------------------

    private fun startQuery(o: Options): String {
        val prog = programById(o.p)!!
        val soil = if (prog.group == Group.DRY || prog.temps.isEmpty()) 0 else o.soil + 1
        return listOf("Write=1", "StSt=1", "Pr=${o.p}", "Temp=${o.temp}", "SpinSp=${Math.round(o.spin / 100f)}", "SLevel=$soil", "DryT=${o.dry}", "Steam=${o.steam}", "DelVal=${o.delay * 60}").joinToString("&")
    }

    suspend fun pause(): CmdResult = send("Write=1&Pause=1", "Pausa", need = Mode.RUNNING, needMsg = "Não há ciclo a correr para pausar.")
    suspend fun resume(): CmdResult = send("Write=1&Pause=0", "Retomar", need = Mode.PAUSED, needMsg = "O ciclo não está em pausa.")
    suspend fun stop(): CmdResult = send("Write=1&StSt=0", "Parar", need = null, needMsg = "Não há ciclo a correr para parar.", needAny = true)
    suspend fun start(raw: Options): CmdResult {
        val o = clampOptions(raw) ?: return CmdResult(false, "Programa desconhecido.")
        return send(startQuery(o), "${programById(o.p)!!.name}: arranque", need = null, needMsg = "", forStart = true)
    }

    private suspend fun send(query: String, what: String, need: Mode?, needMsg: String, needAny: Boolean = false, forStart: Boolean = false): CmdResult {
        val before = read()
        val key = store.key
        if (!before.online || key == null) return CmdResult(false, before.problem.ifEmpty { "A máquina não responde." })
        if (before.mode == Mode.ERROR) return CmdResult(false, before.problem)
        if (forStart && (before.mode == Mode.RUNNING || before.mode == Mode.PAUSED)) return CmdResult(false, "A máquina já tem um ciclo em curso (${before.programName}). Pare-o primeiro.")
        if (need != null && before.mode != need) return CmdResult(false, needMsg)
        if (needAny && before.mode != Mode.RUNNING && before.mode != Mode.PAUSED) return CmdResult(false, needMsg)
        val answer = try {
            withContext(Dispatchers.IO) { httpGet(store.host, "/http-write.json?encrypted=1&data=${Codec.xorHex(query, key)}") }
        } catch (_: Exception) {
            return CmdResult(false, "A máquina não respondeu ao comando. Nada foi confirmado: veja o estado.")
        }
        val plain = (Codec.unxorHex(answer, key) ?: answer).trim()
        val ok = Regex("\"response\"\\s*:\\s*\"(?:OK|1|SUCCESS)\"", RegexOption.IGNORE_CASE).containsMatchIn(plain) || plain.equals("ok", true)
        if (!ok) {
            val selector = Regex("bad request|not allowed|forbidden|remote", RegexOption.IGNORE_CASE).containsMatchIn(plain)
            return CmdResult(
                false,
                if (selector) "A máquina não aceitou o comando. Rode o seletor para Wi-Fi/Remoto, feche a porta e tente de novo."
                else "A máquina recusou o comando (${plain.take(80).ifEmpty { "sem resposta" }}).",
                selectorOff = selector,
            )
        }
        delay(1500)
        val after = read()
        val shows = when (after.mode) {
            Mode.RUNNING -> "${after.programName}, faltam ${fmtDur(after.remainingSec / 60.0)}"
            Mode.PAUSED -> "o ciclo em pausa"
            else -> "a máquina livre"
        }
        return CmdResult(true, "$what: enviado. A máquina mostra agora $shows.", after)
    }

    // ---- procurar a maquina na rede ------------------------------------------------------------------------------

    /** Endereco IPv4 local do telemovel no Wi-Fi (para varrer a /24). */
    private fun localIpv4(ctx: Context): String? {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val nets: List<Network> = cm.allNetworks.toList()
        for (n in nets) {
            val caps = cm.getNetworkCapabilities(n) ?: continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
            val lp = cm.getLinkProperties(n) ?: continue
            val a = lp.linkAddresses.map { it.address }.filterIsInstance<Inet4Address>().firstOrNull() ?: continue
            return a.hostAddress
        }
        return null
    }

    /** Varre a /24 do telemovel a procura de http-read.json. Devolve os enderecos que responderam como a maquina. */
    suspend fun scan(ctx: Context): List<String> = withContext(Dispatchers.IO) {
        val ip = localIpv4(ctx) ?: return@withContext emptyList()
        val prefix = ip.substringBeforeLast('.')
        val gate = Semaphore(48)
        coroutineScope {
            (1..254).map { i ->
                async {
                    gate.withPermit {
                        val h = "$prefix.$i"
                        try {
                            val body = httpGet(h, "/http-read.json?encrypted=1", 700).trim()
                            val looksLikeMachine = body.contains("statusLavatrice") ||
                                (body.length >= 32 && body.length % 2 == 0 && body.all { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' })
                            if (looksLikeMachine) h else null
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }
}
