package io.github.victorchavespc.bornal

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.victorchavespc.bornal.nucleo.Capital
import io.github.victorchavespc.bornal.som.Ritmo
import io.github.victorchavespc.bornal.ui.Aparencia
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Preferências simples do app. Nada aqui é dado pessoal em texto aberto. */
class Ajustes(contexto: Context) {
    private val guardado: SharedPreferences = contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    init { APOSENTADAS.filter(guardado::contains).takeIf { it.isNotEmpty() }?.let { velhas -> guardado.edit { velhas.forEach(::remove) } } }

    private val _atualizarSozinho = MutableStateFlow(guardado.getBoolean("atualizar_sozinho", true))
    val atualizarSozinho: StateFlow<Boolean> = _atualizarSozinho
    fun mudarAtualizarSozinho(ligado: Boolean) {
        guardado.edit { putBoolean("atualizar_sozinho", ligado) }
        _atualizarSozinho.value = ligado
    }

    private val _aparencia = MutableStateFlow(Aparencia.entries.firstOrNull { it.name == guardado.getString("aparencia", null) } ?: Aparencia.AUTOMATICA)
    val aparencia: StateFlow<Aparencia> = _aparencia
    fun mudarAparencia(aparencia: Aparencia) {
        guardado.edit { putString("aparencia", aparencia.name) }
        _aparencia.value = aparencia
    }

    private val _soWifi = MutableStateFlow(guardado.getBoolean("so_wifi", true))
    val soWifi: StateFlow<Boolean> = _soWifi
    fun mudarSoWifi(ligado: Boolean) {
        guardado.edit { putBoolean("so_wifi", ligado) }
        _soWifi.value = ligado
    }

    /** O cartão de memória para onde vai o que for baixado; nulo é o próprio celular. */
    var cartao by Texto("cartao")

    /** O cartão que recebeu arquivos, mesmo que o que for baixado fique no celular. Nulo quando não sobra nada nele. */
    var cartaoComArquivos by Texto("cartao_com_arquivos")

    /** Documentos podem ser particulares: só aparecem no Farol se a pessoa quiser. */
    private val _farolDocumentos = MutableStateFlow(guardado.getBoolean("farol_documentos", false))
    val farolDocumentos: StateFlow<Boolean> = _farolDocumentos
    fun mudarFarolDocumentos(ligado: Boolean) {
        guardado.edit { putBoolean("farol_documentos", ligado) }
        _farolDocumentos.value = ligado
    }

    /** Caminho do modelo de IA escolhido; nulo deixa o app escolher. */
    private val _modeloDaIa = MutableStateFlow(guardado.getString("modelo_da_ia", null))
    val modeloDaIa: StateFlow<String?> = _modeloDaIa
    fun mudarModeloDaIa(caminho: String?) {
        guardado.edit { putString("modelo_da_ia", caminho) }
        _modeloDaIa.value = caminho
    }

    /** O jeito de rodar a IA que está sendo tentado. Vai para o disco na hora: se o app cair, é assim que ele sabe o porquê. */
    var iaTentando: String?
        get() = guardado.getString("ia_tentando", null)
        set(valor) { if (valor != iaTentando) guardado.edit(commit = true) { putString("ia_tentando", valor) } }

    /** Os jeitos de rodar o modelo anteriores a este derrubaram o app neste aparelho. Zero: nenhum. O que derruba com um modelo pode servir para outro. Passou do último: nenhum jeito serve. */
    fun iaPrimeiroModo(caminho: String): Int = guardado.getInt(PRIMEIRO_MODO + caminho, 0)
    fun mudarIaPrimeiroModo(caminho: String, modo: Int) = guardado.edit(commit = true) { if (modo == 0) remove(PRIMEIRO_MODO + caminho) else putInt(PRIMEIRO_MODO + caminho, modo) }

    /** O ditado pela IA já derrubou o app neste aparelho: dali em diante, só o reconhecimento do próprio aparelho. */
    var iaSurda by Logico("ia_surda")

    /** Idiomas do tradutor, como "de,para". */
    var idiomasDoTradutor by Texto("idiomas_do_tradutor")

    /** Fila de downloads, para continuar depois de fechar o app ou reiniciar o celular. */
    var filaDeDownloads by Texto("fila_de_downloads")

    /** Tamanho da letra nos livros, em porcentagem; zero enquanto a pessoa não muda. */
    var letraDosLivros by Numero("letra_dos_livros")

    /** Em que página a pessoa parou em cada PDF. No lugar do nome do arquivo, que pode ser particular, fica um código tirado dele. */
    private var paginasDosPdfs by Texto("paginas_dos_pdfs")
    private fun codigo(arquivo: String) = "${UUID.nameUUIDFromBytes(arquivo.toByteArray())}="
    fun paginaDoPdf(arquivo: String): Int = paginasDosPdfs.orEmpty().split(' ').firstOrNull { it.startsWith(codigo(arquivo)) }?.substringAfter('=')?.toIntOrNull() ?: 1
    fun pararNoPdf(arquivo: String, pagina: Int) {
        val outros = paginasDosPdfs.orEmpty().split(' ').filter { it.isNotEmpty() && !it.startsWith(codigo(arquivo)) }
        paginasDosPdfs = (outros + (codigo(arquivo) + pagina)).takeLast(PDFS_LEMBRADOS).joinToString(" ")
    }

    /** A pessoa ligou a conversa por perto. Fica ligada até ela desligar. */
    var conversaLigada by Logico("conversa_ligada")

    /** SOCORRO lê os passos em voz alta; a pessoa pode calar, e a escolha fica. */
    var semVoz by Logico("sem_voz")

    /** "motor|voz", escolhida de ouvido na tela Voz. Nula: a melhor que o app achar. */
    var vozEscolhida by Texto("voz_escolhida")
    private var ritmoGuardado by Texto("ritmo_da_voz")
    var ritmoDaVoz: Ritmo
        get() = Ritmo.entries.firstOrNull { it.name == ritmoGuardado } ?: Ritmo.NORMAL
        set(valor) { ritmoGuardado = valor.name }

    /** A pessoa calou a voz da navegação. */
    var rotaSemVoz by Logico("rota_sem_voz")

    /** Último jeito de ir escolhido no mapa e última posição da câmera ("latitude,longitude,zoom"). */
    var transporte by Texto("transporte")
    var ultimaVista by Texto("ultima_vista")
    var vistaDeSatelite by Logico("vista_de_satelite")

    /** Mapas que já foram apresentados: a câmera só vai sozinha até um estado na primeira vez. Um caminho por linha. */
    var mapasMostrados by Texto("mapas_mostrados")

    /** Hora da explosão no relógio de precipitação nuclear; zero se nunca marcada. */
    var explosaoEm by Numero("explosao_em")

    /** Capital usada para sol e céu quando não há GPS. */
    var capitalEscolhida by Texto("capital")
    fun capital(): Capital = Capital.entries.firstOrNull { it.name == capitalEscolhida } ?: Capital.SALVADOR

    var idiomaDasFrases by Texto("idioma_das_frases")

    private var guiasGuardados by Texto("guias_salvos")

    /** Os guias que a pessoa salvou, do mais novo ao mais antigo. */
    var guiasSalvos: List<String>
        get() = guiasGuardados?.split(' ').orEmpty().filter(String::isNotEmpty)
        set(valor) { guiasGuardados = valor.joinToString(" ") }

    /** Qual texto de riscos a pessoa aceitou; zero se nenhum. */
    var riscosAceitos by Numero("riscos_aceitos")

    /** A apresentação da primeira abertura, vista ou pulada. Pode ser revista em Ajustes. */
    var viuApresentacao by Logico("viu_apresentacao")
    val novato: Boolean get() = riscosAceitos == 0L && !viuApresentacao

    /** Leu, antes da primeira foto, o que o reconhecedor de plantas erra. */
    var aceitouPlantas by Logico("aceitou_plantas")

    /** O cartão de quem faz o app, fechado no Início. Em Ajustes ele continua. */
    var fechouQuemFez by Logico("fechou_quem_fez")

    /** A pessoa preferiu seguir sem dar a permissão; não insistir a cada abertura. */
    var dispensouPasta by Logico("dispensou_pasta")
    var dispensouInstalacao by Logico("dispensou_instalacao")

    var versaoVista by Numero("versao_vista")
    var ultimaConsulta by Numero("ultima_consulta")

    var falhaAtualizacao by Texto("falha_atualizacao")

    /** Chave da cópia pessoal, já cifrada pelo Keystore; sal e repetições não são segredo. */
    var chaveCopia by Texto("copia_chave")
    /** As partidas em curso, como cada jogo as escreve, e como as duas pessoas dividem o celular. */
    var xadrez by Texto("jogo_xadrez")
    var damas by Texto("jogo_damas")
    var paciencia by Texto("jogo_paciencia")
    var sudoku by Texto("jogo_sudoku")
    var lugaresDoJogo by Texto("jogo_lugares")

    var salCopia by Texto("copia_sal")
    var repeticoesCopia by Numero("copia_repeticoes")
    var copiaFeitaEm by Numero("copia_feita_em")
    var dispensouRestauracao by Texto("dispensou_restauracao")

    /** Modelo que saiu da pasta não deixa marca. */
    fun esquecerModosDaIa(menos: Set<String>) = guardado.all.keys.filter { it.startsWith(PRIMEIRO_MODO) && it.removePrefix(PRIMEIRO_MODO) !in menos }.takeIf { it.isNotEmpty() }?.let { velhos -> guardado.edit { velhos.forEach(::remove) } }

    companion object {
        private const val PRIMEIRO_MODO = "ia_primeiro_modo:"
        /** Sobe quando `riscos.md` muda no que importa, e aí o aceite é pedido de novo. */
        const val RISCOS = 4L
        private const val PDFS_LEMBRADOS = 200
        /** Preferências que alguma versão já gravou e esta não lê mais: saem na abertura. */
        val APOSENTADAS = listOf("ditado_do_aparelho", "ia_primeiro_modo")
    }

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
