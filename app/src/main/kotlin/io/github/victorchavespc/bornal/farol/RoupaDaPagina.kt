package io.github.victorchavespc.bornal.farol

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.DrawableRes
import io.github.victorchavespc.bornal.BuildConfig
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Entrega
import io.github.victorchavespc.bornal.nucleo.Figura
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.ui.LETRAS_DO_APP
import io.github.victorchavespc.bornal.ui.Paleta
import io.github.victorchavespc.bornal.ui.Papel
import io.github.victorchavespc.bornal.ui.coresDaCena
import io.github.victorchavespc.bornal.ui.css
import io.github.victorchavespc.bornal.ui.desenho
import io.github.victorchavespc.bornal.ui.gravura
import io.github.victorchavespc.bornal.ui.papel
import java.util.concurrent.ConcurrentHashMap
import org.xmlpull.v1.XmlPullParser

/**
 * A roupa das páginas do Farol: as cores, as letras e as gravuras do próprio app, para quem visita reconhecer o Bornal.
 * Página nenhuma leva código. Claro e escuro, tamanho da letra e passagem entre páginas ficam por conta da folha de estilo.
 */
@SuppressLint("ResourceType") // Desenho em vetor é XML e letra é um arquivo como outro qualquer, mas a anotação do Android só espera "xml" e "raw".
internal class RoupaDaPagina(private val contexto: Context) {
    private class Desenho(val quadro: String, val tracos: String)

    private val desenhos = ConcurrentHashMap<Int, Desenho>()

    private fun ler(@DrawableRes desenho: Int): Desenho = desenhos.getOrPut(desenho) {
        contexto.resources.getXml(desenho).use { xml ->
            var quadro = ""; val tracos = StringBuilder()
            while (xml.next() != XmlPullParser.END_DOCUMENT) if (xml.eventType == XmlPullParser.START_TAG) when (xml.name) {
                "vector" -> quadro = "0 0 ${xml.getAttributeFloatValue(ANDROID, "viewportWidth", 0f)} ${xml.getAttributeFloatValue(ANDROID, "viewportHeight", 0f)}"
                "path" -> {
                    tracos.append("<path d='").append(xml.getAttributeValue(ANDROID, "pathData")).append('\'')
                    if (xml.getAttributeIntValue(ANDROID, "fillType", 0) == 1) tracos.append(" fill-rule='evenodd'")
                    xml.getAttributeFloatValue(ANDROID, "fillAlpha", 1f).let { if (it < 1f) tracos.append(" fill-opacity='$it'") }
                    tracos.append("/>")
                }
            }
            Desenho(quadro, tracos.toString())
        }
    }

    /** Um desenho do app escrito dentro da página, na cor da letra em volta. Só enfeite: o leitor de tela passa direto. */
    fun desenho(@DrawableRes desenho: Int): String = ler(desenho).run { "<svg viewBox='$quadro' aria-hidden='true'>$tracos</svg>" }

    /** O desenho de um passo, no papel do assunto, com a descrição para o leitor de tela. */
    fun quadro(figura: Figura, tema: Tema): String = figura.desenho()?.let { "<div class='quadro ${tema.classe}' role='img' aria-label='${figura.descricao.html()}'>${desenho(it)}</div>" }.orEmpty()

    /** O desenho do bornal na aba do navegador. */
    val marca: Entrega get() = ler(R.drawable.gravura_bornal).let {
        Entrega.texto("image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 96 96'><rect width='96' height='96' rx='24' fill='${Paleta.CLARA.esquema.primary.css()}'/><g fill='#fff' transform='translate(9 9) scale(.8125)'>${it.tracos}</g></svg>")
    }

    /** O sertão do alto do Início, de dia ou de noite. Em tela larga, a serra e o chão esticam, e o resto fica no meio. */
    fun ceu(noite: Boolean): String {
        fun camadas(vararg partes: Pair<Int, String>) = partes.joinToString("") { (desenho, cor) -> "<g fill='var(--$cor)'>${ler(desenho).tracos}</g>" }
        val astro = if (noite) camadas(R.drawable.cena_lua to "lua") else camadas(R.drawable.cena_sol to "sol", R.drawable.cena_aves to "aves")
        val quadro = ler(R.drawable.cena_chao).quadro
        return "<svg viewBox='$quadro' aria-hidden='true'>$astro</svg>" +
            "<svg viewBox='$quadro' preserveAspectRatio='none' aria-hidden='true'>${camadas(R.drawable.cena_papel_longe to "fundo", R.drawable.cena_longe to "longe", R.drawable.cena_papel_chao to "fundo", R.drawable.cena_chao to "chao")}</svg>" +
            "<svg viewBox='$quadro' aria-hidden='true'>${camadas(R.drawable.cena_papel_mandacarus to "fundo", R.drawable.cena_mandacarus to "mandacaru", R.drawable.cena_flores to "flor")}</svg>"
    }

    /**
     * A capa de um assunto. O cartão do início e o alto da página do assunto têm o mesmo nome de passagem:
     * no navegador que sabe, um cresce até virar o outro, como no app. Nos outros, a página só troca.
     */
    fun nomeDaPassagem(tema: Tema) = "style='view-transition-name:${tema.pasta}'"

    fun gravura(tema: Tema): String = desenho(tema.gravura())

    /** As letras do app, pedidas pela folha de estilo. O número da versão no endereço faz o navegador buscar de novo depois de uma atualização. */
    fun letra(nome: String?): Entrega? {
        val arquivo = LETRAS_DO_APP[nome] ?: return null
        val dados = contexto.resources.openRawResource(arquivo).use { it.readBytes() }
        return Entrega(200, "font/ttf", dados.size.toLong(), mapOf("Cache-Control" to "max-age=31536000, immutable")) { desde -> dados.inputStream().apply { skip(desde) } }
    }

    /** O que vai no alto de toda página: cores da barra do navegador, desenho da aba e a folha de estilo. */
    val cabeca: String by lazy {
        "<meta name='theme-color' media='(prefers-color-scheme:light)' content='${Paleta.CLARA.esquema.background.css()}'>" +
            "<meta name='theme-color' media='(prefers-color-scheme:dark)' content='${Paleta.ESCURA.esquema.background.css()}'>" +
            "<link rel='icon' type='image/svg+xml' href='/marca.svg'><style>${estilo()}</style>"
    }

    private fun estilo(): String = buildString {
        for ((nome, familia, peso) in listOf(Triple("cartaz.ttf", "Cartaz", "800"), Triple("titulo.ttf", "Titulo", "700"), Triple("texto.ttf", "Texto", "400 700")))
            append("@font-face{font-family:$familia;font-weight:$peso;font-display:swap;src:url(/letras/$nome?v=${BuildConfig.VERSION_CODE})}")
        append(":root{color-scheme:light dark;${cores(Paleta.CLARA)}}@media(prefers-color-scheme:dark){:root{${cores(Paleta.ESCURA)}}}")
        Papel.entries.forEach { append(".${it.classe}{--papel:var(--${it.classe}-papel);--tinta:var(--${it.classe}-tinta)}") }
        append(FOLHA.replace(Regex("\n\\s*"), ""))
    }

    private fun cores(paleta: Paleta): String {
        val cena = coresDaCena(paleta)
        val soltas = paleta.esquema.run {
            mapOf(
                "fundo" to background, "letra" to onBackground, "fraca" to onSurfaceVariant, "cartao" to surfaceContainer, "campo" to surfaceContainerHigh, "marca" to primary, "na-marca" to onPrimary,
                "selo" to primaryContainer, "no-selo" to onPrimaryContainer, "costura" to secondary, "traco" to outline, "socorro" to paleta.socorro.fundo, "no-socorro" to paleta.socorro.frente,
                "sol" to cena.sol, "lua" to cena.lua, "aves" to cena.aves, "longe" to cena.longe, "chao" to cena.chao, "mandacaru" to cena.mandacaru, "flor" to cena.flor,
            )
        }
        val papeis = Papel.entries.flatMap { papel -> papel.cores(paleta).let { listOf("${papel.classe}-papel" to it.papel, "${papel.classe}-tinta" to it.tinta) } }
        return (soltas.toList() + papeis).joinToString(";") { (nome, cor) -> "--$nome:${cor.css()}" }
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"

        /**
         * Medidas em rem e em em: a página cresce junto com a letra que a pessoa escolheu no navegador.
         * Quem visita o Farol pode ter um navegador de 2019, o de fábrica do Android 10: medida que ele não conhece vem depois de outra que ele entende,
         * e o espaço entre ícone e texto é margem, porque `gap` ali só vale nas grades.
         */
        const val FOLHA = """
            @media(prefers-reduced-motion:no-preference){@view-transition{navigation:auto}}
            *{box-sizing:border-box}html{-webkit-text-size-adjust:100%;text-size-adjust:100%}
            body{margin:0;background:var(--fundo);color:var(--letra);font:1.0625rem/1.5 Texto,system-ui,sans-serif;overflow-wrap:break-word;overflow-wrap:anywhere}
            main{max-width:42rem;margin:auto;padding:14px 16px 56px}
            h1,h2,b,.resumo{text-wrap:balance}h1{font:800 2.3rem/1.06 Cartaz,system-ui,sans-serif;font-size:min(2.3rem,10.5vw);margin:16px 4px 14px}
            h2{font:700 1.3rem/1.25 Titulo,system-ui,sans-serif;margin:30px 4px 10px}p{margin:0 4px 12px}a{color:var(--marca)}svg{display:block;flex:none;fill:currentColor}
            .ceu{position:relative;overflow:hidden;height:172px;height:clamp(172px,44vw,236px)}.ceu svg{position:absolute;left:0;bottom:0;width:100%;height:100%}
            .ceu h1{position:relative;max-width:42rem;margin:auto;padding:18px 20px;font-size:2.9rem;font-size:min(2.9rem,13vw)}
            .voltar{display:inline-flex;align-items:center;min-height:48px;padding:8px 20px 8px 14px;border-radius:32px;background:var(--campo);color:var(--letra);font-weight:600;line-height:1.2;text-decoration:none}.voltar svg{width:1.4em;height:1.4em;margin-right:8px}
            .busca{display:flex;align-items:center;background:var(--campo);border-radius:32px;padding:6px 6px 6px 18px;margin:0 0 14px}.busca svg{width:1.4em;height:1.4em;color:var(--marca)}
            .busca input{flex:1;min-width:0;min-height:48px;margin:0 10px;padding:0;border:0;outline:0;background:none;color:inherit;font:inherit}.busca input:placeholder-shown{text-overflow:ellipsis}::placeholder{color:var(--fraca);opacity:1}.busca:focus-within{outline:3px solid var(--marca)}.busca button{width:auto;min-height:48px;border-radius:26px}
            .botao,button{display:flex;align-items:center;justify-content:center;width:100%;min-height:58px;padding:10px 22px;border:0;border-radius:20px;background:var(--marca);color:var(--na-marca);font:600 1.0625rem/1.25 Texto,system-ui,sans-serif;text-align:center;text-decoration:none;cursor:pointer}
            .botao{margin:0 0 14px}.botao svg{width:1.5em;height:1.5em;margin-right:10px}.socorro{background:var(--socorro);color:var(--no-socorro)}
            .folheto{display:flex;flex-direction:column;justify-content:space-between;min-height:10rem;padding:16px 12px 12px 18px;border-radius:26px;background:var(--papel);color:var(--letra);text-decoration:none}
            .folheto b{display:block;font:700 1.25rem/1.2 Titulo,system-ui,sans-serif}.folheto small{display:block;margin-top:2px;color:var(--tinta);font-size:.95rem;font-weight:600;line-height:1.35}
            .folheto svg{width:76px;height:76px;margin-top:8px;align-self:flex-end;color:var(--tinta)}
            .largo,.capa{flex-direction:row;align-items:center;min-height:0;margin:0 0 10px;padding-left:20px}.largo>span,.capa>div{flex:1;min-width:0}.largo svg{width:88px;height:88px;margin:0 0 0 8px;align-self:center}
            .capa{border-radius:32px;margin:14px 0 14px;padding:18px 16px 18px 20px}.capa h1{margin:0}.capa p{margin:6px 0 0;color:var(--tinta);font-weight:600;line-height:1.35}.capa svg{width:108px;height:108px;margin:0 0 0 8px;align-self:center}
            .grade{display:grid;grid-template-columns:repeat(auto-fill,minmax(10.5rem,1fr));grid-template-columns:repeat(auto-fill,minmax(min(100%,10.5rem),1fr));gap:10px}
            .lista{display:grid;gap:3px;margin:0 0 14px}.linha{display:flex;align-items:center;min-height:64px;padding:11px 20px 11px 18px;border-radius:6px;background:var(--cartao);color:var(--letra);text-decoration:none}
            .linha:first-child{border-top-left-radius:26px;border-top-right-radius:26px}.linha:last-child{border-bottom-left-radius:26px;border-bottom-right-radius:26px}
            .linha>span{flex:1;min-width:0}.linha b{display:block;font-weight:600;line-height:1.3}.linha small{display:block;color:var(--fraca);font-size:.95rem;line-height:1.4}
            .linha>*+*,.linha::after{margin-left:14px}.linha::after{content:'';flex:none;width:9px;height:9px;border:solid var(--traco);border-width:0 2.5px 2.5px 0;transform:rotate(-45deg)}
            .resumo{color:var(--marca);font:700 1.3rem/1.3 Titulo,system-ui,sans-serif}.nota{color:var(--fraca);font-size:.95rem}
            ol,ul{list-style:none;margin:0 4px;padding:0}li{position:relative;margin:0 0 14px}ol{counter-reset:passo}ol li{counter-increment:passo;min-height:2.1em;padding:.25em 0 0 3em}
            ol li::before{content:counter(passo);position:absolute;left:0;top:0;width:2.1em;height:2.1em;border-radius:.6em;background:var(--selo);color:var(--no-selo);font-weight:600;text-align:center;line-height:2.1em}
            ul li{padding-left:24px}ul li::before{content:'';position:absolute;left:0;top:calc(.75em - 2px);width:12px;height:4px;border-radius:2px;background:var(--costura)}
            .quadro{max-width:25rem;margin:12px 0 4px;overflow:hidden;border-radius:22px;background:var(--papel);color:var(--tinta)}.quadro svg{width:100%;height:auto}
            .recado{margin:0 0 10px;padding:14px 18px 16px;border-radius:26px 26px 26px 6px;background:var(--cartao)}.recado small{color:var(--fraca);font-size:.95rem}.recado p{margin:4px 0 0}
            .porque{display:block;margin-top:2px;color:var(--fraca);font-size:.95rem;line-height:1.4}
            table{width:100%;margin:10px 0 14px;border-collapse:separate;border-spacing:0;border-radius:22px;overflow:hidden;background:var(--cartao);line-height:1.4}th,td{padding:12px 16px;text-align:left;vertical-align:middle;overflow-wrap:anywhere}th{background:var(--papel);color:var(--fraca);font-size:.95rem}td:first-child{font-weight:600}tbody tr:nth-child(even) td{background:var(--papel)}
            .sozinho{margin:26px 0 14px;padding:4px 16px 6px;border-radius:26px;background:var(--selo);color:var(--no-selo)}.sozinho h2{margin-top:14px}.sozinho .porque{color:inherit}.sozinho ol li::before{background:var(--no-selo);color:var(--selo)}.sozinho ul li::before{background:var(--no-selo)}
            .alto{display:grid;gap:16px}label{display:block;margin:0 4px;font-weight:600}.alto input,textarea{display:block;width:100%;min-height:56px;margin-top:6px;padding:14px 18px;border:1.5px solid var(--traco);border-radius:20px;background:var(--cartao);color:inherit;font:inherit;font-weight:400}
            .vazio{display:grid;justify-items:center;gap:16px;padding:28px 12px;color:var(--fraca);text-align:center}.vazio svg{width:128px;height:128px;color:var(--costura)}
            a:focus-visible,button:focus-visible,.alto input:focus-visible,textarea:focus-visible{outline:3px solid var(--letra);outline-offset:2px}
        """
    }
}

/** O nome da cor na folha de estilo. */
internal val Papel.classe get() = name.lowercase()

/** A classe de um cartão ou de uma capa na cor do assunto. */
internal val Tema.classe get() = papel.classe
