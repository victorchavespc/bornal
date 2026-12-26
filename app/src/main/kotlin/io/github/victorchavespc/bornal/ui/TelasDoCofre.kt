package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.autonomia.CofreDoApp
import io.github.victorchavespc.bornal.nucleo.DocumentoGuardado
import io.github.victorchavespc.bornal.pasta.Disco

/** [copiadoEm] já escrito. */
data class DadosCofre(val estado: CofreDoApp.Estado, val trabalho: CofreDoApp.Trabalho? = null, val recado: CofreDoApp.Recado? = null, val discos: List<Disco> = emptyList(), val copiadoEm: String? = null)

data class AcoesCofre(
    val voltar: () -> Unit = {}, val criar: (String) -> Unit = {}, val abrir: (String) -> Unit = {}, val usarDigital: () -> Unit = {}, val fechar: () -> Unit = {},
    val adicionar: () -> Unit = {}, val fotografar: () -> Unit = {}, val ver: (DocumentoGuardado) -> Unit = {}, val mudarDigital: (Boolean) -> Unit = {}, val trocarSenha: (String) -> Unit = {},
    val copiarArquivo: () -> Unit = {}, val copiarDisco: (Disco) -> Unit = {}, val trazer: (String) -> Unit = {}, val juntar: (String) -> Unit = {},
)

@Composable
fun TelaCofre(dados: DadosCofre, acoes: AcoesCofre) = Tela(stringResource(R.string.cofre_titulo), acoes.voltar, novidade = dados.recado ?: dados.trabalho?.nome) {
    dados.trabalho?.let { trabalho ->
        if (trabalho.parte == null) Trabalhando(stringResource(trabalho.nome)) else Cartao(stringResource(trabalho.nome)) { Andamento(trabalho.parte) }
    }
    dados.recado?.let { Resultado(if (it.quantos == null) stringResource(it.texto) else pluralStringResource(it.texto, it.quantos, it.quantos), if (it.falhou) Tom.ERRO else Tom.NEUTRO) }
    val livre = dados.trabalho == null
    when (val estado = dados.estado) {
        CofreDoApp.Estado.Lendo -> Unit
        CofreDoApp.Estado.SemCofre -> {
            Capa(stringResource(R.string.cofre_capa), stringResource(R.string.cofre_intro), R.drawable.gravura_chave, Papel.TEMPORAL) {}
            SenhaNova(R.string.cofre_criar, livre, acoes.criar)
            TrazerCopia(acoes.trazer)
        }
        is CofreDoApp.Estado.Fechado -> {
            var senha by remember { mutableStateOf("") }
            Gravura(R.drawable.gravura_chave, MaterialTheme.colorScheme.secondary, 148.dp, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp))
            if (estado.comDigital) BotaoCheio(stringResource(R.string.cofre_usar_digital), livre, R.drawable.ic_digital, aoTocar = acoes.usarDigital)
            CampoSenha(senha, stringResource(R.string.cofre_senha), if (estado.senhaErrada && senha.isEmpty()) stringResource(R.string.cofre_senha_errada) else null) { senha = it }
            BotaoCheio(stringResource(R.string.cofre_abrir), livre && senha.isNotEmpty(), R.drawable.ic_tranca) { acoes.abrir(senha); senha = "" }
        }
        is CofreDoApp.Estado.Aberto -> CofreAberto(estado, dados, livre, acoes)
    }
}

@Composable
private fun CofreAberto(estado: CofreDoApp.Estado.Aberto, dados: DadosCofre, livre: Boolean, acoes: AcoesCofre) {
    val contexto = LocalContext.current
    if (estado.documentos.isEmpty()) Vazio(R.drawable.gravura_chave, stringResource(R.string.cofre_vazio))
    else Grupo { estado.documentos.forEach { documento ->
        if (documento.estragado) Linha(stringResource(R.string.cofre_estragado), contexto.tamanhoLegivel(documento.tamanho), R.drawable.ic_alerta, Papel.BARRO) { acoes.ver(documento) }
        else Linha(documento.nome, contexto.tamanhoLegivel(documento.tamanho), if (documento.tipo.startsWith("image/")) R.drawable.ic_camera else R.drawable.ic_documento, Papel.TEMPORAL) { acoes.ver(documento) }
    } }
    BotaoCheio(stringResource(R.string.cofre_foto), livre, R.drawable.ic_camera, aoTocar = acoes.fotografar)
    BotaoContorno(stringResource(R.string.cofre_adicionar), habilitado = livre, icone = R.drawable.ic_mais, aoTocar = acoes.adicionar)
    Fraco(stringResource(R.string.cofre_original))

    Parte(stringResource(R.string.cofre_copia))
    Text(stringResource(R.string.cofre_copia_texto))
    Text(dados.copiadoEm?.let { stringResource(R.string.cofre_copia_feita, it) } ?: stringResource(R.string.cofre_copia_nunca), style = MaterialTheme.typography.titleMedium)
    dados.discos.forEach { disco -> BotaoCheio(stringResource(R.string.cofre_copiar_disco, disco.nome), livre && estado.documentos.isNotEmpty(), R.drawable.ic_usb) { acoes.copiarDisco(disco) } }
    BotaoContorno(stringResource(R.string.cofre_copiar_arquivo), habilitado = livre && estado.documentos.isNotEmpty(), icone = R.drawable.ic_baixar, aoTocar = acoes.copiarArquivo)
    if (dados.discos.isEmpty()) Fraco(stringResource(R.string.cofre_copiar_sem_disco))
    TrazerCopia(acoes.trazer)
    if (estado.outros > 0) Cartao(tom = Tom.AVISO) { PedirSenha(R.string.cofre_outros, R.string.cofre_juntar, livre, acoes.juntar) }

    Parte(stringResource(R.string.cofre_protecao))
    if (estado.podeDigital) Grupo { Chave(stringResource(R.string.cofre_digital), stringResource(R.string.cofre_digital_texto), estado.comDigital, acoes.mudarDigital) }
    else Text(stringResource(R.string.cofre_sem_digital))
    var trocando by remember { mutableStateOf(false) }
    if (trocando) SenhaNova(R.string.cofre_trocar_senha, livre) { trocando = false; acoes.trocarSenha(it) } else BotaoContorno(stringResource(R.string.cofre_trocar_senha), icone = R.drawable.ic_editar) { trocando = true }
    BotaoContorno(stringResource(R.string.cofre_fechar), icone = R.drawable.ic_tranca, aoTocar = acoes.fechar)
}

@Composable
private fun SenhaNova(botao: Int, livre: Boolean, aoEscolher: (String) -> Unit) {
    var senha by remember { mutableStateOf("") }
    var repetida by remember { mutableStateOf("") }
    val curta = senha.isNotEmpty() && senha.length < CofreDoApp.SENHA_MINIMA
    val diferente = repetida.isNotEmpty() && !senha.startsWith(repetida)
    CampoSenha(senha, stringResource(R.string.cofre_senha_nova), if (curta) stringResource(R.string.cofre_senha_curta) else null) { senha = it }
    CampoSenha(repetida, stringResource(R.string.cofre_senha_repetir), if (diferente) stringResource(R.string.cofre_senha_diferente) else null) { repetida = it }
    Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.cofre_senha_aviso)) }
    BotaoCheio(stringResource(botao), livre && senha.length >= CofreDoApp.SENHA_MINIMA && senha == repetida) { aoEscolher(senha); senha = ""; repetida = "" }
}

/** A senha é pedida antes do arquivo: a pessoa volta do seletor com tudo pronto. */
@Composable
private fun TrazerCopia(aoTrazer: (String) -> Unit) {
    var pedindo by remember { mutableStateOf(false) }
    if (pedindo) Cartao(stringResource(R.string.cofre_trazer)) { PedirSenha(R.string.cofre_trazer_texto, R.string.cofre_trazer_botao, true) { pedindo = false; aoTrazer(it) } }
    else BotaoContorno(stringResource(R.string.cofre_trazer), icone = R.drawable.ic_pasta) { pedindo = true }
}

@Composable
private fun PedirSenha(texto: Int, botao: Int, livre: Boolean, aoConfirmar: (String) -> Unit) {
    var senha by remember { mutableStateOf("") }
    Text(stringResource(texto))
    CampoSenha(senha, stringResource(R.string.cofre_senha)) { senha = it }
    BotaoCheio(stringResource(botao), livre && senha.isNotEmpty()) { aoConfirmar(senha); senha = "" }
}

data class AcoesDocumento(val renomear: (String) -> Unit = {}, val salvarAberto: () -> Unit = {}, val apagar: () -> Unit = {})

/** O que se faz com um documento aberto, com as perguntas de cada ação. Com letra muito grande os três não cabem ao lado do nome: vão para um menu. */
@Composable
fun RowScope.BotoesDoDocumento(documento: DocumentoGuardado, acoes: AcoesDocumento) {
    var pergunta by remember { mutableStateOf<Int?>(null) }
    val opcoes = listOf(R.string.cofre_renomear to R.drawable.ic_editar, R.string.cofre_salvar_aberto to R.drawable.ic_baixar, R.string.cofre_apagar to R.drawable.ic_apagar).drop(if (documento.estragado) 2 else 0)
    if (LocalDensity.current.fontScale < 1.4f) opcoes.forEach { (nome, icone) -> BotaoRedondo(icone, stringResource(nome)) { pergunta = nome } }
    else Box {
        var aberto by remember { mutableStateOf(false) }
        BotaoRedondo(R.drawable.ic_opcoes, stringResource(R.string.opcoes)) { aberto = true }
        DropdownMenu(aberto, { aberto = false }, shape = MaterialTheme.shapes.medium) {
            opcoes.forEach { (nome, icone) -> DropdownMenuItem({ Text(stringResource(nome)) }, { aberto = false; pergunta = nome }, leadingIcon = { Icon(painterResource(icone), null) }) }
        }
    }
    val fechar = { pergunta = null }
    when (pergunta) {
        R.string.cofre_renomear -> PedirNome(stringResource(R.string.cofre_renomear), documento.nome, aoFechar = fechar) { nome, _ -> fechar(); acoes.renomear(nome) }
        R.string.cofre_salvar_aberto -> Confirmar(stringResource(R.string.cofre_salvar_aberto), stringResource(R.string.cofre_salvar), fechar, stringResource(R.string.cofre_salvar_aberto_aviso), perigo = false) { fechar(); acoes.salvarAberto() }
        R.string.cofre_apagar -> Confirmar(stringResource(R.string.cofre_apagar_pergunta), stringResource(R.string.notas_apagar), fechar) { fechar(); acoes.apagar() }
    }
}

/** Documento danificado ou de um tipo que o app não mostra. */
@Composable
fun TelaSemLeitor(documento: DocumentoGuardado, voltar: () -> Unit, acoes: AcoesDocumento) =
    TelaLivre(documento.nome.ifEmpty { stringResource(R.string.cofre_estragado) }, voltar, { BotoesDoDocumento(documento, acoes) }) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Vazio(R.drawable.gravura_chave, stringResource(if (documento.estragado) R.string.cofre_estragado_texto else R.string.cofre_sem_leitor)) }
    }
