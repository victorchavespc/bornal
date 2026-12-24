package io.github.victorchavespc.bornal.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import io.github.victorchavespc.bornal.nucleo.Alimento
import io.github.victorchavespc.bornal.nucleo.Estoque
import io.github.victorchavespc.bornal.nucleo.TipoDeMantimento
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Guarda o formulário se o Android fechar o app no meio da digitação. */
private fun <T> guardar(formato: KSerializer<T>) = Saver<T, String>(save = { Json.encodeToString(formato, it) }, restore = { Json.decodeFromString(formato, it) })

@Composable
private fun Campo(rotulo: Int, valor: String, linhas: Int = 1, tipo: KeyboardType = KeyboardType.Text, modifier: Modifier = Modifier.fillMaxWidth(), aoMudar: (String) -> Unit) =
    OutlinedTextField(
        value = valor, onValueChange = aoMudar, label = { Text(stringResource(rotulo)) }, singleLine = linhas == 1, minLines = linhas, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = tipo, capitalization = if (tipo == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None),
    )

/** Lista de nome e telefone que cresce e encolhe. */
@Composable
private fun CamposDeContato(contatos: List<Contato>, aoMudar: (List<Contato>) -> Unit) {
    contatos.forEachIndexed { i, contato ->
        fun trocar(novo: Contato) = aoMudar(contatos.toMutableList().also { it[i] = novo })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Campo(R.string.contato_nome, contato.nome) { trocar(contato.copy(nome = it)) }
                Campo(R.string.contato_telefone, contato.telefone, tipo = KeyboardType.Phone) { trocar(contato.copy(telefone = it)) }
            }
            IconButton(onClick = { aoMudar(contatos.filterIndexed { n, _ -> n != i }) }) { Icon(painterResource(R.drawable.ic_apagar), stringResource(R.string.tirar_contato)) }
        }
    }
    BotaoContorno(stringResource(R.string.mais_contato)) { aoMudar(contatos + Contato()) }
}

private fun List<Contato>.preenchidos() = filter { it.nome.isNotBlank() || it.telefone.isNotBlank() }

@Composable
fun PerguntaApagar(pergunta: Int, aoFechar: () -> Unit, aoApagar: () -> Unit) = AlertDialog(
    onDismissRequest = aoFechar, text = { Text(stringResource(pergunta)) },
    confirmButton = { TextButton(onClick = aoApagar) { Text(stringResource(R.string.notas_apagar)) } },
    dismissButton = { TextButton(onClick = aoFechar) { Text(stringResource(R.string.cancelar)) } },
)

// Ficha médica

@Composable
fun TelaFichas(fichas: List<Guardado<Ficha>>, aoVoltar: () -> Unit, aoAbrir: (String?) -> Unit) = Tela(
    titulo = stringResource(R.string.ficha_titulo), aoVoltar = aoVoltar, rodape = { BotaoCheio(stringResource(R.string.ficha_nova), icone = R.drawable.ic_mais) { aoAbrir(null) } },
) {
    Text(stringResource(R.string.ficha_explica), color = MaterialTheme.colorScheme.onSurfaceVariant)
    fichas.sortedBy { it.valor.nome.lowercase() }.forEach { ficha ->
        Linha(ficha.valor.nome.ifBlank { stringResource(R.string.ficha_sem_nome) }, listOf(ficha.valor.sangue, ficha.valor.alergias).filter(String::isNotBlank).joinToString(", ").ifEmpty { null }, R.drawable.ic_ficha) { aoAbrir(ficha.id) }
    }
}

/** Como o socorrista vê: letra grande, o mais urgente primeiro. */
@Composable
fun FichaParaLer(ficha: Ficha, aoLigar: (String) -> Unit) {
    Text(ficha.nome, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    if (ficha.nascimento.isNotBlank()) Text(stringResource(R.string.ficha_nasceu, ficha.nascimento), style = MaterialTheme.typography.titleMedium)
    listOf(R.string.ficha_sangue to ficha.sangue, R.string.ficha_alergias to ficha.alergias, R.string.ficha_remedios to ficha.remedios, R.string.ficha_doencas to ficha.doencas, R.string.ficha_observacoes to ficha.observacoes)
        .filter { it.second.isNotBlank() }
        .forEach { (nome, valor) -> Cartao(stringResource(nome), if (nome == R.string.ficha_alergias) Tom.ERRO else Tom.NEUTRO) { Text(valor, style = MaterialTheme.typography.titleLarge) } }
    ficha.contatos.preenchidos().forEach { BotaoSocorro(listOf(it.nome, it.telefone).filter(String::isNotBlank).joinToString(": ")) { aoLigar(it.telefone) } }
}

@Composable
fun TelaVerFicha(ficha: Ficha, aoVoltar: () -> Unit, aoMudar: () -> Unit, aoLigar: (String) -> Unit) = Tela(
    titulo = stringResource(R.string.ficha_titulo), aoVoltar = aoVoltar, rodape = { BotaoContorno(stringResource(R.string.mudar), aoTocar = aoMudar) },
) { FichaParaLer(ficha, aoLigar) }

@Composable
fun TelaMudarFicha(inicial: Ficha, nova: Boolean, aoVoltar: () -> Unit, aoSalvar: (Ficha) -> Unit, aoApagar: () -> Unit) {
    var ficha by rememberSaveable(inicial, stateSaver = guardar(Ficha.serializer())) { mutableStateOf(inicial) }
    var perguntando by rememberSaveable { mutableStateOf(false) }
    Tela(
        titulo = stringResource(if (nova) R.string.ficha_nova else R.string.ficha_titulo), aoVoltar = aoVoltar,
        rodape = {
            BotaoCheio(stringResource(R.string.notas_salvar), habilitado = ficha.nome.isNotBlank()) { aoSalvar(ficha.copy(contatos = ficha.contatos.preenchidos())) }
            if (!nova) BotaoContorno(stringResource(R.string.notas_apagar), perigo = true) { perguntando = true }
        },
    ) {
        Campo(R.string.ficha_nome, ficha.nome) { ficha = ficha.copy(nome = it) }
        Campo(R.string.ficha_nascimento, ficha.nascimento) { ficha = ficha.copy(nascimento = it) }
        Text(stringResource(R.string.ficha_sangue))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SANGUE.forEach { tipo -> FilterChip(selected = ficha.sangue == tipo, onClick = { ficha = ficha.copy(sangue = if (ficha.sangue == tipo) "" else tipo) }, label = { Text(tipo) }) }
        }
        Campo(R.string.ficha_alergias, ficha.alergias, 2) { ficha = ficha.copy(alergias = it) }
        Campo(R.string.ficha_remedios, ficha.remedios, 2) { ficha = ficha.copy(remedios = it) }
        Campo(R.string.ficha_doencas, ficha.doencas, 2) { ficha = ficha.copy(doencas = it) }
        Campo(R.string.ficha_observacoes, ficha.observacoes, 2) { ficha = ficha.copy(observacoes = it) }
        Parte(stringResource(R.string.ficha_contatos))
        CamposDeContato(ficha.contatos) { ficha = ficha.copy(contatos = it) }
        Interruptor(stringResource(R.string.ficha_bloqueada), ficha.naTelaBloqueada, stringResource(R.string.ficha_bloqueada_texto)) { ficha = ficha.copy(naTelaBloqueada = it) }
    }
    if (perguntando) PerguntaApagar(R.string.ficha_apagar_pergunta, { perguntando = false }, aoApagar)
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
    if (!mudando) TelaVerFicha(ficha, aoVoltar, { mudando = true }, contexto::discar)
    else TelaMudarFicha(
        ficha, nova = id == null, aoVoltar = { if (id == null) aoVoltar() else mudando = false },
        aoSalvar = { nova -> servicos.escopo.launch { servicos.pessoais.gravar(Tipo.FICHA, nova, id) }; if (id == null) aoVoltar() else mudando = false },
        aoApagar = { servicos.escopo.launch { servicos.pessoais.apagar(id!!) }; aoVoltar() },
    )
}

// Plano de família

@Composable
fun TelaPlano(plano: Plano, aoVoltar: () -> Unit, aoMudar: () -> Unit, aoEnviar: (String) -> Unit, aoLigar: (String) -> Unit, aoGuia: () -> Unit) {
    val partes = partesDoPlano(plano)
    val titulo = stringResource(R.string.plano_titulo)
    Tela(
        titulo = titulo, aoVoltar = aoVoltar,
        rodape = {
            if (partes.isEmpty()) BotaoCheio(stringResource(R.string.plano_comecar), aoTocar = aoMudar)
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { BotaoContorno(stringResource(R.string.mudar), aoTocar = aoMudar) }
                Box(Modifier.weight(1f)) { BotaoCheio(stringResource(R.string.plano_enviar), icone = R.drawable.ic_enviar) { aoEnviar(titulo + "\n\n" + partes.joinToString("\n\n") { (nome, valor) -> "$nome\n$valor" }) } }
            }
        },
    ) {
        if (partes.isEmpty()) Text(stringResource(R.string.plano_vazio), style = MaterialTheme.typography.titleMedium)
        partes.forEach { (nome, valor) -> Cartao(nome) { Text(valor, style = MaterialTheme.typography.titleMedium) } }
        (listOf(plano.deFora) + plano.pessoas).filter { it.telefone.isNotBlank() }.forEach { BotaoContorno(stringResource(R.string.ligar_para, it.nome.ifBlank { it.telefone })) { aoLigar(it.telefone) } }
        BotaoContorno(stringResource(R.string.plano_guia), aoTocar = aoGuia)
    }
}

@Composable
private fun partesDoPlano(plano: Plano): List<Pair<String, String>> {
    fun Contato.linha() = listOf(nome, telefone).filter(String::isNotBlank).joinToString(": ")
    return listOf(
        R.string.plano_perto to plano.encontroPerto, R.string.plano_longe to plano.encontroLonge, R.string.plano_de_fora to plano.deFora.linha(), R.string.plano_quem_busca to plano.quemBusca,
        R.string.plano_caminhos to plano.caminhos, R.string.plano_desligar to plano.desligar, R.string.plano_pessoas to plano.pessoas.preenchidos().joinToString("\n") { it.linha() },
        R.string.plano_perigos to plano.perigos, R.string.plano_treino to plano.treino,
    ).filter { it.second.isNotBlank() }.map { (nome, valor) -> stringResource(nome) to valor }
}

@Composable
fun TelaMudarPlano(inicial: Plano, aoVoltar: () -> Unit, aoSalvar: (Plano) -> Unit) {
    var plano by rememberSaveable(inicial, stateSaver = guardar(Plano.serializer())) { mutableStateOf(inicial) }
    Tela(titulo = stringResource(R.string.plano_titulo), aoVoltar = aoVoltar, rodape = { BotaoCheio(stringResource(R.string.notas_salvar)) { aoSalvar(plano.copy(pessoas = plano.pessoas.preenchidos())) } }) {
        Campo(R.string.plano_perto, plano.encontroPerto) { plano = plano.copy(encontroPerto = it) }
        Campo(R.string.plano_longe, plano.encontroLonge) { plano = plano.copy(encontroLonge = it) }
        Parte(stringResource(R.string.plano_de_fora))
        Campo(R.string.contato_nome, plano.deFora.nome) { plano = plano.copy(deFora = plano.deFora.copy(nome = it)) }
        Campo(R.string.contato_telefone, plano.deFora.telefone, tipo = KeyboardType.Phone) { plano = plano.copy(deFora = plano.deFora.copy(telefone = it)) }
        Parte(stringResource(R.string.plano_combinados))
        Campo(R.string.plano_quem_busca, plano.quemBusca, 2) { plano = plano.copy(quemBusca = it) }
        Campo(R.string.plano_caminhos, plano.caminhos, 2) { plano = plano.copy(caminhos = it) }
        Campo(R.string.plano_desligar, plano.desligar, 2) { plano = plano.copy(desligar = it) }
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
    if (!mudando) TelaPlano(plano, aoVoltar, { mudando = true }, aoEnviar, contexto::discar, aoGuia)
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(pluralStringResource(R.plurals.mantimentos_pessoas, pessoas, pessoas), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { aoMudarPessoas(pessoas - 1) }, enabled = pessoas > 1) { Text(stringResource(R.string.menos_um), style = MaterialTheme.typography.titleLarge) }
        TextButton(onClick = { aoMudarPessoas(pessoas + 1) }, enabled = pessoas < 99) { Text(stringResource(R.string.mais_um), style = MaterialTheme.typography.titleLarge) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(R.string.mantimentos_agua to Estoque.diasDeAgua(contas, pessoas, hoje), R.string.mantimentos_comida to Estoque.diasDeComida(contas, pessoas, hoje)).forEach { (nome, dias) ->
            Box(Modifier.weight(1f)) {
                Cartao(stringResource(nome), if (dias < 3) Tom.ERRO else Tom.NEUTRO) { Text(pluralStringResource(R.plurals.dias, dias, dias), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
            }
        }
    }
    Text(stringResource(R.string.mantimentos_conta), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (itens.isEmpty()) Text(stringResource(R.string.mantimentos_vazio))
    itens.sortedBy { it.valor.validade ?: Long.MAX_VALUE }.forEach { guardado ->
        val m = guardado.valor
        Linha(m.nome, listOfNotNull(quantidade(m), m.validade?.let { prazo(it, hoje) }, m.lugar.ifBlank { null }).joinToString(" · "), icone(m.tipo)) { aoAbrir(guardado.id) }
    }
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
            BotaoCheio(stringResource(R.string.notas_salvar), habilitado = quantidade != null && nome.isNotBlank()) {
                val comida = tipo == TipoDeMantimento.COMIDA
                aoSalvar(Mantimento(nome.trim(), tipo, quantidade!!, alimento.takeIf { comida }, kcal.toIntOrNull()?.takeIf { comida }, validade, lugar.trim()))
            }
            if (inicial != null) BotaoContorno(stringResource(R.string.notas_apagar), perigo = true) { perguntando = true }
        },
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TipoDeMantimento.entries.forEach { FilterChip(selected = it == tipo, onClick = { tipo = it }, label = { Text(stringResource(nome(it))) }) }
        }
        if (tipo == TipoDeMantimento.COMIDA) Box {
            BotaoContorno(alimento?.nome ?: stringResource(R.string.mantimentos_escolher)) { lista = true }
            DropdownMenu(lista, { lista = false }) {
                Alimento.entries.forEach { DropdownMenuItem({ Text(it.nome) }, { if (nome.isBlank() || nome == alimento?.nome) nome = it.nome; alimento = it; kcal = ""; lista = false }) }
            }
        }
        Campo(R.string.contato_nome, nome) { nome = it }
        CampoNumero(quanto, stringResource(when (tipo) { TipoDeMantimento.AGUA -> R.string.mantimentos_litros; TipoDeMantimento.COMIDA -> R.string.mantimentos_quilos; else -> R.string.mantimentos_unidades })) { quanto = it }
        if (tipo == TipoDeMantimento.COMIDA) {
            CampoNumero(kcal, stringResource(R.string.mantimentos_kcal)) { kcal = it.filter(Char::isDigit) }
            Text(alimento?.let { stringResource(R.string.mantimentos_kcal_taco, it.kcal) } ?: stringResource(R.string.mantimentos_kcal_ajuda), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BotaoContorno(validade?.let { stringResource(R.string.mantimentos_vence, data(it)) } ?: stringResource(R.string.mantimentos_por_validade)) { calendario = true }
        Campo(R.string.mantimentos_lugar, lugar) { lugar = it }
    }
    if (calendario) {
        val estado = rememberDatePickerState(initialSelectedDateMillis = validade?.times(DIA))
        DatePickerDialog(
            onDismissRequest = { calendario = false },
            confirmButton = { TextButton(onClick = { validade = estado.selectedDateMillis?.div(DIA); calendario = false }) { Text(stringResource(R.string.notas_salvar)) } },
            dismissButton = { TextButton(onClick = { validade = null; calendario = false }) { Text(stringResource(R.string.mantimentos_sem_validade)) } },
        ) { DatePicker(estado) }
    }
    if (perguntando) PerguntaApagar(R.string.mantimentos_apagar_pergunta, { perguntando = false }, aoApagar)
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
            if (novo.validade != null && !Avisos.permitidos(contexto) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) pedir.launch(Manifest.permission.POST_NOTIFICATIONS) else aoVoltar()
        },
        aoApagar = { servicos.escopo.launch { servicos.pessoais.apagar(id!!) }; aoVoltar() },
    )
}
