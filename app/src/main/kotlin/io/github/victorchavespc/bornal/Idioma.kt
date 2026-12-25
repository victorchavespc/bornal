package io.github.victorchavespc.bornal

import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/** Os textos do app só existem em português: datas, números, países e idiomas saem em português mesmo com o celular em outro idioma. */
object Idioma {
    val PORTUGUES: Locale = Locale.forLanguageTag("pt-BR")

    /** Só o idioma: letra, tela e tema continuam os do celular. */
    fun soPortugues() = Configuration().apply { setLocales(LocaleList(PORTUGUES)) }

    /** O Android volta ao idioma do celular a cada mudança de configuração, por isso é chamado mais de uma vez. */
    fun fixar() { LocaleList.setDefault(LocaleList(PORTUGUES)) }
}
