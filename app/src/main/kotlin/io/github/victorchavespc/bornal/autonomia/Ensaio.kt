package io.github.victorchavespc.bornal.autonomia

import android.content.Context
import android.net.TrafficStats
import android.os.Process
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.content.edit
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.Servicos
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.dados.CopiaPessoal
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.ia.EstadoDaIa
import io.github.victorchavespc.bornal.ia.Modelos
import io.github.victorchavespc.bornal.ia.Tarefa
import io.github.victorchavespc.bornal.mapa.TipoDeLugar
import io.github.victorchavespc.bornal.nucleo.metrosAte
import io.github.victorchavespc.bornal.nucleo.Conexao
import io.github.victorchavespc.bornal.nucleo.FalhaDeRota
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.Pmtiles
import io.github.victorchavespc.bornal.nucleo.Resposta
import io.github.victorchavespc.bornal.nucleo.RotaImpossivel
import io.github.victorchavespc.bornal.nucleo.Roteirista
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Transporte
import io.github.victorchavespc.bornal.som.Fala
import io.github.victorchavespc.bornal.som.podeEscutarSemInternet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Fecha a internet para o app inteiro e usa cada função de verdade, para mostrar o que faltaria numa pane. */
class Ensaio(private val contexto: Context, private val servicos: Servicos, private val gastoDeRede: () -> Long = ::bytesDeRede) {
    /** Na ordem em que são feitas e mostradas. [prazo] em segundos: passou disso, não serve numa emergência. */
    enum class Prova(@param:StringRes val titulo: Int, internal val prazo: Long = 20) {
        GUIAS(R.string.prova_guias), LIVROS(R.string.prova_livros, 60), ARQUIVOS(R.string.prova_arquivos), MAPA(R.string.prova_mapa), LUGARES(R.string.prova_lugares),
        ROTA(R.string.prova_rota, 60), IA(R.string.prova_ia, 180), VOZ(R.string.prova_voz), DITADO(R.string.prova_ditado), POSICAO(R.string.prova_posicao), BUSSOLA(R.string.prova_bussola),
        PESSOAIS(R.string.prova_pessoais), COPIA(R.string.prova_copia), AVISOS(R.string.prova_avisos), REDE(R.string.prova_rede),
    }

    /** FALTA: ainda não foi preparado. FALHOU: está lá, mas não funcionou. NAO_SE_APLICA: este aparelho não tem, ou agora não dá para testar. */
    @Serializable enum class Situacao { PASSOU, FALTA, FALHOU, NAO_SE_APLICA }

    /** [motivo] é o nome de uma frase de [Motivo]. */
    @Serializable data class Linha(val prova: Prova, val situacao: Situacao, val motivo: Motivo? = null, val nome: String = "")

    @Serializable
    enum class Motivo(@param:StringRes val texto: Int) {
        SEM_LIVRO(R.string.ensaio_sem_livro), LIVRO_NAO_ABRE(R.string.ensaio_livro_nao_abre), ARQUIVO_RUIM(R.string.ensaio_arquivo_ruim), SEM_MAPA(R.string.ensaio_sem_mapa),
        MAPA_NAO_ABRE(R.string.ensaio_mapa_nao_abre), SEM_LUGARES(R.string.ensaio_sem_lugares), SEM_ROTAS(R.string.ensaio_sem_rotas), ROTA_NAO_SAI(R.string.ensaio_rota_nao_sai),
        SEM_MODELO(R.string.ensaio_sem_modelo), IA_NAO_LIGA(R.string.ensaio_ia_nao_liga), IA_DESCANSA(R.string.ensaio_ia_descansa), SEM_IA(R.string.ensaio_sem_ia), SEM_VOZ(R.string.ensaio_sem_voz),
        SEM_DITADO(R.string.ensaio_sem_ditado), SEM_PERMISSAO_DE_POSICAO(R.string.ensaio_sem_permissao_posicao), POSICAO_DESLIGADA(R.string.ensaio_posicao_desligada), SEM_BUSSOLA(R.string.ensaio_sem_bussola),
        BUSSOLA_MUDA(R.string.ensaio_bussola_muda), DADOS_NAO_ABREM(R.string.ensaio_dados_nao_abrem), SEM_COPIA(R.string.ensaio_sem_copia), SEM_AVISOS(R.string.ensaio_sem_avisos),
        USOU_REDE(R.string.ensaio_usou_rede), REDE_LOCAL(R.string.ensaio_rede_local), DEMOROU(R.string.ensaio_demorou), QUEBROU(R.string.ensaio_quebrou),
    }

    @Serializable
    data class Resultado(val feitoEm: Long, val linhas: List<Linha>) {
        val falhariam get() = linhas.filter { it.situacao == Situacao.FALTA || it.situacao == Situacao.FALHOU }
        val aplicam get() = linhas.filter { it.situacao != Situacao.NAO_SE_APLICA }
    }

    /** [agora]: a prova em andamento; nulo com o ensaio parado. [prontas]: o que já saiu neste ensaio. */
    data class Estado(val ultimo: Resultado? = null, val agora: Prova? = null, val prontas: List<Linha> = emptyList())

    private val guardado = contexto.getSharedPreferences("ensaio", Context.MODE_PRIVATE)
    private val _estado = MutableStateFlow(Estado(guardado.getString(ULTIMO, null)?.let { runCatching { FORMATO.decodeFromString(Resultado.serializer(), it) }.getOrNull() }))
    val estado: StateFlow<Estado> = _estado
    private var trabalho: Job? = null

    /** Continua mesmo que a pessoa saia da tela. */
    fun comecar() {
        if (trabalho?.isActive == true) return
        _estado.value = Estado(_estado.value.ultimo, Prova.entries.first())
        trabalho = servicos.escopo.launch { executar() }
    }

    fun parar() { trabalho?.cancel() }

    suspend fun executar() {
        val linhas = mutableListOf<Linha>()
        Conexao.trancada = true
        try {
            val antes = assentar()
            for (prova in Prova.entries) {
                _estado.value = _estado.value.copy(agora = prova, prontas = linhas.toList())
                linhas += if (prova == Prova.REDE) rede(antes) else fazer(prova)
            }
            val resultado = Resultado(System.currentTimeMillis(), linhas)
            guardado.edit { putString(ULTIMO, FORMATO.encodeToString(Resultado.serializer(), resultado)) }
            _estado.value = Estado(resultado)
        } finally {
            Conexao.trancada = false
            _estado.value = Estado(_estado.value.ultimo)
            servicos.downloads.aoAbrir()
        }
    }

    /** O que já vinha pela rede quando ela foi fechada ainda chega por um instante, e não pode contar como uso. */
    private suspend fun assentar(): Long {
        var antes = gastoDeRede()
        repeat(10) { delay(1_000); val depois = gastoDeRede(); if (depois == antes) return depois; antes = depois }
        return antes
    }

    private suspend fun fazer(prova: Prova): Linha = try {
        withTimeout(prova.prazo * 1_000) { withContext(Dispatchers.IO) { uma(prova) } }
    } catch (_: TimeoutCancellationException) {
        Linha(prova, Situacao.FALHOU, Motivo.DEMOROU)
    } catch (erro: CancellationException) {
        throw erro
    } catch (erro: Exception) {
        // Aqui, uma falha qualquer é resposta, não acidente: é isto que o ensaio procura.
        Log.w(MARCA, "Prova que quebrou: $prova", erro)
        Linha(prova, Situacao.FALHOU, Motivo.QUEBROU)
    }

    private suspend fun uma(prova: Prova): Linha {
        fun passou(nome: String = "") = Linha(prova, Situacao.PASSOU, nome = nome)
        fun falta(motivo: Motivo) = Linha(prova, Situacao.FALTA, motivo)
        fun falhou(motivo: Motivo, nome: String = "") = Linha(prova, Situacao.FALHOU, motivo, nome)
        fun pula(motivo: Motivo) = Linha(prova, Situacao.NAO_SE_APLICA, motivo)
        return when (prova) {
            Prova.GUIAS -> servicos.guias.filterNotNull().first().let { if (it.triagem.isNotEmpty() && it.procurar("sangramento").isNotEmpty()) passou() else falhou(Motivo.QUEBROU) }
            Prova.LIVROS -> {
                val livros = servicos.biblioteca.acervo.filterNotNull().first().filter { it.tipo == TipoItem.BIBLIOTECA }
                val ruins = livros.filterNot { livro -> runCatching { servicos.biblioteca.abrir(livro.caminho).let { it.responder(it.artigo(it.artigos / 2).caminho) !is Resposta.NaoTem } }.getOrDefault(false) }
                when {
                    livros.isEmpty() -> falta(Motivo.SEM_LIVRO)
                    ruins.isNotEmpty() -> falhou(Motivo.LIVRO_NAO_ABRE, ruins.joinToString(", ") { it.nome })
                    else -> passou()
                }
            }
            Prova.ARQUIVOS -> servicos.armazenamento.run { medir(); estado.filterNotNull().first() }.let { servicos.guardiao.problemas(it) }
                .let { ruins -> if (ruins.isEmpty()) passou() else falhou(Motivo.ARQUIVO_RUIM, ruins.joinToString(", ") { it.item.nome }) }
            Prova.MAPA -> {
                val mapas = servicos.mapas.prontos()
                val ruins = mapas.ruas.filterNot { ruas -> Pmtiles(mapas.pasta.arquivos.abrirBytes(ruas.caminho)).use { it.amostra() != null } }
                when {
                    mapas.ruas.isEmpty() -> falta(Motivo.SEM_MAPA)
                    ruins.isNotEmpty() -> falhou(Motivo.MAPA_NAO_ABRE, ruins.joinToString(", ") { it.caminho.substringAfterLast('/') })
                    else -> passou()
                }
            }
            Prova.LUGARES -> {
                val mapas = servicos.mapas.prontos()
                val achado = if (mapas.lugares.isEmpty()) null else servicos.lugares.procurar("hospital", null, 1).firstOrNull()
                if (mapas.lugares.isEmpty()) falta(Motivo.SEM_LUGARES) else if (achado == null) falhou(Motivo.QUEBROU) else passou(achado.nome)
            }
            Prova.ROTA -> rota().let { motivo -> if (motivo == null) passou() else if (motivo == Motivo.SEM_ROTAS || motivo == Motivo.SEM_LUGARES) falta(motivo) else falhou(motivo) }
            Prova.IA -> ia().let { motivo ->
                when (motivo) { null -> passou(); Motivo.SEM_MODELO -> falta(motivo); Motivo.SEM_IA, Motivo.IA_DESCANSA -> pula(motivo); else -> falhou(motivo) }
            }
            Prova.VOZ -> {
                withContext(Dispatchers.Main) { servicos.fala.preparar() }
                if (servicos.fala.estado.first { it != Fala.Estado.PREPARANDO } == Fala.Estado.PRONTA) passou() else falta(Motivo.SEM_VOZ)
            }
            Prova.DITADO -> if (podeEscutarSemInternet(contexto)) passou() else pula(Motivo.SEM_DITADO)
            Prova.POSICAO -> if (!servicos.localizacao.permitida()) falta(Motivo.SEM_PERMISSAO_DE_POSICAO) else if (!servicos.localizacao.ligada()) falta(Motivo.POSICAO_DESLIGADA) else passou()
            Prova.BUSSOLA -> if (!servicos.sensores.temBussola) pula(Motivo.SEM_BUSSOLA)
                else if (withTimeoutOrNull(4_000) { servicos.sensores.bussola().firstOrNull() } == null) falhou(Motivo.BUSSOLA_MUDA) else passou()
            Prova.PESSOAIS -> {
                // Registro que o aparelho não decifra mais aparece aqui, e não na hora do aperto.
                if (servicos.pessoais.ilegiveis() == 0) passou() else falhou(Motivo.DADOS_NAO_ABREM)
            }
            Prova.COPIA -> {
                val arquivos = servicos.armazenamento.pasta().arquivos
                if (!servicos.copiaPessoal.ligada.value) falta(Motivo.SEM_COPIA) else if (arquivos.existe(CopiaPessoal.ARQUIVO)) passou() else falhou(Motivo.SEM_COPIA)
            }
            Prova.AVISOS -> if (Avisos.permitidos(contexto)) passou() else falta(Motivo.SEM_AVISOS)
            Prova.REDE -> error("Feita à parte")
        }
    }

    /** Um caminho de verdade, entre dois lugares próximos que o próprio mapa conhece. */
    private suspend fun rota(): Motivo? {
        val mapas = servicos.mapas.prontos()
        if (mapas.rotas.isEmpty()) return Motivo.SEM_ROTAS
        if (mapas.lugares.isEmpty()) return Motivo.SEM_LUGARES
        val pontos = servicos.lugares.procurar("hospital", servicos.ajustes.capital().lugar, 200).map { it.lugar }.filter { Roteirista.quadro(it) in mapas.rotas }
        // Um hospital pode ficar longe de qualquer rua no mapa: três pares bastam para saber se é o roteador que falha.
        val pares = pontos.asSequence().flatMap { a -> pontos.asSequence().map { b -> a to b } }.filter { (a, b) -> a.metrosAte(b) in 800.0..15_000.0 }.take(3).toList()
        if (pares.isEmpty()) return Motivo.SEM_ROTAS
        return if (pares.any { (de, ate) ->
                try { servicos.navegador.rota(de, ate, Transporte.CARRO).total > 0 } catch (erro: RotaImpossivel) { if (erro.falha == FalhaDeRota.MEMORIA) return Motivo.ROTA_NAO_SAI; false }
            }) null else Motivo.ROTA_NAO_SAI
    }

    /** Liga o modelo e espera a primeira palavra. */
    private suspend fun ia(): Motivo? {
        if (!Modelos.possivel) return Motivo.SEM_IA
        if (servicos.modelos.naPasta.filterNotNull().first().emUso == null) return Motivo.SEM_MODELO
        servicos.ia.entrar()
        return try {
            if (!servicos.ia.esperar()) return if (servicos.ia.estado.value is EstadoDaIa.Descansando) Motivo.IA_DESCANSA else Motivo.IA_NAO_LIGA
            if (servicos.ia.responder(Tarefa("Responda em português, com uma palavra.", "Qual é a cor do céu de dia?", limite = 30)).firstOrNull { it.isNotBlank() } == null) Motivo.IA_NAO_LIGA else null
        } finally {
            servicos.ia.sair()
        }
    }

    /** A prova de que nada precisou da internet: o contador do Android para este app não pode ter andado. */
    private fun rede(antes: Long): Linha {
        val gasto = gastoDeRede() - antes
        val local = servicos.conversas.estado.value.ligada || servicos.presenca.ocupacoes.value.any { it == Ocupacao.FAROL || it == Ocupacao.COPIA }
        return when {
            antes < 0 || (gasto > 0 && local) -> Linha(Prova.REDE, Situacao.NAO_SE_APLICA, Motivo.REDE_LOCAL)
            gasto > 0 -> Linha(Prova.REDE, Situacao.FALHOU, Motivo.USOU_REDE)
            else -> Linha(Prova.REDE, Situacao.PASSOU)
        }
    }

    companion object {
        /** Depois disto, o ensaio não conta mais para a nota: o aparelho já mudou. */
        const val VALE = 90 * 86_400_000L
        private const val MARCA = "BornalEnsaio"
        private const val ULTIMO = "ultimo"
        private val FORMATO = Json { ignoreUnknownKeys = true }
    }
}

/** Bytes que este app já trocou por qualquer rede, ou -1 se o aparelho não conta. */
private fun bytesDeRede(): Long {
    val recebidos = TrafficStats.getUidRxBytes(Process.myUid()); val enviados = TrafficStats.getUidTxBytes(Process.myUid())
    return if (recebidos == TrafficStats.UNSUPPORTED.toLong() || enviados == TrafficStats.UNSUPPORTED.toLong()) -1 else recebidos + enviados
}
