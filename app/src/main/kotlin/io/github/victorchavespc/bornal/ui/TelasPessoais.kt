package io.github.victorchavespc.bornal.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.dados.Casa
import io.github.victorchavespc.bornal.dados.Contato
import io.github.victorchavespc.bornal.dados.Ficha
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Mantimento
import io.github.victorchavespc.bornal.dados.Plano
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.ferramentas.VigiaDeValidade
import io.github.victorchavespc.bornal.impressao.Campo
import io.github.victorchavespc.bornal.nucleo.Alimento
import io.github.victorchavespc.bornal.nucleo.Estoque
import io.github.victorchavespc.bornal.nucleo.TipoDeMantimento
import io.github.victorchavespc.bornal.servicos
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** Guarda o formulário se o Android fechar o app no meio da digitação. */
private fun <T> guardar(formato: KSerializer<T>) = Saver<T, String>(save = { Json.encodeToString(formato, it) }, restore = { Json.decodeFromString(formato, it) })

@Composable
private fun Campo(rotulo: Int, valor: String, linhas: Int = 1, tipo: KeyboardType = KeyboardType.Text, modifier: Modifier = Modifier.fillMaxWidth(), aoMudar: (String) -> Unit) =
    Campo(
        valor, aoMudar, modifier, stringResource(rotulo), linhas = linhas..if (linhas == 1) 1 else Int.MAX_VALUE,
        teclas = KeyboardOptions(keyboardType = tipo, capitalization = if (tipo == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None),
    )

/** Lista de nome e telefone que cresce e encolhe. */
@Composable
private fun CamposDeContato(contatos: List<Contato>, aoMudar: (List<Contato>) -> Unit) {
    contatos.forEachIndexed { i, contato ->
        fun trocar(novo: Contato) = aoMudar(contatos.toMutableList().also { it[i] = novo })
        Cartao {
            Campo(R.string.contato_nome, contato.nome) { trocar(contato.copy(nome = it)) }
            Campo(R.string.contato_telefone, contato.telefone, tipo = KeyboardType.Phone) { trocar(contato.copy(telefone = it)) }
            PeDoCartao { BotaoLeve(stringResource(R.string.tirar_contato), perigo = true, icone = R.drawable.ic_apagar) { aoMudar(contatos.filterIndexed { n, _ -> n != i }) } }
        }
    }
    BotaoContorno(stringResource(R.string.mais_contato), icone = R.drawable.ic_mais) { aoMudar(contatos + Contato()) }
}

private fun Contato.linha() = listOf(nome, telefone).filter(String::isNotBlank).joinToString(": ")
private fun List<Contato>.preenchidos() = filter { it.nome.isNotBlank() || it.telefone.isNotBlank() }

// Ficha médica

@Composable
fun TelaFichas(fichas: List<Guardado<Ficha>>, aoVoltar: () -> Unit, aoAbrir: (String?) -> Unit) = Tela(
    titulo = stringResource(R.string.ficha_titulo), aoVoltar = aoVoltar, rodape = { BotaoCheio(stringResource(R.string.ficha_nova), icone = R.drawable.ic_mais) { aoAbrir(null) } },
) {
    if (fichas.isEmpty()) Vazio(R.drawable.gravura_socorros, stringResource(R.string.ficha_explica)) else {
        Fraco(stringResource(R.string.ficha_explica))
        Grupo { fichas.sortedBy { it.valor.nome.lowercase() }.forEach { ficha ->
            Linha(ficha.valor.nome.ifBlank { stringResource(R.string.ficha_sem_nome) }, listOf(ficha.valor.sangue, ficha.valor.alergias).filter(String::isNotBlank).joinToString(", ").ifEmpty { null }, R.drawable.ic_ficha, Papel.BARRO) { aoAbrir(ficha.id) }
        } }
    }
}

/** Todos os campos, para o papel: o que está em branco se completa à caneta. */
internal fun Ficha.campos(contexto: Context): List<Campo> {
    fun campo(nome: Int, valor: String, linhas: Int) = Campo(contexto.getString(nome), valor, linhas)
    return listOf(
        campo(R.string.ficha_nome, nome, 1), campo(R.string.ficha_nascimento, nascimento, 1), campo(R.string.ficha_sangue, sangue, 1), campo(R.string.ficha_alergias, alergias, 2), campo(R.string.ficha_remedios, remedios, 4),
        campo(R.string.ficha_doencas, doencas, 2), campo(R.string.ficha_observacoes, observacoes, 2), campo(R.string.ficha_contatos, contatos.preenchidos().joinToString("\n") { it.linha() }, 3),
    )
}

/** Como o socorrista vê: letra grande, o mais urgente primeiro. */
@Composable
fun FichaParaLer(ficha: Ficha, aoLigar: (String) -> Unit) {
    Text(ficha.nome, style = MaterialTheme.typography.displaySmall)
    if (ficha.nascimento.isNotBlank()) Text(stringResource(R.string.ficha_nasceu, ficha.nascimento), style = MaterialTheme.typography.titleMedium)
    listOf(R.string.ficha_sangue to ficha.sangue, R.string.ficha_alergias to ficha.alergias, R.string.ficha_remedios to ficha.remedios, R.string.ficha_doencas to ficha.doencas, R.string.ficha_observacoes to ficha.observacoes)
        .filter { it.second.isNotBlank() }
        .forEach { (nome, valor) -> Cartao(stringResource(nome), if (nome == R.string.ficha_alergias) Tom.ERRO else Tom.NEUTRO) { Text(valor, style = MaterialTheme.typography.titleLarge) } }
    ficha.contatos.preenchidos().forEach { BotaoSocorro(it.linha()) { aoLigar(it.telefone) } }
}

@Composable
fun TelaVerFicha(ficha: Ficha, aoVoltar: () -> Unit, aoMudar: () -> Unit, aoImprimir: (() -> Unit)? = null, aoLigar: (String) -> Unit) = Tela(
    titulo = stringResource(R.string.ficha_titulo), aoVoltar = aoVoltar,
    rodape = {
        LadoALado(
            { BotaoContorno(stringResource(R.string.mudar), icone = R.drawable.ic_editar, aoTocar = aoMudar) },
            aoImprimir?.let { { BotaoContorno(stringResource(R.string.imprimir_curto), icone = R.drawable.ic_imprimir, aoTocar = it) } },
        )
    },
) { FichaParaLer(ficha, aoLigar) }

@Composable
fun TelaMudarFicha(inicial: Ficha, nova: Boolean, aoVoltar: () -> Unit, aoSalvar: (Ficha) -> Unit, aoApagar: () -> Unit) {
    var ficha by rememberSaveable(inicial, stateSaver = guardar(Ficha.serializer())) { mutableStateOf(inicial) }
    var perguntando by rememberSaveable { mutableStateOf(false) }
    Tela(
        titulo = stringResource(if (nova) R.string.ficha_nova else R.string.ficha_titulo), aoVoltar = aoVoltar,
        rodape = {
            SalvarOuApagar(ficha.nome.isNotBlank(), if (nova) null else ({ perguntando = true })) { aoSalvar(ficha.copy(contatos = ficha.contatos.preenchidos())) }
        },
    ) {
        Campo(R.string.ficha_nome, ficha.nome) { ficha = ficha.copy(nome = it) }
        Campo(R.string.ficha_nascimento, ficha.nascimento) { ficha = ficha.copy(nascimento = it) }
        Text(stringResource(R.string.ficha_sangue), Modifier.padding(start = 2.dp), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SANGUE.forEach { tipo -> Ficha(tipo, ficha.sangue == tipo) { ficha = ficha.copy(sangue = if (ficha.sangue == tipo) "" else tipo) } } }
        Campo(R.string.ficha_alergias, ficha.alergias, 2) { ficha = ficha.copy(alergias = it) }
        Campo(R.string.ficha_remedios, ficha.remedios, 2) { ficha = ficha.copy(remedios = it) }
        Campo(R.string.ficha_doencas, ficha.doencas, 2) { ficha = ficha.copy(doencas = it) }
        Campo(R.string.ficha_observacoes, ficha.observacoes, 2) { ficha = ficha.copy(observacoes = it) }
        Parte(stringResource(R.string.ficha_contatos))
        CamposDeContato(ficha.contatos) { ficha = ficha.copy(contatos = it) }
        Grupo { Chave(stringResource(R.string.ficha_bloqueada), stringResource(R.string.ficha_bloqueada_texto), ficha.naTelaBloqueada) { ficha = ficha.copy(naTelaBloqueada = it) } }
        LembreteDeRiscos(R.string.riscos_ficha)
    }
    if (perguntando) Confirmar(stringResource(R.string.ficha_apagar_pergunta), stringResource(R.string.notas_apagar), { perguntando = false }, aoConfirmar = aoApagar)
}

/** O pé de um formulário. [aoApagar] nulo enquanto não há o que apagar. */
@Composable
private fun SalvarOuApagar(pode: Boolean, aoApagar: (() -> Unit)?, aoSalvar: () -> Unit) {
    val salvar = @Composable { BotaoCheio(stringResource(R.string.notas_salvar), habilitado = pode, icone = R.drawable.ic_certo, aoTocar = aoSalvar) }
    if (aoApagar == null) salvar() else LadoALado({ BotaoContorno(stringResource(R.string.notas_apagar), perigo = true, icone = R.drawable.ic_apagar, aoTocar = aoApagar) }, salvar)
}

private val SANGUE = listOf("O+", "O−", "A+", "A−", "B+", "B−", "AB+", "AB−")

@Composable
fun UsarFichas(aoVoltar: () -> Unit, aoAbrir: (String?) -> Unit) {
    val pessoais = LocalContext.current.servicos.pessoais
    val fichas by remember { pessoais.observar(Tipo.FICHA) }.collectAsStateWithLifecycle(null)
    fichas?.let { TelaFichas(it, aoVoltar, aoAbrir) }
}

@Composable
fun UsarFicha(id: String?, aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val fichas by remember { servicos.pessoais.observar(Tipo.FICHA) }.collectAsStateWithLifecycle(null)
    val ficha = if (id == null) Ficha() else fichas?.firstOrNull { it.id == id }?.valor ?: return
    var mudando by rememberSaveable { mutableStateOf(id == null) }
    val titulo = stringResource(R.string.ficha_titulo); val campos = ficha.campos(LocalContext.current)
    val imprimir = lembrarImprimir()?.let { { it { formulario(titulo, campos) } } }
    if (!mudando) TelaVerFicha(ficha, aoVoltar, { mudando = true }, imprimir, contexto::discar)
    else TelaMudarFicha(
        ficha, nova = id == null, aoVoltar = { if (id == null) aoVoltar() else mudando = false },
        aoSalvar = { nova -> servicos.escopo.launch { servicos.pessoais.gravar(Tipo.FICHA, nova, id) }; if (id == null) aoVoltar() else mudando = false },
        aoApagar = { servicos.escopo.launch { servicos.pessoais.apagar(id!!) }; aoVoltar() },
    )
}

// Plano de família

@Composable
fun TelaPlano(plano: Plano, aoVoltar: () -> Unit, aoMudar: () -> Unit, aoEnviar: (String) -> Unit, aoLigar: (String) -> Unit, aoImprimir: (() -> Unit)? = null, aoGuia: () -> Unit) {
    val partes = plano.campos(LocalContext.current).filter { it.valor.isNotBlank() }
    val titulo = stringResource(R.string.plano_titulo)
    Tela(
        titulo = titulo, aoVoltar = aoVoltar,
        rodape = {
            if (partes.isEmpty()) BotaoCheio(stringResource(R.string.plano_comecar), icone = R.drawable.ic_familia, aoTocar = aoMudar)
            else LadoALado(
                { BotaoContorno(stringResource(R.string.mudar), icone = R.drawable.ic_editar, aoTocar = aoMudar) },
                { BotaoCheio(stringResource(R.string.plano_enviar), icone = R.drawable.ic_enviar) { aoEnviar(titulo + "\n\n" + partes.joinToString("\n\n") { (nome, valor) -> "$nome\n$valor" }) } },
            )
        },
    ) {
        if (partes.isEmpty()) Vazio(R.drawable.gravura_pessoas, stringResource(R.string.plano_vazio))
        partes.forEach { (nome, valor) -> Cartao(nome) { Text(valor, style = MaterialTheme.typography.titleMedium) } }
        (listOf(plano.deFora) + plano.pessoas).filter { it.telefone.isNotBlank() }.forEach { BotaoContorno(stringResource(R.string.ligar_para, it.nome.ifBlank { it.telefone }), icone = R.drawable.ic_ligar) { aoLigar(it.telefone) } }
        if (aoImprimir != null) { BotaoImprimir(aoTocar = aoImprimir); if (partes.isEmpty()) Fraco(stringResource(R.string.imprimir_vazio)) }
        BotaoContorno(stringResource(R.string.plano_guia), icone = R.drawable.ic_biblioteca, aoTocar = aoGuia)
        LembreteDeRiscos(R.string.riscos_plano)
    }
}

internal fun Plano.campos(contexto: Context): List<Campo> {
    fun campo(nome: Int, valor: String, linhas: Int = 2) = Campo(contexto.getString(nome), valor, linhas)
    return listOf(
        campo(R.string.plano_perto, encontroPerto), campo(R.string.plano_longe, encontroLonge), campo(R.string.plano_de_fora, deFora.linha(), 1), campo(R.string.plano_quem_busca, quemBusca),
        campo(R.string.plano_caminhos, caminhos), campo(R.string.plano_desligar, desligar), campo(R.string.plano_radio, radio, 1), campo(R.string.plano_pessoas, pessoas.preenchidos().joinToString("\n") { it.linha() }, 3),
        campo(R.string.plano_perigos, perigos), campo(R.string.plano_treino, treino, 1),
    )
}

@Composable
fun TelaMudarPlano(inicial: Plano, aoVoltar: () -> Unit, aoSalvar: (Plano) -> Unit) {
    var plano by rememberSaveable(inicial, stateSaver = guardar(Plano.serializer())) { mutableStateOf(inicial) }
    Tela(titulo = stringResource(R.string.plano_titulo), aoVoltar = aoVoltar, rodape = { SalvarOuApagar(true, null) { aoSalvar(plano.copy(pessoas = plano.pessoas.preenchidos())) } }) {
        Campo(R.string.plano_perto, plano.encontroPerto) { plano = plano.copy(encontroPerto = it) }
        Campo(R.string.plano_longe, plano.encontroLonge) { plano = plano.copy(encontroLonge = it) }
        Parte(stringResource(R.string.plano_de_fora))
        Campo(R.string.contato_nome, plano.deFora.nome) { plano = plano.copy(deFora = plano.deFora.copy(nome = it)) }
        Campo(R.string.contato_telefone, plano.deFora.telefone, tipo = KeyboardType.Phone) { plano = plano.copy(deFora = plano.deFora.copy(telefone = it)) }
        Parte(stringResource(R.string.plano_combinados))
        Campo(R.string.plano_quem_busca, plano.quemBusca, 2) { plano = plano.copy(quemBusca = it) }
        Campo(R.string.plano_caminhos, plano.caminhos, 2) { plano = plano.copy(caminhos = it) }
        Campo(R.string.plano_desligar, plano.desligar, 2) { plano = plano.copy(desligar = it) }
        Campo(R.string.plano_radio, plano.radio) { plano = plano.copy(radio = it) }
        Campo(R.string.plano_perigos, plano.perigos, 2) { plano = plano.copy(perigos = it) }
        Campo(R.string.plano_treino, plano.treino) { plano = plano.copy(treino = it) }
        Parte(stringResource(R.string.plano_pessoas))
        CamposDeContato(plano.pessoas) { plano = plano.copy(pessoas = it) }
    }
}

@Composable
fun UsarPlano(aoVoltar: () -> Unit, aoGuia: () -> Unit, aoEnviar: (String) -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val planos by remember { servicos.pessoais.observar(Tipo.PLANO) }.collectAsStateWithLifecycle(null)
    val plano = (planos ?: return).firstOrNull()?.valor ?: Plano()
    var mudando by rememberSaveable { mutableStateOf(false) }
    val titulo = stringResource(R.string.plano_titulo); val campos = plano.campos(contexto); val nota = stringResource(R.string.riscos_plano)
    val imprimir = lembrarImprimir()?.let { { it { formulario(titulo, campos, nota) } } }
    if (!mudando) TelaPlano(plano, aoVoltar, { mudando = true }, aoEnviar, contexto::discar, imprimir, aoGuia)
    else {
        androidx.activity.compose.BackHandler { mudando = false }
        TelaMudarPlano(plano, { mudando = false }) { servicos.escopo.launch { servicos.pessoais.gravar(Tipo.PLANO, it, Tipo.PLANO.nome) }; mudando = false }
    }
}

// Mantimentos

@Composable
fun TelaMantimentos(itens: List<Guardado<Mantimento>>, pessoas: Int, hoje: Long, aoVoltar: () -> Unit, aoMudarPessoas: (Int) -> Unit, aoAbrir: (String?) -> Unit) = Tela(
    titulo = stringResource(R.string.mantimentos_titulo), aoVoltar = aoVoltar, rodape = { BotaoCheio(stringResource(R.string.mantimentos_novo), icone = R.drawable.ic_mais) { aoAbrir(null) } },
) {
    val contas = itens.map { it.valor.item() }
    @Composable fun Dias(nome: Int, dias: Int) = Cartao(stringResource(nome), if (dias < 3) Tom.ERRO else Tom.AVISO) { Text(pluralStringResource(R.plurals.dias, dias, dias), style = MaterialTheme.typography.displaySmall) }
    LadoALado({ Dias(R.string.mantimentos_agua, Estoque.diasDeAgua(contas, pessoas, hoje)) }, { Dias(R.string.mantimentos_comida, Estoque.diasDeComida(contas, pessoas, hoje)) })
    Row(Modifier.padding(start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(pluralStringResource(R.plurals.mantimentos_pessoas, pessoas, pessoas), Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.titleLarge)
        @Composable fun Mudar(sinal: Int, novo: Int) = FilledTonalButton({ aoMudarPessoas(novo) }, Modifier.size(56.dp), novo in 1..99, CircleShape, contentPadding = PaddingValues(0.dp)) { Text(stringResource(sinal), style = MaterialTheme.typography.headlineMedium) }
        Mudar(R.string.menos_um, pessoas - 1); Spacer(Modifier.width(8.dp)); Mudar(R.string.mais_um, pessoas + 1)
    }
    Fraco(stringResource(R.string.mantimentos_conta))
    if (itens.isEmpty()) Vazio(R.drawable.gravura_comida, stringResource(R.string.mantimentos_vazio))
    else Grupo { itens.sortedBy { it.valor.validade ?: Long.MAX_VALUE }.forEach { guardado ->
        val m = guardado.valor
        Linha(m.nome, listOfNotNull(quantidade(m), m.validade?.let { prazo(it, hoje) }, m.lugar.ifBlank { null }).joinToString(" · "), icone(m.tipo), papel(m.tipo)) { aoAbrir(guardado.id) }
    } }
    LembreteDeRiscos(R.string.riscos_conta)
}

private fun papel(tipo: TipoDeMantimento) = when (tipo) {
    TipoDeMantimento.AGUA -> Papel.RIO
    TipoDeMantimento.COMIDA -> Papel.MILHO
    TipoDeMantimento.REMEDIO -> Papel.BARRO
    TipoDeMantimento.OUTRO -> Papel.MANDACARU
}

private fun icone(tipo: TipoDeMantimento) = when (tipo) {
    TipoDeMantimento.AGUA -> R.drawable.ic_agua
    TipoDeMantimento.COMIDA -> R.drawable.ic_comida
    TipoDeMantimento.REMEDIO -> R.drawable.ic_socorros
    TipoDeMantimento.OUTRO -> R.drawable.ic_mantimentos
}

private fun nome(tipo: TipoDeMantimento) = when (tipo) {
    TipoDeMantimento.AGUA -> R.string.mantimentos_agua
    TipoDeMantimento.COMIDA -> R.string.mantimentos_comida
    TipoDeMantimento.REMEDIO -> R.string.mantimentos_remedio
    TipoDeMantimento.OUTRO -> R.string.mantimentos_outro
}

@Composable
private fun quantidade(m: Mantimento): String {
    val numero = m.quantidade.escrito(2, LocalLocale.current.platformLocale)
    return when (m.tipo) {
        TipoDeMantimento.AGUA -> stringResource(R.string.quantidade_litros, numero)
        TipoDeMantimento.COMIDA -> stringResource(R.string.quantidade_quilos, numero)
        else -> stringResource(R.string.quantidade_unidades, numero)
    }
}

@Composable
private fun prazo(validade: Long, hoje: Long): String {
    val falta = (validade - hoje).toInt()
    return when {
        falta < 0 -> stringResource(R.string.mantimentos_vencido, data(validade))
        falta == 0 -> stringResource(R.string.mantimentos_vence_hoje)
        falta <= 60 -> pluralStringResource(R.plurals.mantimentos_vence_em, falta, falta)
        else -> stringResource(R.string.mantimentos_vence, data(validade))
    }
}

@Composable
private fun data(dia: Long) = LocalDate.ofEpochDay(dia).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(LocalLocale.current.platformLocale))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaMantimento(inicial: Mantimento?, aoVoltar: () -> Unit, aoSalvar: (Mantimento) -> Unit, aoApagar: () -> Unit) {
    val idioma = LocalLocale.current.platformLocale
    var tipo by rememberSaveable { mutableStateOf(inicial?.tipo ?: TipoDeMantimento.COMIDA) }
    var alimento by rememberSaveable { mutableStateOf(inicial?.alimento) }
    var nome by rememberSaveable { mutableStateOf(inicial?.nome.orEmpty()) }
    var quanto by rememberSaveable { mutableStateOf(inicial?.quantidade?.escrito(3, idioma)?.replace(".", "").orEmpty()) }
    var kcal by rememberSaveable { mutableStateOf(inicial?.kcal?.toString().orEmpty()) }
    var validade by rememberSaveable { mutableStateOf(inicial?.validade) }
    var lugar by rememberSaveable { mutableStateOf(inicial?.lugar.orEmpty()) }
    var lista by remember { mutableStateOf(false) }
    var calendario by remember { mutableStateOf(false) }
    var perguntando by rememberSaveable { mutableStateOf(false) }
    val quantidade = quanto.numero()?.takeIf { it > 0 }
    Tela(
        titulo = stringResource(if (inicial == null) R.string.mantimentos_novo else R.string.mantimentos_titulo), aoVoltar = aoVoltar,
        rodape = {
            SalvarOuApagar(quantidade != null && nome.isNotBlank(), if (inicial == null) null else ({ perguntando = true })) {
                val comida = tipo == TipoDeMantimento.COMIDA
                aoSalvar(Mantimento(nome.trim(), tipo, quantidade!!, alimento.takeIf { comida }, kcal.toIntOrNull()?.takeIf { comida }, validade, lugar.trim()))
            }
        },
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TipoDeMantimento.entries.forEach { Ficha(stringResource(nome(it)), it == tipo, icone = icone(it)) { tipo = it } }
        }
        if (tipo == TipoDeMantimento.COMIDA) Box {
            BotaoContorno(alimento?.nome ?: stringResource(R.string.mantimentos_escolher), icone = R.drawable.ic_comida) { lista = true }
            DropdownMenu(lista, { lista = false }, shape = MaterialTheme.shapes.medium) {
                Alimento.entries.forEach { DropdownMenuItem({ Text(it.nome) }, { if (nome.isBlank() || nome == alimento?.nome) nome = it.nome; alimento = it; kcal = ""; lista = false }) }
            }
        }
        Campo(R.string.contato_nome, nome) { nome = it }
        CampoNumero(quanto, stringResource(when (tipo) { TipoDeMantimento.AGUA -> R.string.mantimentos_litros; TipoDeMantimento.COMIDA -> R.string.mantimentos_quilos; else -> R.string.mantimentos_unidades })) { quanto = it }
        if (tipo == TipoDeMantimento.COMIDA) {
            CampoNumero(kcal, stringResource(R.string.mantimentos_kcal)) { kcal = it.filter(Char::isDigit) }
            Fraco(alimento?.let { stringResource(R.string.mantimentos_kcal_taco, it.kcal) } ?: stringResource(R.string.mantimentos_kcal_ajuda))
        }
        BotaoContorno(validade?.let { stringResource(R.string.mantimentos_vence, data(it)) } ?: stringResource(R.string.mantimentos_por_validade), icone = R.drawable.ic_cronometro) { calendario = true }
        Campo(R.string.mantimentos_lugar, lugar) { lugar = it }
    }
    if (calendario) {
        val estado = rememberDatePickerState(initialSelectedDateMillis = validade?.times(DIA))
        DatePickerDialog(
            onDismissRequest = { calendario = false },
            confirmButton = { BotaoLeve(stringResource(R.string.notas_salvar)) { validade = estado.selectedDateMillis?.div(DIA); calendario = false } },
            dismissButton = { BotaoLeve(stringResource(R.string.mantimentos_sem_validade)) { validade = null; calendario = false } },
        ) { DatePicker(estado) }
    }
    if (perguntando) Confirmar(stringResource(R.string.mantimentos_apagar_pergunta), stringResource(R.string.notas_apagar), { perguntando = false }, aoConfirmar = aoApagar)
}

private const val DIA = 86_400_000L

@Composable
fun UsarMantimentos(aoVoltar: () -> Unit, aoAbrir: (String?) -> Unit) {
    val servicos = LocalContext.current.servicos
    val itens by remember { servicos.pessoais.observar(Tipo.MANTIMENTO) }.collectAsStateWithLifecycle(null)
    val casa by remember { servicos.pessoais.observar(Tipo.CASA) }.collectAsStateWithLifecycle(null)
    TelaMantimentos(itens ?: return, (casa ?: return).firstOrNull()?.valor?.pessoas ?: 1, LocalDate.now().toEpochDay(), aoVoltar, { servicos.escopo.launch { servicos.pessoais.gravar(Tipo.CASA, Casa(it), Tipo.CASA.nome) } }, aoAbrir)
}

@Composable
fun UsarMantimento(id: String?, aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val itens by remember { servicos.pessoais.observar(Tipo.MANTIMENTO) }.collectAsStateWithLifecycle(null)
    val inicial = if (id == null) null else itens?.firstOrNull { it.id == id }?.valor ?: return
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { aoVoltar() }
    TelaMantimento(
        inicial, aoVoltar,
        aoSalvar = { novo ->
            servicos.escopo.launch { servicos.pessoais.gravar(Tipo.MANTIMENTO, novo, id) }
            if (novo.validade != null) VigiaDeValidade.ligar(contexto)
            if (novo.validade != null && !Avisos.permitidos(contexto)) pedir.launch(Avisos.PERMISSAO) else aoVoltar()
        },
        aoApagar = { servicos.escopo.launch { servicos.pessoais.apagar(id!!) }; aoVoltar() },
    )
}
