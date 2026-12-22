package app.maquina.candy

import java.text.Normalizer
import kotlin.math.roundToInt

/**
 * Programas da maquina, limites de cada um e regras da lavagem guiada (sem IA). Os valores sao aproximados e escritos
 * a mao: ajuste-os a sua maquina. A maquina nao valida os comandos, por isso cada valor e limitado aqui ao que o
 * programa permite antes de ser enviado.
 */
enum class Group(val label: String) { WASH("Lavar"), WD("Lavar e secar"), DRY("Secar"), FAST("Rápidos") }

data class Program(
    val id: Int, val name: String, val group: Group,
    val temps: List<Int>, val spins: List<Int>, val base: Int, val steam: Boolean, val icon: String,
)

val DRY_LABELS = listOf("Sem", "Passar a ferro", "Armário", "Extra")
val SOIL_LABELS = listOf("Leve", "Normal", "Intenso")
val DELAYS_H = listOf(0, 1, 2, 3, 4, 6, 8, 12)

private val S_ALL = listOf(400, 600, 800, 1000, 1200)
private fun p(id: Int, name: String, g: Group, temps: List<Int>, spins: List<Int>, base: Int, steam: Int, icon: String) =
    Program(id, name, g, temps, spins, base, steam == 1, icon)

val PROGRAMS: List<Program> = listOf(
    p(1, "Algodão", Group.WASH, listOf(20, 30, 40, 60, 90), S_ALL, 150, 1, "👕"),
    p(2, "Algodão resistente", Group.WASH, listOf(40, 60, 90), S_ALL, 170, 0, "🛏"),
    p(3, "Coloridos 20°", Group.WASH, listOf(20), listOf(400, 600, 800, 1000), 75, 1, "🎨"),
    p(4, "Eco algodão", Group.WASH, listOf(40, 60), S_ALL, 200, 0, "🌱"),
    p(5, "Misturas", Group.WASH, listOf(20, 30, 40, 60), listOf(400, 600, 800, 1000), 110, 1, "🧺"),
    p(6, "Sintéticos", Group.WASH, listOf(30, 40, 60), listOf(400, 600, 800), 95, 1, "🧵"),
    p(7, "Cores escuras", Group.WASH, listOf(20, 30, 40), listOf(400, 600, 800, 1000), 85, 0, "🖤"),
    p(8, "Mistos e coloridos", Group.WASH, listOf(30, 40), listOf(400, 600, 800, 1000), 100, 1, "🌈"),
    p(9, "Lã", Group.WASH, listOf(20, 30, 40), listOf(400, 600), 55, 0, "🐑"),
    p(10, "Lavagem à mão", Group.WASH, listOf(20, 30), listOf(400, 600), 45, 0, "🤲"),
    p(11, "Seda", Group.WASH, listOf(20, 30), listOf(400), 50, 0, "✨"),
    p(12, "Delicados", Group.WASH, listOf(20, 30, 40), listOf(400, 600), 60, 0, "🌸"),
    p(13, "Camisas", Group.WASH, listOf(30, 40, 60), listOf(600, 800), 75, 1, "👔"),
    p(14, "Desporto", Group.WASH, listOf(20, 30, 40), listOf(600, 800, 1000), 70, 0, "🏃"),
    p(15, "Toalhas", Group.WASH, listOf(40, 60, 90), listOf(800, 1000, 1200), 130, 1, "🛁"),
    p(16, "Roupa de cama", Group.WASH, listOf(40, 60, 90), listOf(600, 800, 1000), 140, 1, "🛌"),
    p(17, "Jeans", Group.WASH, listOf(20, 30, 40), listOf(600, 800, 1000), 90, 0, "👖"),
    p(18, "Bebé", Group.WASH, listOf(40, 60), listOf(600, 800), 120, 1, "🍼"),
    p(19, "Algodão + secar", Group.WD, listOf(30, 40, 60), listOf(800, 1000, 1200), 240, 0, "☀️"),
    p(20, "Misturas + secar", Group.WD, listOf(30, 40), listOf(800, 1000), 200, 0, "🌤"),
    p(21, "Sintéticos + secar", Group.WD, listOf(30, 40), listOf(600, 800), 180, 0, "🌥"),
    p(22, "Camisas + secar", Group.WD, listOf(30, 40), listOf(600, 800), 170, 0, "👔"),
    p(23, "Lava e seca 1 h", Group.WD, listOf(30), listOf(800), 100, 0, "⏱"),
    p(24, "Algodão (secar)", Group.DRY, emptyList(), emptyList(), 90, 0, "🔥"),
    p(25, "Sintéticos (secar)", Group.DRY, emptyList(), emptyList(), 60, 0, "♨️"),
    p(26, "Refrescar roupa", Group.DRY, emptyList(), emptyList(), 30, 0, "🌬"),
    p(27, "Rápido 14'", Group.FAST, listOf(20, 30), listOf(600, 800), 14, 0, "⚡"),
    p(28, "Rápido 30'", Group.FAST, listOf(20, 30, 40), listOf(600, 800, 1000), 30, 0, "⚡"),
    p(29, "Rápido 44'", Group.FAST, listOf(30, 40), listOf(800, 1000), 44, 0, "⚡"),
    p(30, "Enxaguamento", Group.FAST, emptyList(), listOf(800), 20, 0, "💧"),
    p(31, "Centrifugação", Group.FAST, emptyList(), listOf(600, 800, 1000, 1200), 12, 0, "🌀"),
)

fun programById(id: Int): Program? = PROGRAMS.firstOrNull { it.id == id }

/** O que se envia para arrancar. temp/spin 0 = nada a escolher; soil 0..2; dry 0..3; delay em horas. */
data class Options(val p: Int, val temp: Int, val spin: Int, val soil: Int, val steam: Int, val dry: Int, val delay: Int)

fun defaultOptions(prog: Program) = Options(
    p = prog.id,
    temp = if (prog.temps.isNotEmpty()) prog.temps[minOf(1, prog.temps.size - 1)] else 0,
    spin = if (prog.spins.isNotEmpty()) prog.spins[minOf(2, prog.spins.size - 1)] else 0,
    soil = 1, steam = 0, dry = if (prog.group == Group.DRY || prog.group == Group.WD) 2 else 0, delay = 0,
)

/** Maior valor permitido que nao ultrapasse `want`; senao o primeiro permitido. */
private fun nearestBelow(list: List<Int>, want: Int): Int {
    if (list.contains(want)) return want
    val lower = list.filter { it <= want }
    return if (lower.isNotEmpty()) lower.last() else list.first()
}

/** Quaisquer opcoes -> opcoes que o programa permite. */
fun clampOptions(o: Options): Options? {
    val prog = programById(o.p) ?: return null
    val temp = if (prog.temps.isNotEmpty()) nearestBelow(prog.temps, o.temp) else 0
    val spin = if (prog.spins.isNotEmpty()) nearestBelow(prog.spins, o.spin) else 0
    val soil = if (prog.group == Group.DRY || prog.temps.isEmpty()) 1 else o.soil.coerceIn(0, 2)
    val steam = if (prog.steam && o.steam != 0) 1 else 0
    var dry = o.dry.coerceIn(0, 3)
    if (prog.group == Group.WASH || prog.group == Group.FAST) dry = 0
    else if (prog.group == Group.DRY && dry == 0) dry = 2
    val delay = if (DELAYS_H.contains(o.delay)) o.delay else nearestBelow(DELAYS_H, maxOf(0, o.delay))
    return Options(prog.id, temp, spin, soil, steam, dry, delay)
}

/** Duracao estimada em minutos (estimativa do prototipo). */
fun estimateMinutes(prog: Program, o: Options): Double {
    if (prog.group == Group.DRY) return prog.base * listOf(0.0, 0.6, 0.85, 1.15)[if (o.dry == 0) 2 else o.dry]
    var m = prog.base.toDouble()
    if (prog.temps.size > 1) m += (o.temp - prog.temps[0]) / 10.0 * 2
    m *= listOf(0.88, 1.0, 1.15)[o.soil]
    if (o.steam != 0) m += 12
    if (prog.group == Group.WD) m *= listOf(1.0, 0.88, 1.0, 1.15)[o.dry]
    return m
}

fun optionsLine(o: Options): String {
    val prog = programById(o.p) ?: return ""
    return (if (prog.temps.isNotEmpty()) "${o.temp}° · " else "") + (if (prog.spins.isNotEmpty()) "${o.spin} rpm · " else "") +
        SOIL_LABELS[o.soil] + (if (o.steam != 0) " · vapor" else "") + (if (o.dry != 0) " · secagem ${DRY_LABELS[o.dry]}" else "")
}

fun fmtDur(min: Double): String {
    val m = min.roundToInt()
    return if (m >= 60) "${m / 60} h ${(m % 60).toString().padStart(2, '0')} min" else "$m min"
}

// ---- lavagem guiada (sem IA) ----------------------------------------------------------------------------------

val GUIDED_TIPOS = listOf("Roupa", "Roupa de bebé", "Roupa de cama", "Toalhas", "Tapetes")
val GUIDED_CORES = listOf("Cores", "Brancas", "Pretas")
val GUIDED_SUJ = listOf("Normal", "Pouca", "Muita")
val GUIDED_PRESSA = listOf("Lavagem completa", "Lavagem rápida")
val GUIDED_SECAR = listOf("Sim", "Não")
val GUIDED_NIVEL = listOf("Pronta a vestir", "Extra seca", "Pronta a passar")

private val NIVEL = mapOf("Pronta a vestir" to 2, "Extra seca" to 3, "Pronta a passar" to 1)
private val TIPO_TXT = mapOf("Roupa" to "", "Roupa de bebé" to "bebe", "Roupa de cama" to "lencol cama", "Toalhas" to "toalha", "Tapetes" to "tapete")

data class GuidedAnswers(val tipo: String? = null, val cor: String? = null, val suj: String? = null, val pressa: String? = null, val secar: String? = null, val nivel: String? = null)

data class Proposal(val o: Options, val why: String, val warn: List<String>, val minutes: Int)

private fun norm(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
private fun has(t: String, w: List<String>) = w.any { t.contains(it) }

private data class Draft(var p: Int = 5, var temp: Int = 40, var spin: Int = 800, var soil: Int = 1, var steam: Int = 0, var dry: Int = 0, var why: String = "", val warn: MutableList<String> = mutableListOf())

private fun guidedRules(g: GuidedAnswers): Draft {
    val t = " " + norm(TIPO_TXT[g.tipo ?: ""] ?: "") + " "
    val r = Draft()
    val dark = g.cor == "Pretas" || has(t, listOf("escuro", "preto", "preta", "jeans"))
    val light = g.cor == "Brancas" || has(t, listOf("branc", "claro"))
    val dirty = g.suj == "Muita" || has(t, listOf("muito sujo", "muito suja", "muitos sujos", "lama", "mancha"))
    val low = g.suj == "Pouca" || has(t, listOf("pouco sujo", "pouco suja", "pouco sujas", "ligeiro"))
    val rush = g.pressa == "Lavagem rápida" || has(t, listOf("pressa", "rapido", "urgente"))
    var dry = g.secar == "Sim" || has(t, listOf("secar", "seca "))
    if (g.secar == "Não") dry = false
    var why: String
    var noDry = false
    if (Regex("\\sla\\s|\\sla,|\\sla$").containsMatchIn(t) || has(t, listOf("wool"))) {
        r.p = 9; r.temp = 30; r.spin = 400; why = "Lã encolhe com calor e centrifugação forte: programa Lã a 30°."; r.warn.add("Não seque na máquina: estenda na horizontal."); noDry = true
    } else if (has(t, listOf("seda", "delicad", "renda", "lingerie"))) {
        r.p = 11; r.temp = 30; r.spin = 400; why = "Tecido delicado: Seda a 30° e centrifugação mínima."; noDry = true
    } else if (has(t, listOf("bebe", "crianca"))) {
        r.p = 18; r.temp = 60; r.spin = 800; r.steam = 1; why = "Roupa de criança: programa Bebé a 60° com vapor para eliminar alergénios."
        if (dark) r.warn.add("Se houver peças coloridas, use 40° para não desbotar.")
    } else if (has(t, listOf("toalha", "lencol", "cama", "edredao", "fronha"))) {
        r.p = if (has(t, listOf("cama", "lencol", "edredao", "fronha")) && !has(t, listOf("toalha"))) 16 else 15
        r.temp = if (dirty) 60 else 40; r.spin = 1000; why = "Toalhas e roupa de cama pedem água quente e boa centrifugação para saírem macias e sem humidade."
    } else if (has(t, listOf("tapete"))) {
        r.p = 2; r.temp = 40; r.spin = 600; why = "Tapetes: algodão resistente a 40° e centrifugação moderada, pesam muito molhados."
        r.warn.add("Confirme na etiqueta se o tapete pode ir à máquina; tapetes com base de borracha não vão à secagem."); noDry = true
    } else if (has(t, listOf("camisa", "blusa"))) {
        r.p = 13; r.temp = 40; r.spin = 600; r.steam = 1; why = "Camisas: 40° e rotação baixa; o vapor reduz o passar a ferro."
    } else if (has(t, listOf("gin", "desporto", "treino", "sport", "corrida", "fitness"))) {
        r.p = 14; r.temp = 30; r.spin = 800; why = "Roupa desportiva: 30° remove o suor sem estragar as fibras elásticas."; r.warn.add("Sem amaciador: tira a respirabilidade ao tecido.")
    } else if (dark) {
        r.p = if (has(t, listOf("jeans"))) 17 else 7; r.temp = 30; r.spin = 800; why = "Escuros e jeans lavam a 30° para não desbotar."
    } else if (has(t, listOf("sintetic", "poliester"))) {
        r.p = 6; r.temp = 40; r.spin = 800; why = "Sintéticos aguentam 40° e não precisam de muita rotação."
    } else if (light && dirty) {
        r.p = 2; r.temp = 60; r.spin = 1000; why = "Brancos muito sujos: algodão resistente a 60° tira as manchas."
    } else if (has(t, listOf("algodao"))) {
        r.p = 1; r.temp = 40; r.spin = 1000; why = "Algodão normal: 40° é o equilíbrio entre limpeza e desgaste."
    } else {
        r.p = 5; r.temp = 40; r.spin = 800; why = "Sem mais detalhes: Misturas a 40° é a escolha segura do dia a dia."
    }
    if (dirty) { r.soil = 2; why += " Sujidade intensa: aumentei o nível." }
    else if (low) { r.soil = 0; why += " Pouca sujidade: ciclo mais curto." }
    if (rush && !noDry) {
        r.p = if (low || !dirty) 28 else 29; r.temp = 30; r.spin = 800; r.steam = 0; why = "Está com pressa: programa rápido a 30°."
        r.warn.add("Ciclo rápido: não é indicado para roupa muito suja.")
    }
    if (dry && !noDry) {
        val map = mapOf(1 to 19, 2 to 19, 5 to 20, 6 to 21, 13 to 22, 7 to 20, 17 to 20, 15 to 19, 16 to 19, 18 to 19, 14 to 20, 28 to 23, 29 to 23)
        val to = map[r.p]
        if (to != null) { r.p = to; r.dry = NIVEL[g.nivel ?: ""] ?: 2; why += " Inclui secagem: ${g.nivel ?: "Pronta a vestir"}." }
    }
    val prog = programById(r.p)!!
    if (prog.temps.isNotEmpty() && !prog.temps.contains(r.temp)) r.temp = nearestBelow(prog.temps, r.temp)
    if (prog.spins.isNotEmpty() && !prog.spins.contains(r.spin)) r.spin = nearestBelow(prog.spins, r.spin)
    if (!prog.steam) r.steam = 0
    if (prog.group == Group.WD && r.dry == 0) r.dry = 2
    if (prog.group == Group.WASH || prog.group == Group.FAST) r.dry = 0
    r.why = why
    return r
}

/** Sugestao da lavagem guiada; alt 0 = primeira proposta, 1.. = "Outra sugestao" (roda por tres alternativas). */
fun guidedSuggest(g: GuidedAnswers, alt: Int = 0): Proposal {
    var r = guidedRules(g)
    if (alt > 0) {
        val prog = programById(r.p)!!
        val a = when ((alt - 1) % 3) {
            0 -> {
                val lower = prog.temps.filter { it < r.temp }
                val t = if (lower.isNotEmpty()) lower.last() else r.temp
                r.copy(temp = t, why = "Alternativa mais suave: $t° gasta menos energia e desgasta menos a roupa.", warn = r.warn)
            }
            1 -> {
                val lower = prog.spins.filter { it < r.spin }
                r.copy(spin = if (lower.isNotEmpty()) lower.last() else r.spin, why = "Alternativa com menos centrifugação: menos vincos, roupa um pouco mais húmida.", warn = r.warn)
            }
            else -> Draft(28, 30, 800, 1, 0, 0, "Alternativa rápida: 30 minutos a 30°.", mutableListOf("Pouco indicado para roupa muito suja."))
        }
        r = a
    }
    val o = Options(r.p, r.temp, r.spin, r.soil, r.steam, r.dry, 0)
    val prog = programById(o.p)!!
    return Proposal(o, r.why, r.warn.toList(), estimateMinutes(prog, o).roundToInt())
}
