package io.github.victorchavespc.bornal

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import io.github.victorchavespc.bornal.atualizacao.Atualizador
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.autonomia.CofreDoApp
import io.github.victorchavespc.bornal.autonomia.Ensaio
import io.github.victorchavespc.bornal.autonomia.Guardiao
import io.github.victorchavespc.bornal.autonomia.ModoPane
import io.github.victorchavespc.bornal.biblioteca.Arquivos
import io.github.victorchavespc.bornal.biblioteca.Biblioteca
import io.github.victorchavespc.bornal.biblioteca.Catalogo
import io.github.victorchavespc.bornal.biblioteca.Documentos
import io.github.victorchavespc.bornal.biblioteca.Downloads
import io.github.victorchavespc.bornal.biblioteca.Guardador
import io.github.victorchavespc.bornal.dados.Banco
import io.github.victorchavespc.bornal.dados.Cofre
import io.github.victorchavespc.bornal.dados.CofreDoAparelho
import io.github.victorchavespc.bornal.dados.CopiaPessoal
import io.github.victorchavespc.bornal.dados.DadosPessoais
import io.github.victorchavespc.bornal.desempenho.Fluidez
import io.github.victorchavespc.bornal.farol.Farol
import io.github.victorchavespc.bornal.farol.Visita
import io.github.victorchavespc.bornal.ferramentas.Cronometros
import io.github.victorchavespc.bornal.ferramentas.Lanterna
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.ferramentas.Sensores
import io.github.victorchavespc.bornal.ferramentas.Sirene
import io.github.victorchavespc.bornal.ferramentas.VigiaDoTempo
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.ia.Ia
import io.github.victorchavespc.bornal.ia.Modelos
import io.github.victorchavespc.bornal.ia.Perguntador
import io.github.victorchavespc.bornal.mapa.Gravador
import io.github.victorchavespc.bornal.mapa.Lugares
import io.github.victorchavespc.bornal.mapa.Mapas
import io.github.victorchavespc.bornal.mapa.MesaDoMapa
import io.github.victorchavespc.bornal.mapa.Navegador
import io.github.victorchavespc.bornal.mapa.Vista
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.pasta.Limpeza
import io.github.victorchavespc.bornal.pessoas.Conversas
import io.github.victorchavespc.bornal.pessoas.PedidoPorRadio
import io.github.victorchavespc.bornal.pessoas.RadioBluetooth
import io.github.victorchavespc.bornal.plantas.OlhoDoBornal
import io.github.victorchavespc.bornal.socorro.SessaoRcp
import io.github.victorchavespc.bornal.som.Fala
import io.github.victorchavespc.bornal.som.OuvidoDoBornal
import io.github.victorchavespc.bornal.som.VozNatural
import io.github.victorchavespc.bornal.ui.Prontos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

open class BornalApp : Application() {
    lateinit var servicos: Servicos
        private set

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Idioma.fixar()
    }

    override fun onConfigurationChanged(nova: Configuration) {
        super.onConfigurationChanged(nova)
        Idioma.fixar()
    }

    /** Atrás de outros apps, o que dá para refazer vai embora: ocupando menos, o Android demora mais a fechar o Bornal. */
    override fun onTrimMemory(nivel: Int) {
        super.onTrimMemory(nivel)
        if (nivel >= TRIM_MEMORY_BACKGROUND) { Prontos.largar(); servicos.mesaDoMapa.retrato = null }
    }

    override fun onCreate() {
        super.onCreate()
        servicos = Servicos(this)
        Avisos.criarCanais(this)
        registerActivityLifecycleCallbacks(servicos.presenca)
        servicos.iniciar()
    }
}

val Context.servicos: Servicos get() = (applicationContext as BornalApp).servicos

/** Peças únicas do app. Criadas sob demanda para a abertura ser rápida. */
class Servicos(app: Application) {
    private val assets = app.assets
    val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val ajustes = Ajustes(app)
    val presenca = Presenca()
    val fluidez by lazy { Fluidez(app) }
    val armazenamento = Armazenamento(app, ajustes)
    private val cofre: Cofre by lazy { CofreDoAparelho() }
    private val banco by lazy { Banco.abrir(app) }
    val pessoais by lazy { DadosPessoais(banco.pessoal(), cofre) }
    val copiaPessoal by lazy { CopiaPessoal(pessoais, cofre, ajustes, armazenamento) }
    val arquivos: Arquivos by lazy { Arquivos(app, armazenamento) { biblioteca } }
    val biblioteca: Biblioteca by lazy { Biblioteca(armazenamento, arquivos, escopo) }
    val guardador by lazy { Guardador(app, escopo, arquivos, armazenamento, presenca) }
    val documentos by lazy { Documentos(app, biblioteca, arquivos) }
    val modelos by lazy { Modelos(app, armazenamento, ajustes, escopo) }
    private val iaSobDemanda = lazy { Ia(app, escopo, armazenamento, modelos, ajustes) }
    val ia by iaSobDemanda
    val perguntador by lazy { Perguntador(escopo, guias, biblioteca, documentos, ia, { pane.estado.value.ligado }) { pessoais } }
    val catalogo by lazy { Catalogo(app) }
    val downloads by lazy { Downloads(app, ajustes, armazenamento) }
    val atualizador by lazy { Atualizador(app, ajustes, presenca) }
    val farol by lazy { Farol(app, escopo, ajustes, presenca, armazenamento, { guias.value }, biblioteca, cofre) }
    val visita by lazy { Visita(app, escopo, armazenamento, presenca, atualizador) }
    val vozNatural by lazy { VozNatural(armazenamento, escopo) }
    val ouvido by lazy { OuvidoDoBornal(armazenamento, escopo) }
    val olho by lazy { OlhoDoBornal(armazenamento, escopo) }
    val fala by lazy { Fala(app, ajustes, escopo, vozNatural.estado) }
    val rcp by lazy { SessaoRcp(app, escopo, presenca) }
    val sensores by lazy { Sensores(app) }
    val localizacao by lazy { Localizacao(app) }
    val lanterna by lazy { Lanterna(app, escopo) }
    val sirene by lazy { Sirene(app) }
    val mapas by lazy { Mapas(app, armazenamento, escopo) }
    val lugares by lazy { Lugares(mapas) }
    val mesaDoMapa by lazy { MesaDoMapa(Vista.ler(ajustes.ultimaVista) ?: Vista.BRASIL) }
    val navegador by lazy { Navegador(app, escopo, mapas, localizacao, fala, presenca, ajustes) }
    val gravador by lazy { Gravador(app, escopo, localizacao, presenca) { pessoais } }
    val cronometros by lazy { Cronometros(app) }
    val vigia by lazy { VigiaDoTempo(app) }
    val radio by lazy { RadioBluetooth(app) }
    val pane by lazy { ModoPane(app, ajustes, presenca) }
    val guardiao by lazy { Guardiao(app, armazenamento, downloads, catalogo, mapas) }
    val limpeza by lazy { Limpeza(app, armazenamento, { mapas.oferecidos() }, downloads::esperados) }
    val ensaio by lazy { Ensaio(app, this) }
    val cofreDeDocumentos by lazy { CofreDoApp(app, escopo, armazenamento, presenca) }
    val conversas by lazy { Conversas(app, escopo, ajustes, presenca, localizacao, cofre, radio) { pessoais } }
    val sinal by lazy { PedidoPorRadio(app, escopo, radio, localizacao, presenca) { conversas } }

    private val _guias = MutableStateFlow<GuiasDoApp?>(null)
    /** Nulo só na primeira fração de segundo, enquanto os guias são lidos. */
    val guias: StateFlow<GuiasDoApp?> = _guias

    /** O que o app arruma sozinho ao abrir, até a limpeza: quem mexe na pasta por fora, como os testes, espera por ela. */
    lateinit var abertura: Job
        private set

    fun iniciar() {
        // Arquivo posto na pasta por outro app, por cabo ou pelo Quick Share aparece ao voltar para cá.
        presenca.aoEntrarNaTela = {
            cofreDeDocumentos.voltouParaATela()
            escopo.launch { armazenamento.medir() }
            escopo.launch { pane.conferir() }
            escopo.launch(Dispatchers.IO) { downloads.aoEntrarNaTela() }
        }
        presenca.aoSairDaTela = {
            atualizador.tentarInstalarDepois()
            cofreDeDocumentos.saiuDaTela()
            if (iaSobDemanda.isInitialized()) ia.saiuDaTela()
            escopo.launch { copiaPessoal.gravarSeMudou() }
        }
        armazenamento.vigiarCartao(escopo)
        pane.aoAbrir()
        if (ajustes.conversaLigada) conversas.ligar()
        escopo.launch(Dispatchers.IO) { _guias.value = GuiasDoApp.ler(assets) }
        abertura = escopo.launch(Dispatchers.IO) {
            armazenamento.reavaliar()
            atualizador.aoAbrir()
            downloads.aoAbrir()
            guardiao.aoAbrir()
            limpeza.fazer()
            documentos.acompanhar(escopo)
            copiaPessoal.acompanhar(escopo)
        }
    }
}

/** Sabe se o app está na tela e se há tarefa que não pode ser interrompida por uma atualização. */
class Presenca : Application.ActivityLifecycleCallbacks {
    private var visiveis = 0
    private val _ocupacoes = MutableStateFlow<Set<Ocupacao>>(emptySet())
    val ocupacoes: StateFlow<Set<Ocupacao>> = _ocupacoes
    val naTela: Boolean get() = visiveis > 0
    var aoSairDaTela: () -> Unit = {}
    /** Toda vez que uma tela do app aparece: reaberto depressa, a tela nova chega antes de o Android encerrar a antiga, e a conta não passa pelo zero. */
    var aoEntrarNaTela: () -> Unit = {}

    fun ocupar(ocupacao: Ocupacao) = _ocupacoes.update { it + ocupacao }

    fun liberar(ocupacao: Ocupacao) = _ocupacoes.update { it - ocupacao }

    override fun onActivityStarted(activity: Activity) {
        visiveis++
        aoEntrarNaTela()
    }

    override fun onActivityStopped(activity: Activity) {
        visiveis--
        if (visiveis == 0 && !activity.isChangingConfigurations) aoSairDaTela()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
