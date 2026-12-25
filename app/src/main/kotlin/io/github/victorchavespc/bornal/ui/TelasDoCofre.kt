package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
fun TelaCofre(dados: DadosCofre, acoes: AcoesCofre) = Tela(stringResource(R.string.cofre_titulo), acoes.voltar) {
    dados.trabalho?.let { trabalho ->
        Cartao(stringResource(trabalho.nome)) { if (trabalho.parte == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else LinearProgressIndicator({ trabalho.parte }, Modifier.fillMaxWidth()) }
    }
    dados.recado?.let { Cartao(tom = if (it.falhou) Tom.ERRO else Tom.NEUTRO) { Text(if (it.quantos == null) stringResource(it.texto) else pluralStringResource(it.texto, it.quantos, it.quantos)) } }
    val livre = dados.trabalho == null
    when (val estado = dados.estado) {
        CofreDoApp.Estado.Lendo -> Unit
        CofreDoApp.Estado.SemCofre -> {
            Text(stringResource(R.string.cofre_intro), style = MaterialTheme.typography.bodyLarge)
            SenhaNova(R.string.cofre_criar, livre, acoes.criar)
            TrazerCopia(acoes.trazer)
        }
        is CofreDoApp.Estado.Fechado -> {
            var senha by remember { mutableStateOf("") }
            if (estado.comDigital) BotaoCheio(stringResource(R.string.cofre_usar_digital), livre, R.drawable.ic_digital, acoes.usarDigital)
            CampoSenha(senha, stringResource(R.string.cofre_senha), if (estado.senhaErrada && senha.isEmpty()) stringResource(R.string.cofre_senha_errada) else null) { senha = it }
            BotaoCheio(stringResource(R.string.cofre_abrir), livre && senha.isNotEmpty()) { acoes.abrir(senha); senha = "" }
        }
        is CofreDoApp.Estado.Aberto -> CofreAberto(estado, dados, livre, acoes)
    }
}

@Composable
private fun CofreAberto(estado: CofreDoApp.Estado.Aberto, dados: DadosCofre, livre: Boolean, acoes: AcoesCofre) {
    val contexto = LocalContext.current
    if (estado.documentos.isEmpty()) Text(stringResource(R.string.cofre_vazio))
    estado.documentos.forEach { documento ->
        if (documento.estragado) Linha(stringResource(R.string.cofre_estragado), contexto.tamanhoLegivel(documento.tamanho), R.drawable.ic_alerta) { acoes.ver(documento) }
        else Linha(documento.nome, contexto.tamanhoLegivel(documento.tamanho), if (documento.tipo.startsWith("image/")) R.drawable.ic_camera else R.drawable.ic_documento) { acoes.ver(documento) }
    }
    BotaoCheio(stringResource(R.string.cofre_adicionar), livre, aoTocar = acoes.adicionar)
    BotaoCheio(stringResource(R.string.cofre_foto), livre, aoTocar = acoes.fotografar)
    Text(stringResource(R.string.cofre_original), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

    Parte(stringResource(R.string.cofre_copia))
    Text(stringResource(R.string.cofre_copia_texto))
    Text(dados.copiadoEm?.let { stringResource(R.string.cofre_copia_feita, it) } ?: stringResource(R.string.cofre_copia_nunca))
    BotaoCheio(stringResource(R.string.cofre_copiar_arquivo), livre && estado.documentos.isNotEmpty(), aoTocar = acoes.copiarArquivo)
    dados.discos.forEach { disco -> BotaoCheio(stringResource(R.string.cofre_copiar_disco, disco.nome), livre && estado.documentos.isNotEmpty(), R.drawable.ic_usb) { acoes.copiarDisco(disco) } }
    if (dados.discos.isEmpty()) Text(stringResource(R.string.cofre_copiar_sem_disco), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TrazerCopia(acoes.trazer)
    if (estado.outros > 0) Cartao(tom = Tom.AVISO) { PedirSenha(R.string.cofre_outros, R.string.cofre_juntar, livre, acoes.juntar) }

    Parte(stringResource(R.string.cofre_protecao))
    if (estado.podeDigital) Interruptor(stringResource(R.string.cofre_digital), estado.comDigital, stringResource(R.string.cofre_digital_texto), acoes.mudarDigital)
    else Text(stringResource(R.string.cofre_sem_digital))
    var trocando by remember { mutableStateOf(false) }
    if (trocando) SenhaNova(R.string.cofre_trocar_senha, livre) { trocando = false; acoes.trocarSenha(it) } else BotaoContorno(stringResource(R.string.cofre_trocar_senha)) { trocando = true }
    BotaoContorno(stringResource(R.string.cofre_fechar), aoTocar = acoes.fechar)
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
    else BotaoContorno(stringResource(R.string.cofre_trazer)) { pedindo = true }
}

@Composable
private fun PedirSenha(texto: Int, botao: Int, livre: Boolean, aoConfirmar: (String) -> Unit) {
    var senha by remember { mutableStateOf("") }
    Text(stringResource(texto))
    CampoSenha(senha, stringResource(R.string.cofre_senha)) { senha = it }
    BotaoCheio(stringResource(botao), livre && senha.isNotEmpty()) { aoConfirmar(senha); senha = "" }
}

data class AcoesDocumento(val renomear: (String) -> Unit = {}, val salvarAberto: () -> Unit = {}, val apagar: () -> Unit = {})

/** Os três botões do alto da tela de um documento, com as perguntas de cada um. */
@Composable
fun RowScope.BotoesDoDocumento(documento: DocumentoGuardado, acoes: AcoesDocumento) {
    var pergunta by remember { mutableStateOf<Int?>(null) }
    if (!documento.estragado) {
        IconButton({ pergunta = R.string.cofre_renomear }) { Icon(painterResource(R.drawable.ic_desenhar), stringResource(R.string.cofre_renomear)) }
        IconButton({ pergunta = R.string.cofre_salvar_aberto }) { Icon(painterResource(R.drawable.ic_baixar), stringResource(R.string.cofre_salvar_aberto)) }
    }
    IconButton({ pergunta = R.string.cofre_apagar }) { Icon(painterResource(R.drawable.ic_apagar), stringResource(R.string.cofre_apagar)) }
    val fechar = { pergunta = null }
    when (pergunta) {
        R.string.cofre_renomear -> PedirNome(stringResource(R.string.cofre_renomear), documento.nome, aoFechar = fechar) { nome, _ -> fechar(); acoes.renomear(nome) }
        R.string.cofre_salvar_aberto -> AlertDialog(
            fechar, { TextButton({ fechar(); acoes.salvarAberto() }) { Text(stringResource(R.string.cofre_salvar)) } },
            dismissButton = { TextButton(fechar) { Text(stringResource(R.string.cancelar)) } }, text = { Text(stringResource(R.string.cofre_salvar_aberto_aviso)) },
        )
        R.string.cofre_apagar -> PerguntaApagar(R.string.cofre_apagar_pergunta, fechar) { fechar(); acoes.apagar() }
    }
}

/** Documento danificado ou de um tipo que o app não mostra. */
@Composable
fun TelaSemLeitor(documento: DocumentoGuardado, voltar: () -> Unit, acoes: AcoesDocumento) =
    TelaLivre(documento.nome.ifEmpty { stringResource(R.string.cofre_estragado) }, voltar, { BotoesDoDocumento(documento, acoes) }) {
        Column(Modifier.padding(16.dp)) { Text(stringResource(if (documento.estragado) R.string.cofre_estragado_texto else R.string.cofre_sem_leitor)) }
    }
