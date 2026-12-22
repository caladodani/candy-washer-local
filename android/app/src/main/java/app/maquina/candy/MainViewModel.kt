package app.maquina.candy

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val machine = Machine(store)

    var view by mutableStateOf(MachineView())
        private set
    var totalSec by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var host by mutableStateOf(store.host)
    var hasKey by mutableStateOf(store.key != null)
        private set
    var endAtMs by mutableStateOf(store.endAtMs)
        private set
    /** Hora (ms) da ultima leitura bem sucedida; 0 = nenhuma. */
    var lastReadMs by mutableStateOf(0L)
        private set
    var found by mutableStateOf<List<String>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    var scanDone by mutableStateOf(false)
        private set

    /** Le o estado uma vez (so chamado com a app aberta). */
    suspend fun refresh() {
        val v = machine.read()
        view = v
        if (v.online) lastReadMs = System.currentTimeMillis()
        hasKey = store.key != null
        if (v.mode == Mode.RUNNING || v.mode == Mode.PAUSED) {
            if (v.remainingSec > totalSec) totalSec = v.remainingSec
            // Qualquer leitura de um ciclo a correr (quem quer que o tenha iniciado) arma/atualiza a UNICA verificacao de fim.
            if (v.mode == Mode.RUNNING) {
                val est = System.currentTimeMillis() + v.remainingSec * 1000L
                val cur = store.endAtMs
                if (cur == 0L || kotlin.math.abs(cur - est) > 90_000L) EndCheck.arm(app, est, v.programName.ifEmpty { "Lavagem" })
            }
        } else if (v.online) {
            totalSec = 0
            // Marca de fim com a maquina livre bem antes da hora prevista: o ciclo foi parado fora desta app.
            val flag = store.endAtMs
            if (flag != 0L && flag - System.currentTimeMillis() > 5 * 60_000L) EndCheck.clear(app)
        }
        endAtMs = store.endAtMs
    }

    fun reload() = viewModelScope.launch { refresh() }

    private fun show(r: CmdResult) { message = r.message }

    /** Arrancar um ciclo. E AQUI (e so aqui) que se cria a marca "iniciei eu" e se agenda a unica verificacao de fim. */
    fun startCycle(o: Options) {
        viewModelScope.launch {
            busy = "A enviar à máquina…"
            val r = machine.start(o)
            busy = null
            show(r)
            val after = r.view
            if (r.ok && after != null) {
                view = after
                if (after.mode == Mode.RUNNING || after.mode == Mode.PAUSED) {
                    val delayMs = (clampOptions(o)?.delay ?: 0) * 3_600_000L
                    EndCheck.arm(app, System.currentTimeMillis() + after.remainingSec * 1000L + delayMs, after.programName.ifEmpty { programById(o.p)?.name ?: "Lavagem" })
                    totalSec = after.remainingSec
                }
            }
            endAtMs = store.endAtMs
        }
    }

    fun pause() = run("A enviar…") { machine.pause() }

    fun resume() = run("A enviar…") {
        val r = machine.resume()
        val after = r.view
        if (r.ok && after != null && store.endAtMs != 0L && after.mode == Mode.RUNNING) {
            EndCheck.arm(app, System.currentTimeMillis() + after.remainingSec * 1000L + 60_000L, store.endProgram) // novo tempo restante
        }
        r
    }

    fun stopCycle() = run("A enviar…") {
        val r = machine.stop()
        if (r.ok) EndCheck.clear(app) // parar apaga a marca: sem aviso
        r
    }

    private fun run(text: String, block: suspend () -> CmdResult) {
        viewModelScope.launch {
            busy = text
            val r = block()
            busy = null
            show(r)
            r.view?.let { view = it }
            endAtMs = store.endAtMs
        }
    }

    fun saveHost() { store.host = host; host = store.host; message = "Endereço guardado."; reload() }

    fun forgetKey() { store.key = null; hasKey = false; message = "Chave esquecida. Volta a ser recuperada na próxima leitura." }

    fun scan() {
        viewModelScope.launch {
            scanning = true; scanDone = false; found = emptyList()
            found = machine.scan(app)
            scanning = false; scanDone = true
        }
    }

    fun pick(h: String) { host = h; saveHost() }
}
