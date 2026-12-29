package io.github.victorchavespc.bornal

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.Looper
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.autonomia.ChaveDaDigital
import io.github.victorchavespc.bornal.autonomia.CofreDoApp
import io.github.victorchavespc.bornal.autonomia.CofreDoApp.Estado.Aberto
import io.github.victorchavespc.bornal.autonomia.CofreDoApp.Estado.Fechado
import io.github.victorchavespc.bornal.autonomia.Ensaio
import io.github.victorchavespc.bornal.autonomia.Guardiao
import io.github.victorchavespc.bornal.autonomia.ModoPane
import io.github.victorchavespc.bornal.autonomia.Preparacao
import io.github.victorchavespc.bornal.ferramentas.RecebeAlarme
import io.github.victorchavespc.bornal.nucleo.Conexao
import io.github.victorchavespc.bornal.nucleo.Defeito
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.LivroDeProva
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.Preparo
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.pasta.Disco
import io.github.victorchavespc.bornal.ui.Aparencia
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

private const val HORA = 3_600_000L

/** Modo Pane, Guardião, Ensaio e Cofre com a pasta de verdade. A internet, o relógio e a digital são de mentira. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = AppDeTeste::class)
class AutonomiaTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppDeTeste>()
    private val servicos get() = app.servicos
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var hora = 1_800_000_000_000L
    private var internet = true

    @Before fun preparar() = runBlocking<Unit> {
        // Nenhum teste daqui pode sair para a internet de verdade.
        Conexao.trancada = true
        servicos.armazenamento.reavaliar()
    }

    @After fun fechar() { Conexao.trancada = false; escopo.cancel() }

    private suspend fun <T> comPrazo(tarefa: suspend () -> T): T = withTimeout(20_000) { tarefa() }

    /** O ensaio usa a linha principal do app, que aqui é a do próprio teste. */
    private fun completar(ensaio: Ensaio) {
        val feito = escopo.launch { ensaio.executar() }
        val limite = System.currentTimeMillis() + 120_000
        while (feito.isActive && System.currentTimeMillis() < limite) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
        assertTrue(feito.isCompleted)
    }

    // Modo Pane

    private fun pane() = ModoPane(app, servicos.ajustes, servicos.presenca, { internet }) { hora }
    private fun bateria(nivel: Int, tomada: Boolean = false) = app.sendStickyBroadcast(
        Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, nivel).putExtra(BatteryManager.EXTRA_SCALE, 100).putExtra(BatteryManager.EXTRA_PLUGGED, if (tomada) 1 else 0),
    )

    @Test fun paneSoEOferecidaDepoisDeHorasEAceitaAgoraNao() = runBlocking<Unit> {
        val pane = pane()
        internet = false; pane.conferir(); assertFalse(pane.estado.value.oferecer)
        hora += 5 * HORA; pane.conferir(); assertTrue(pane.estado.value.oferecer)
        pane.dispensar(); assertFalse(pane.estado.value.oferecer)
        // A mesma falta não volta a incomodar, nem com o app fechado no meio.
        hora += HORA; pane.conferir(); assertFalse(pane.estado.value.oferecer)
        val depois = pane(); depois.conferir(); assertFalse(depois.estado.value.oferecer)
        internet = true; depois.conferir(); internet = false; depois.conferir()
        hora += 5 * HORA; depois.conferir(); assertTrue("Outra falta, outra oferta", depois.estado.value.oferecer)
    }

    @Test fun modoAviaoEscolhidoNaoEPane() = runBlocking<Unit> {
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        val pane = pane()
        internet = false; pane.conferir(); hora += 9 * HORA; pane.conferir()
        assertFalse(pane.estado.value.oferecer)
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
    }

    @Test fun paneLigadaEscureceLembraEDevolveTudoNoFim() = runBlocking<Unit> {
        // Até o Android 10, o WorkManager põe um alarme dele, quando quer: só contam os do Bornal.
        fun lembretes() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.count { shadowOf(it.operation).savedIntent.component?.className == RecebeAlarme::class.java.name }
        servicos.ajustes.mudarAparencia(Aparencia.AUTOMATICA)
        val pane = pane()
        hora = System.currentTimeMillis()
        pane.ligar()
        assertEquals(Aparencia.ESCURA, servicos.ajustes.aparencia.value); assertTrue(Ocupacao.MODO_PANE in servicos.presenca.ocupacoes.value)
        assertEquals("Um lembrete por etapa que ainda vem", pane.etapas.size - 1, lembretes())
        val passo = pane.etapas.first().passos.first()
        pane.marcar(passo, true)
        val reaberta = pane()
        assertTrue(reaberta.estado.value.ligado); assertEquals(setOf(passo.id), reaberta.estado.value.feitos)
        // A internet some e volta: o app avisa, mas quem desliga é a pessoa.
        internet = false; reaberta.conferir(); assertFalse(reaberta.estado.value.voltou)
        internet = true; reaberta.conferir(); assertTrue(reaberta.estado.value.voltou); assertTrue(reaberta.estado.value.ligado)
        reaberta.desligar()
        assertEquals(Aparencia.AUTOMATICA, servicos.ajustes.aparencia.value); assertFalse(Ocupacao.MODO_PANE in servicos.presenca.ocupacoes.value)
        assertEquals(0, lembretes()); assertTrue(reaberta.estado.value.feitos.isEmpty())
    }

    @Test fun lembreteDaPaneViraAviso() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val pane = servicos.pane
        pane.ligar(); pane.lembrar(1)
        val aviso = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertTrue(aviso.extras.getCharSequence("android.title").toString().contains(pane.etapas[1].titulo))
        pane.desligar(); assertTrue(shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.isEmpty())
        pane.lembrar(1); assertTrue("Desligado não lembra", shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.isEmpty())
    }

    @Test fun bateriaSoTemContaDepoisDeMedir() {
        val pane = pane()
        bateria(80); pane.medirBateria(); assertNull(pane.horasDeBateria(pane.estado.value.medidas))
        hora += HORA; bateria(76); pane.medirBateria()
        assertEquals(19.0, pane.horasDeBateria(pane.estado.value.medidas)!!, 0.2)
        hora += HORA; bateria(80, tomada = true); pane.medirBateria(); assertNull(pane.horasDeBateria(pane.estado.value.medidas))
    }

    // Guardião

    private suspend fun por(caminho: String, conteudo: ByteArray, tipo: TipoItem, pacote: String = "", nome: String = caminho.substringAfterLast('/')) {
        val gravado = servicos.armazenamento.pasta().arquivos.gravar(caminho) { it.write(conteudo) }
        servicos.armazenamento.incluir(ItemIndice(caminho, tipo, "1", nome, gravado.tamanho, gravado.sha256, pacote))
    }

    /** Muda um byte sem mexer na data nem no tamanho, como um armazenamento que falha. */
    private suspend fun estragar(caminho: String) {
        val arquivo = servicos.armazenamento.pasta().arquivos.resolver(caminho)
        val data = arquivo.lastModified()
        arquivo.writeBytes(arquivo.readBytes().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() })
        arquivo.setLastModified(data)
    }

    private fun guardiao() = Guardiao(app, servicos.armazenamento, servicos.downloads, servicos.catalogo, servicos.mapas) { hora }

    @Test fun guardiaoAchaOEstragoEPedeDeNovoSoOQueTemOrigem() = runBlocking<Unit> {
        hora = System.currentTimeMillis()
        val modelo = ModelosDeIa.E2B
        por("biblioteca/documentos/meu.txt", ByteArray(5_000) { 1 }, TipoItem.DOCUMENTO)
        por("ia/prova.bin", ByteArray(5_000) { 2 }, TipoItem.IA, modelo.id)
        val guardiao = guardiao()
        guardiao.ronda(tudo = false) { false }
        suspend fun problemas() = servicos.armazenamento.run { medir(); guardiao.problemas(estado.value!!) }
        assertTrue(problemas().isEmpty()); assertEquals(hora, guardiao.estado.value.feitaEm)
        estragar("biblioteca/documentos/meu.txt"); estragar("ia/prova.bin")
        assertTrue("O olhar rápido não vê troca de um byte", problemas().isEmpty())
        // Lido há pouco: a ronda do dia não relê; a pedida pela pessoa, sim.
        guardiao.ronda(tudo = false) { false }; assertTrue(problemas().isEmpty())
        guardiao.ronda(tudo = true) { false }
        assertEquals(setOf("biblioteca/documentos/meu.txt", "ia/prova.bin"), problemas().filter { it.defeito == Defeito.CONTEUDO }.map { it.item.caminho }.toSet())
        assertEquals(listOf(modelo.id), guardiao.consertos(servicos.armazenamento.estado.value!!).map { it.id })
        // Num disco apertado, o que não cabe é dito em vez de tentado.
        val estado = guardiao.estado.value
        assertEquals(listOf(modelo.nome), estado.trocando + estado.semEspaco)
        assertEquals(estado.trocando.size, servicos.downloads.fila.value.count { it.pacote.id == modelo.id && it.soSemCobranca })
        // Reposto o arquivo, o problema some sem esperar outra ronda, e a memória sobrevive ao app fechado.
        assertEquals(2, guardiao().problemas(servicos.armazenamento.estado.value!!).size)
        servicos.armazenamento.pasta().arquivos.resolver("ia/prova.bin").run { writeBytes(ByteArray(5_000) { 2 }); setLastModified(hora + 5_000) }
        assertEquals(listOf("biblioteca/documentos/meu.txt"), problemas().map { it.item.caminho })
        servicos.downloads.cancelar(modelo.id)
    }

    @Test fun documentoQueAPessoaEditouNaoEEstrago() = runBlocking<Unit> {
        hora = System.currentTimeMillis()
        por("biblioteca/documentos/lista.txt", "pilha".toByteArray(), TipoItem.DOCUMENTO)
        val guardiao = guardiao()
        guardiao.ronda(tudo = true) { false }
        servicos.armazenamento.pasta().arquivos.resolver("biblioteca/documentos/lista.txt").run { writeText("vela, fósforo e pilha"); setLastModified(hora + 60_000) }
        hora += HORA; guardiao.ronda(tudo = false) { false }
        servicos.armazenamento.medir()
        assertTrue(guardiao.problemas(servicos.armazenamento.estado.value!!).isEmpty())
        // Já o estrago depois da edição não passa por edição.
        estragar("biblioteca/documentos/lista.txt"); guardiao.ronda(tudo = true) { false }; servicos.armazenamento.medir()
        assertEquals(1, guardiao.problemas(servicos.armazenamento.estado.value!!).size)
    }

    @Test fun rondaInterrompidaNaoSeDizFeita() = runBlocking<Unit> {
        por("ia/prova.bin", ByteArray(5_000) { 2 }, TipoItem.OUTRO)
        val guardiao = guardiao()
        guardiao.ronda(tudo = true) { true }
        assertEquals(0L, guardiao.estado.value.feitaEm); assertNull(guardiao.andamento.value)
    }

    // Ensaio

    @Test fun ensaioMostraOQueFaltaEOQueFunciona() = runBlocking<Unit> {
        servicos.armazenamento.pasta().arquivos.gravar("biblioteca/bom.zim") { it.write(LivroDeProva.montar(linkedMapOf("Abrigo" to "Folhas secas."), zstd = false)) }
        servicos.armazenamento.medir()
        comPrazo { servicos.biblioteca.acervo.first { lista -> lista.orEmpty().any { "bom.zim" in it.caminho } } }
        val gasto = 100L
        val ensaio = Ensaio(app, servicos) { gasto }
        completar(ensaio)
        assertFalse("A internet volta no fim", Conexao.trancada)
        val linhas = ensaio.estado.value.ultimo!!.linhas.associateBy { it.prova }
        assertEquals(Ensaio.Prova.entries.toSet(), linhas.keys)
        fun situacao(prova: Ensaio.Prova) = linhas.getValue(prova).run { situacao to motivo }
        listOf(Ensaio.Prova.GUIAS, Ensaio.Prova.LIVROS, Ensaio.Prova.ARQUIVOS, Ensaio.Prova.REDE).forEach { assertEquals("$it", Ensaio.Situacao.PASSOU to null, situacao(it)) }
        assertEquals(Ensaio.Situacao.FALTA to Ensaio.Motivo.SEM_MAPA, situacao(Ensaio.Prova.MAPA))
        assertEquals(Ensaio.Situacao.FALTA to Ensaio.Motivo.SEM_ROTAS, situacao(Ensaio.Prova.ROTA))
        assertEquals(Ensaio.Situacao.FALTA to Ensaio.Motivo.SEM_COPIA, situacao(Ensaio.Prova.COPIA))
        assertEquals(ensaio.estado.value.ultimo, Ensaio(app, servicos).estado.value.ultimo)

        // Arquivo cortado e função que foi à internet aparecem como falha. A cada olhada depois da primeira prova, o contador andou.
        servicos.armazenamento.pasta().arquivos.resolver("biblioteca/bom.zim").run { writeBytes(readBytes().copyOf(300)) }
        lateinit var curioso: Ensaio
        curioso = Ensaio(app, servicos) { if (curioso.estado.value.prontas.isEmpty()) gasto else gasto + 1 }
        completar(curioso)
        val ruins = curioso.estado.value.ultimo!!.falhariam.associate { it.prova to it.motivo }
        assertEquals(Ensaio.Motivo.ARQUIVO_RUIM, ruins[Ensaio.Prova.ARQUIVOS]); assertEquals(Ensaio.Motivo.USOU_REDE, ruins[Ensaio.Prova.REDE])
    }

    @Test fun notaSobeComOQueAPessoaPrepara() = runBlocking<Unit> {
        val preparacao = comPrazo { Preparacao.acompanhar(servicos).first() }
        assertEquals(0, preparacao.documentos)
        val antes = preparacao.nota()
        assertTrue(antes.falta.any { it.preparo == Preparo.AGUA })
        val cofre = cofre(); cofre.criar("senha comprida"); cofre.guardar(listOf(arquivo("rg.txt", "123"))) { "RG" }
        val depois = comPrazo { Preparacao.acompanhar(servicos).first() }
        assertEquals(1, depois.documentos); assertTrue(depois.nota().nota > antes.nota)
    }

    // Cofre

    /** A chave que só a digital solta, sem Keystore. [vale] falso imita outra digital cadastrada no celular. */
    private class DigitalDeMentira(var tem: Boolean = true) : ChaveDaDigital {
        var chave: SecretKey? = null
        override fun disponivel() = tem
        override fun paraGuardar(): Cipher { chave = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey(); return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, chave) } }
        override fun paraAbrir(iv: ByteArray) = chave?.let { Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, it, GCMParameterSpec(128, iv)) } }
        override fun esquecer() { chave = null }
    }

    private fun cofre(digital: ChaveDaDigital = DigitalDeMentira(false)) = CofreDoApp(app, escopo, servicos.armazenamento, servicos.presenca, digital)
    private fun arquivo(nome: String, texto: String): Uri = Uri.fromFile(File(app.cacheDir, nome).apply { writeText(texto) })
    private val CofreDoApp.abertos get() = (estado.value as Aberto).documentos

    @Test fun cofreGuardaFechaEAbreComASenha() = runBlocking<Unit> {
        val cofre = cofre()
        cofre.reler(); assertEquals(CofreDoApp.Estado.SemCofre, cofre.estado.value)
        cofre.criar("senha comprida"); assertTrue(cofre.abertos.isEmpty())
        cofre.guardar(listOf(arquivo("rg.txt", "identidade 123"), arquivo("receita.txt", "remédio"))) { it.lastPathSegment!! }
        assertEquals(listOf("receita.txt", "rg.txt"), cofre.abertos.map { it.nome }); assertEquals(2, cofre.recado.value?.quantos)
        val rg = cofre.abertos.last()
        assertEquals("identidade 123", cofre.ler(rg.id)!!.toString(Charsets.UTF_8))
        val pasta = servicos.armazenamento.pasta().arquivos
        assertTrue("Nada fica aberto na pasta", pasta.raiz.walk().filter { it.isFile }.none { "identidade 123" in it.readBytes().toString(Charsets.ISO_8859_1) })
        cofre.fechar(); comPrazo { cofre.estado.first { it is Fechado } }
        assertNull(cofre.ler(rg.id))
        cofre.abrirComSenha("senha errada"); assertTrue((cofre.estado.value as Fechado).senhaErrada)
        cofre.abrirComSenha("senha comprida"); assertEquals(2, cofre.abertos.size)
        cofre.renomear(rg.id, "Identidade"); assertEquals(listOf("Identidade", "receita.txt"), cofre.abertos.map { it.nome })
        cofre.trocarSenha("outra senha"); cofre.apagar(rg.id); assertEquals(1, cofre.abertos.size)
        val reaberto = cofre(); reaberto.abrirComSenha("outra senha"); assertEquals(1, reaberto.abertos.size)
    }

    /** Só acontece se o app cair no meio da leitura, no Android 10: lá o documento passa por um arquivo antes de chegar ao leitor. */
    @Test fun copiaSemSenhaQueSobrouSaiAoAbrirOApp() {
        val sobra = File(app.cacheDir, "cofre").apply { mkdirs() }.resolve("documento.parcial").apply { writeText("conteudo secreto") }
        cofre(); assertFalse(sobra.exists())
    }

    @Test fun leitorDePdfRecebeArquivoSemRastro() = runBlocking<Unit> {
        val cofre = cofre(); cofre.criar("senha comprida"); cofre.guardar(listOf(arquivo("a.pdf", "conteudo secreto"))) { "a.pdf" }
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            cofre.arquivoParaLer(cofre.abertos.single().id)!!.use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { lido -> assertEquals("conteudo secreto", lido.readBytes().toString(Charsets.UTF_8)) } }
            assertTrue(File(app.cacheDir, "cofre").listFiles().orEmpty().isEmpty())
        }
    }

    @Test fun digitalAbreAteOutraDigitalSerCadastrada() = runBlocking<Unit> {
        val digital = DigitalDeMentira()
        val cofre = cofre(digital)
        cofre.criar("senha comprida"); assertFalse((cofre.estado.value as Aberto).comDigital)
        cofre.ligarDigital(cofre.cifraParaGuardar()); assertTrue((cofre.estado.value as Aberto).comDigital)
        val reaberto = cofre(digital); reaberto.reler(); assertTrue((reaberto.estado.value as Fechado).comDigital)
        reaberto.abrirComDigital(reaberto.cifraParaAbrir()!!); assertTrue(reaberto.estado.value is Aberto)
        digital.chave = null
        val depois = cofre(digital); depois.reler(); assertNull(depois.cifraParaAbrir())
        assertFalse((depois.estado.value as Fechado).comDigital)
        depois.abrirComSenha("senha comprida"); assertTrue(depois.estado.value is Aberto)
    }

    @Test fun copiaVoltaEmOutroCelularSoComASenha() = runBlocking<Unit> {
        val cofre = cofre(); cofre.criar("senha comprida"); cofre.guardar(listOf(arquivo("rg.txt", "identidade 123"))) { "RG" }
        val disco = File(app.cacheDir, "pendrive").apply { mkdirs() }
        cofre.copiar(Disco("Pendrive", disco.path, 1L shl 30))
        assertEquals(R.plurals.cofre_copiado, cofre.recado.value?.texto); assertTrue(cofre.copiadoEm > 0)
        val copia = disco.listFiles()!!.single(); assertEquals(cofre.nomeDaCopia(), copia.name)
        assertFalse("identidade 123" in copia.readBytes().toString(Charsets.ISO_8859_1))
        val emArquivo = File(app.cacheDir, "copia.zip"); cofre.copiar(Uri.fromFile(emArquivo)); assertTrue(emArquivo.length() > 0)

        // Celular novo: a pasta não tem cofre nenhum.
        servicos.armazenamento.pasta().arquivos.run { apagar(listar("pessoal").first { "cofre-" in it }.substringBeforeLast('/')) }
        app.getSharedPreferences("cofre", 0).edit().clear().commit()
        val novo = cofre()
        novo.trazer(Uri.fromFile(copia), "senha errada"); assertEquals(R.string.cofre_senha_da_copia, novo.recado.value?.texto); assertEquals(CofreDoApp.Estado.SemCofre, novo.estado.value)
        novo.trazer(Uri.fromFile(copia), "senha comprida"); assertEquals("identidade 123", novo.ler(novo.abertos.single().id)!!.toString(Charsets.UTF_8))
        novo.trazer(Uri.fromFile(copia), "senha comprida"); assertEquals("Trazer de novo não repete", 0, novo.recado.value?.quantos)
    }

    @Test fun cofreFechaSozinhoLongeDaTela() = runBlocking<Unit> {
        val cofre = cofre(); cofre.criar("senha comprida")
        cofre.saiuDaTela(); ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(30)); cofre.voltouParaATela(); assertTrue(cofre.estado.value is Aberto)
        // Escolhendo um arquivo em outro app, ele espera mais.
        cofre.vaiVoltar(); cofre.saiuDaTela(); ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(120)); cofre.voltouParaATela(); assertTrue(cofre.estado.value is Aberto)
        cofre.saiuDaTela(); ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(90)); cofre.voltouParaATela()
        comPrazo { cofre.estado.first { it is Fechado } }
        cofre.guardar(listOf(arquivo("x.txt", "x"))) { "x" }; assertEquals(R.string.cofre_ja_fechou, cofre.recado.value?.texto)
    }
}
