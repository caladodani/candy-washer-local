package app.maquina.candy

import android.content.Context

/** Armazenamento privado da app (SharedPreferences, so acessivel a esta app): endereco, chave da maquina e marca de fim. */
class Store(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("maquina", Context.MODE_PRIVATE)

    var host: String
        get() = sp.getString("host", DEFAULT_HOST) ?: DEFAULT_HOST
        set(v) { sp.edit().putString("host", v.trim().ifEmpty { DEFAULT_HOST }).apply() }

    /** Chave XOR recuperada do estado da maquina. Fica so aqui. */
    var key: String?
        get() = sp.getString("key", null)
        set(v) { sp.edit().apply { if (v == null) remove("key") else putString("key", v) }.apply() }

    /** Marca "iniciei eu": hora estimada de fim (ms) e nome do programa; 0 = sem marca. */
    var endAtMs: Long
        get() = sp.getLong("endAt", 0L)
        set(v) { sp.edit().putLong("endAt", v).apply() }
    var endProgram: String
        get() = sp.getString("endProgram", "") ?: ""
        set(v) { sp.edit().putString("endProgram", v).apply() }
    /** Falhas seguidas ao tentar confirmar o fim. */
    var endFailures: Int
        get() = sp.getInt("endFailures", 0)
        set(v) { sp.edit().putInt("endFailures", v).apply() }

    fun setEndFlag(atMs: Long, program: String) {
        sp.edit().putLong("endAt", atMs).putString("endProgram", program).putInt("endFailures", 0).apply()
    }

    fun clearEndFlag() {
        sp.edit().remove("endAt").remove("endProgram").remove("endFailures").apply()
    }

    companion object { const val DEFAULT_HOST = "" /* definido pelo utilizador nas Definicoes */ }
}
