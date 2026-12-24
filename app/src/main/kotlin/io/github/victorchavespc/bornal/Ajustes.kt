package io.github.victorchavespc.bornal

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Preferências simples do app. Nada aqui é dado pessoal em texto aberto. */
class Ajustes(contexto: Context) {
    private val guardado: SharedPreferences = contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    private val _atualizarSozinho = MutableStateFlow(guardado.getBoolean("atualizar_sozinho", true))
    val atualizarSozinho: StateFlow<Boolean> = _atualizarSozinho
    fun mudarAtualizarSozinho(ligado: Boolean) {
        guardado.edit { putBoolean("atualizar_sozinho", ligado) }
        _atualizarSozinho.value = ligado
    }

    /** A pessoa preferiu seguir sem dar a permissão; não insistir a cada abertura. */
    var dispensouPasta by Logico("dispensou_pasta")
    var dispensouInstalacao by Logico("dispensou_instalacao")

    var versaoVista by Numero("versao_vista")
    var ultimaConsulta by Numero("ultima_consulta")

    var falhaAtualizacao by Texto("falha_atualizacao")

    /** Chave da cópia pessoal, já cifrada pelo Keystore; sal e repetições não são segredo. */
    var chaveCopia by Texto("copia_chave")
    var salCopia by Texto("copia_sal")
    var repeticoesCopia by Numero("copia_repeticoes")
    var copiaFeitaEm by Numero("copia_feita_em")
    var dispensouRestauracao by Texto("dispensou_restauracao")

    private inner class Logico(val nome: String) {
        operator fun getValue(alvo: Any?, p: kotlin.reflect.KProperty<*>) = guardado.getBoolean(nome, false)
        operator fun setValue(alvo: Any?, p: kotlin.reflect.KProperty<*>, valor: Boolean) = guardado.edit { putBoolean(nome, valor) }
    }

    private inner class Numero(val nome: String) {
        operator fun getValue(alvo: Any?, p: kotlin.reflect.KProperty<*>) = guardado.getLong(nome, 0L)
        operator fun setValue(alvo: Any?, p: kotlin.reflect.KProperty<*>, valor: Long) = guardado.edit { putLong(nome, valor) }
    }

    private inner class Texto(val nome: String) {
        operator fun getValue(alvo: Any?, p: kotlin.reflect.KProperty<*>): String? = guardado.getString(nome, null)
        operator fun setValue(alvo: Any?, p: kotlin.reflect.KProperty<*>, valor: String?) = guardado.edit { putString(nome, valor) }
    }
}
