package io.github.victorchavespc.bornal.autonomia

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.biblioteca.Catalogo
import io.github.victorchavespc.bornal.biblioteca.Downloads
import io.github.victorchavespc.bornal.biblioteca.EstadoCatalogo
import io.github.victorchavespc.bornal.mapa.EstadoDaLista
import io.github.victorchavespc.bornal.mapa.Mapas
import io.github.victorchavespc.bornal.nucleo.Defeito
import io.github.victorchavespc.bornal.nucleo.Guarda
import io.github.victorchavespc.bornal.nucleo.Indice
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.Problema
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.VozGravada
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.pasta.EstadoPasta
import io.github.victorchavespc.bornal.servicos
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Confere os arquivos do kit de tempos em tempos, busca de novo o que se estragou e troca o que envelheceu. Trabalha sozinho só em Wi-Fi e na tomada. */
class Guardiao(
    private val contexto: Context, private val armazenamento: Armazenamento, private val downloads: Downloads, private val catalogo: Catalogo, private val mapas: Mapas,
    private val agora: () -> Long = System::currentTimeMillis,
) {
    /**
     * [conferidos]: instante da última leitura inteira de cada arquivo, e [datas], a data de gravação que ele tinha. [estragados]: o arquivo e a data de gravação dele quando o defeito foi visto;
     * se a data mudou, ele já foi trocado. [trocando]: nomes do que a última ronda mandou buscar. [semEspaco]: do que não coube.
     */
    @Serializable
    data class Estado(
        val feitaEm: Long = 0, val conferidos: Map<String, Long> = emptyMap(), val datas: Map<String, Long> = emptyMap(), val estragados: Map<String, Long> = emptyMap(),
        val trocando: List<String> = emptyList(), val semEspaco: List<String> = emptyList(),
    )

    private val guardado = contexto.getSharedPreferences("guardiao", Context.MODE_PRIVATE)
    private val trava = Mutex()
    private val _estado = MutableStateFlow(guardado.getString(ESTADO, null)?.let { runCatching { FORMATO.decodeFromString(Estado.serializer(), it) }.getOrNull() } ?: Estado())
    val estado: StateFlow<Estado> = _estado

    /** Parte já lida, de 0 a 1, durante uma ronda; nulo com o Guardião parado. */
    private val _andamento = MutableStateFlow<Float?>(null)
    val andamento: StateFlow<Float?> = _andamento

    private val _troca = MutableStateFlow(!guardado.getBoolean(SEM_TROCA, false))
    /** A pessoa deixa o Guardião baixar sozinho. */
    val troca: StateFlow<Boolean> = _troca

    fun mudarTroca(sim: Boolean) { guardado.edit { putBoolean(SEM_TROCA, !sim) }; _troca.value = sim }

    fun aoAbrir() {
        val condicoes = Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresCharging(true).setRequiresBatteryNotLow(true).build()
        WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(
            DIARIO, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<Ronda>(1, TimeUnit.DAYS).setConstraints(condicoes).build(),
        )
    }

    /** A pessoa pediu: relê tudo já, com ou sem internet e tomada. */
    fun conferirTudo() {
        _andamento.value = 0f
        WorkManager.getInstance(contexto).enqueueUniqueWork(AGORA, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<Ronda>().setInputData(workDataOf(TUDO to true)).build())
    }

    /** O que está faltando ou estragado agora, contando o que só a leitura inteira mostrou. */
    fun problemas(pasta: EstadoPasta, estado: Estado = _estado.value): List<Problema> {
        val rapidos = pasta.pasta.conferir(completo = false)
        val vistos = rapidos.map { it.item.caminho }.toSet()
        return rapidos + pasta.indice.itens.filter { it.caminho !in vistos && estado.estragados[it.caminho] == dataDe(pasta.pasta, it.caminho) }.map { Problema(it, Defeito.CONTEUDO) }
    }

    /** O que pode ser baixado de novo para consertar o kit, pela última lista guardada. */
    suspend fun consertos(pasta: EstadoPasta): List<Pacote> { catalogo.lembrar(); mapas.lembrar(); return Guarda.paraRepor(problemas(pasta), disponiveis()) }

    private fun dataDe(pasta: PastaBornal, caminho: String) = pasta.arquivos.resolver(caminho).lastModified()

    private fun disponiveis(): List<Pacote> =
        (catalogo.estado.value as? EstadoCatalogo.Pronto)?.pacotes.orEmpty() + (mapas.lista.value as? EstadoDaLista.Pronta)?.lista?.pacotes.orEmpty() + ModelosDeIa.TODOS + listOfNotNull(VozGravada.ATUAL)

    /** [tudo]: relê até o que foi lido há pouco. Interrompida, continua depois do ponto em que parou. */
    suspend fun ronda(tudo: Boolean, parado: () -> Boolean) = withContext(Dispatchers.IO) {
        trava.withLock {
            _andamento.value = 0f
            try {
                val pasta = armazenamento.pasta()
                val completa = reler(pasta, tudo, parado)
                refazerInstalador(pasta)
                armazenamento.medir()
                if (completa) {
                    // Sem internet, vale a última lista guardada.
                    catalogo.consultar(); mapas.consultar()
                    val estado = armazenamento.estado.value ?: return@withLock
                    if (_troca.value) trocar(estado)
                    mudar { it.copy(feitaEm = agora()) }
                }
            } finally {
                _andamento.value = null
            }
        }
    }

    private suspend fun reler(pasta: PastaBornal, tudo: Boolean, parado: () -> Boolean): Boolean {
        val indice = pasta.lerIndice()
        val caminhos = indice.itens.map { it.caminho }.toSet()
        mudar { it.copy(conferidos = it.conferidos.filterKeys(caminhos::contains), datas = it.datas.filterKeys(caminhos::contains), estragados = it.estragados.filterKeys(caminhos::contains)) }
        val (mudados, faltando) = pasta.conferir(completo = false).partition { it.defeito == Defeito.TAMANHO && editado(it.item, dataDe(pasta, it.item.caminho)) }.run { first.map { it.item } to second.map { it.item }.toSet() }
        val fila = ((if (tudo) indice.itens else Guarda.paraReler(indice, _estado.value.conferidos, agora())) + mudados).distinct().filter { it !in faltando }
        val total = fila.sumOf { it.tamanho }.coerceAtLeast(1)
        var lidos = 0L
        val novos = mutableListOf<String>()
        for (item in fila) {
            if (parado()) break
            val data = dataDe(pasta, item.caminho)
            val soma = try {
                pasta.arquivos.sha256(item.caminho) { quantos -> if (parado()) throw Interrompida(); _andamento.value = ((lidos + quantos).toFloat() / total).coerceIn(0f, 1f) }
            } catch (_: Interrompida) {
                break
            } catch (erro: IOException) {
                Log.w(MARCA, "Arquivo que não se deixa ler: ${item.caminho}", erro)
                null
            }
            lidos += item.tamanho
            // Trocado ou apagado durante a leitura: a conferência valia para o outro.
            if (item !in pasta.lerIndice().itens || dataDe(pasta, item.caminho) != data) continue
            when {
                soma == item.sha256 -> mudar { it.copy(conferidos = it.conferidos + (item.caminho to agora()), datas = it.datas + (item.caminho to data), estragados = it.estragados - item.caminho) }
                soma != null && editado(item, data) -> {
                    armazenamento.incluir(item.copy(sha256 = soma, tamanho = pasta.arquivos.tamanho(item.caminho)))
                    mudar { it.copy(conferidos = it.conferidos + (item.caminho to agora()), datas = it.datas + (item.caminho to data), estragados = it.estragados - item.caminho) }
                }
                else -> {
                    if (item.caminho !in _estado.value.estragados) novos += item.nome
                    mudar { it.copy(conferidos = it.conferidos + (item.caminho to agora()), estragados = it.estragados + (item.caminho to data)) }
                }
            }
        }
        if (novos.isNotEmpty()) Avisos.guardiao(contexto, contexto.getString(R.string.guardiao_achou_texto, novos.joinToString(", ")))
        return !parado()
    }

    /** Arquivo da própria pessoa, gravado depois da última conferência: ela o mudou. Estrago de verdade não mexe na data. */
    private fun editado(item: ItemIndice, data: Long) = item.pacote.isEmpty() && item.tipo != TipoItem.APP && _estado.value.datas[item.caminho].let { it != null && it != data }

    /** O instalador da pasta é cópia do app instalado: não precisa de internet para voltar. */
    private suspend fun refazerInstalador(pasta: PastaBornal) {
        if (PastaBornal.INSTALADOR !in _estado.value.estragados) return
        pasta.arquivos.apagar(PastaBornal.INSTALADOR)
        armazenamento.reavaliar()
        mudar { it.copy(estragados = it.estragados - PastaBornal.INSTALADOR) }
    }

    private suspend fun trocar(estado: EstadoPasta) {
        val disponiveis = disponiveis()
        val pedidos = (Guarda.paraRepor(problemas(estado), disponiveis) + Guarda.paraAtualizar(estado.indice, disponiveis, LocalDate.now().toEpochDay())).distinctBy { it.id }
        var livre = armazenamento.livre() - FOLGA
        val (cabem, naoCabem) = pedidos.sortedBy { it.tamanho }.partition { pacote -> (pacote.tamanho <= livre).also { if (it) livre -= pacote.tamanho } }
        downloads.pedirSemCobranca(cabem)
        mudar { it.copy(trocando = cabem.map { p -> p.nome }, semEspaco = naoCabem.map { p -> p.nome }) }
    }

    private fun mudar(troca: (Estado) -> Estado) = synchronized(this) {
        val novo = troca(_estado.value)
        guardado.edit { putString(ESTADO, FORMATO.encodeToString(Estado.serializer(), novo)) }
        _estado.value = novo
    }

    private class Interrompida : RuntimeException()

    class Ronda(contexto: Context, dados: WorkerParameters) : CoroutineWorker(contexto, dados) {
        override suspend fun doWork(): Result {
            val servicos = applicationContext.servicos
            val tudo = inputData.getBoolean(TUDO, false)
            // Em pane, a bateria e o carregador valem mais que a conferência, a não ser que a pessoa peça.
            if (tudo || !servicos.pane.estado.value.ligado) servicos.guardiao.ronda(tudo) { isStopped }
            if (!isStopped) servicos.limpeza.fazer()
            return Result.success()
        }
    }

    companion object {
        private const val MARCA = "BornalGuardiao"
        private const val DIARIO = "guardiao"
        private const val AGORA = "guardiao-agora"
        private const val TUDO = "tudo"
        private const val ESTADO = "estado"
        private const val SEM_TROCA = "sem_troca"
        /** Espaço que o Guardião nunca ocupa: é da pessoa. */
        private const val FOLGA = 2L shl 30
        private val FORMATO = Json { ignoreUnknownKeys = true }
    }
}
