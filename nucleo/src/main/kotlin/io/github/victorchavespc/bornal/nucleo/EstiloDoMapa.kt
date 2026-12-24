package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Cores do mapa numa aparência, em "#rrggbb". */
class CoresDoMapa(
    val terra: String, val agua: String, val nomeDaAgua: String, val mata: String, val cidade: String, val predio: String, val areia: String,
    val rua: String, val contornoDaRua: String, val avenida: String, val contornoDaAvenida: String, val rodovia: String, val contornoDaRodovia: String, val trilha: String, val trem: String,
    val divisa: String, val texto: String, val textoFraco: String, val halo: String,
    val rota: String, val contornoDaRota: String, val gravada: String, val destaque: String,
) {
    companion object {
        val CLARO = CoresDoMapa(
            terra = "#f6f0e2", agua = "#a9d3dc", nomeDaAgua = "#2f6d7c", mata = "#d5e2bf", cidade = "#ede3cf", predio = "#dccfb6", areia = "#f0e2b8",
            rua = "#ffffff", contornoDaRua = "#d3c6ac", avenida = "#ffffff", contornoDaAvenida = "#b9a98a", rodovia = "#f3bf6a", contornoDaRodovia = "#b07a22", trilha = "#8a6a3c", trem = "#8d8676",
            divisa = "#8b7f98", texto = "#2a251a", textoFraco = "#5f5745", halo = "#fbf7ee", rota = "#1769c9", contornoDaRota = "#0b3a73", gravada = "#b0338f", destaque = "#1b5a41",
        )
        val ESCURO = CoresDoMapa(
            terra = "#0d0c0a", agua = "#12303a", nomeDaAgua = "#7fb9c8", mata = "#121b12", cidade = "#181510", predio = "#262119", areia = "#1d1a10",
            rua = "#38332a", contornoDaRua = "#0d0c0a", avenida = "#5a5140", contornoDaAvenida = "#0d0c0a", rodovia = "#a97526", contornoDaRodovia = "#2b1d08", trilha = "#8c734a", trem = "#5d584c",
            divisa = "#857a94", texto = "#f1ebdf", textoFraco = "#b9b09c", halo = "#000000", rota = "#5aa9ff", contornoDaRota = "#04264d", gravada = "#ff8fdc", destaque = "#e8b25e",
        )
        val SOL = CoresDoMapa(
            terra = "#ffffff", agua = "#86c5e8", nomeDaAgua = "#00405e", mata = "#cfe8c4", cidade = "#f1f1f1", predio = "#cfcfcf", areia = "#fff0b8",
            rua = "#ffffff", contornoDaRua = "#7a7a7a", avenida = "#ffe27a", contornoDaAvenida = "#3d3d3d", rodovia = "#ff9d1c", contornoDaRodovia = "#000000", trilha = "#5a3500", trem = "#444444",
            divisa = "#55336e", texto = "#000000", textoFraco = "#222222", halo = "#ffffff", rota = "#0040d0", contornoDaRota = "#000000", gravada = "#a00080", destaque = "#00331f",
        )
        val VERMELHO = CoresDoMapa(
            terra = "#000000", agua = "#1f0000", nomeDaAgua = "#a82020", mata = "#0a0000", cidade = "#0c0000", predio = "#1c0000", areia = "#0c0000",
            rua = "#3d0808", contornoDaRua = "#000000", avenida = "#5c0e0e", contornoDaAvenida = "#000000", rodovia = "#8f1a1a", contornoDaRodovia = "#1a0000", trilha = "#701414", trem = "#4a0c0c",
            divisa = "#6a1515", texto = "#e02a2a", textoFraco = "#b02222", halo = "#000000", rota = "#ff5a5a", contornoDaRota = "#4a0000", gravada = "#ff9a9a", destaque = "#ff4a4a",
        )
    }
}

/** Um arquivo de mapa pronto para desenhar: [endereco] no formato do MapLibre, [caixa] com oeste, sul, leste e norte. */
data class FonteDeMapa(val nome: String, val endereco: String, val caixa: List<Double>)

/**
 * O desenho do mapa, escrito para as camadas do Protomaps (versão 4). O mapa-múndi fica por baixo; por cima vêm as ruas de cada estado,
 * o satélite de cada cidade e o que o aplicativo põe na hora: lugares, soro, marcadores, trilha, rota e posição.
 */
object EstiloDoMapa {
    /** Fontes que o aplicativo preenche com GeoJSON. */
    const val LUGARES = "lugares"
    const val SORO = "soro"
    const val MARCADORES = "marcadores"
    const val TRILHA = "trilha"
    const val RISCOS = "riscos"
    const val ROTA = "rota"
    const val ANDADO = "andado"
    const val ESCOLHIDO = "escolhido"
    const val POSICAO = "posicao"
    val PREENCHIDAS = listOf(RISCOS, TRILHA, ROTA, ANDADO, LUGARES, SORO, MARCADORES, ESCOLHIDO, POSICAO)

    fun montar(mundo: String, estados: List<FonteDeMapa>, satelites: List<FonteDeMapa>, cores: CoresDoMapa, letras: String): String {
        val comSatelite = satelites.isNotEmpty()
        val fontes = buildList {
            add(""""mundo":{"type":"vector","url":"$mundo"}""")
            for (e in estados) add(""""ruas-${e.nome}":{"type":"vector","url":"${e.endereco}"}""")
            for (s in satelites) add(""""satelite-${s.nome}":{"type":"raster","url":"${s.endereco}","tileSize":512}""")
            for (nome in PREENCHIDAS) add(""""$nome":{"type":"geojson","data":{"type":"FeatureCollection","features":[]}}""")
        }
        val camadas = buildList {
            add("""{"id":"fundo","type":"background","paint":{"background-color":"${cores.agua}"}}""")
            addAll(Desenho("mundo", "mundo", cores, false, estados).chao())
            add(Desenho("mundo", "mundo", cores, false, estados).estradasDoMundo())
            for (e in estados) addAll(Desenho(e.nome, "ruas-${e.nome}", cores, false).chao())
            for (s in satelites) add("""{"id":"satelite-${s.nome}","type":"raster","source":"satelite-${s.nome}","minzoom":8,"paint":{"raster-opacity":["interpolate",["linear"],["zoom"],8,0,9,1]}}""")
            for (e in estados) addAll(Desenho(e.nome, "ruas-${e.nome}", cores, comSatelite).caminhos())
            add(Desenho("mundo", "mundo", cores, false, estados).divisas())
            addAll(linhasDoAplicativo(cores))
            for (e in estados) addAll(Desenho(e.nome, "ruas-${e.nome}", cores, comSatelite).nomes())
            addAll(Desenho("mundo", "mundo", cores, comSatelite, estados).nomesDoMundo())
            addAll(simbolosDoAplicativo(cores))
        }
        return """{"version":8,"name":"Bornal","glyphs":"$letras","sources":{${fontes.joinToString(",")}},"layers":[${camadas.joinToString(",\n")}]}"""
    }

    private class Desenho(val sufixo: String, val fonte: String, val c: CoresDoMapa, val sobreFoto: Boolean, val cobertos: List<FonteDeMapa> = emptyList()) {
        private fun camada(id: String, tipo: String, origem: String, resto: String) = """{"id":"$id-$sufixo","type":"$tipo","source":"$fonte","source-layer":"$origem",$resto}"""
        private val brilho = if (sobreFoto) ""","line-opacity":0.5""" else ""

        fun chao() = listOf(
            camada("terra", "fill", "earth", """"filter":["==",["geometry-type"],"Polygon"],"paint":{"fill-color":"${c.terra}"}"""),
            camada("cidade", "fill", "landuse", """"filter":["in",["get","kind"],["literal",["residential","urban_area","commercial","industrial","neighbourhood"]]],"paint":{"fill-color":"${c.cidade}"}"""),
            camada("mata", "fill", "landuse", """"filter":["in",["get","kind"],["literal",["park","forest","wood","nature_reserve","national_park","protected_area","grass","meadow","scrub","garden","recreation_ground","village_green","orchard","golf_course","cemetery"]]],"paint":{"fill-color":"${c.mata}","fill-opacity":["interpolate",["linear"],["zoom"],6,0.6,12,1]}"""),
            camada("areia", "fill", "landuse", """"filter":["in",["get","kind"],["literal",["beach","sand","bare_rock"]]],"paint":{"fill-color":"${c.areia}"}"""),
            camada("agua", "fill", "water", """"filter":["==",["geometry-type"],"Polygon"],"paint":{"fill-color":"${c.agua}"}"""),
            camada("rio", "line", "water", """"filter":["all",["==",["geometry-type"],"LineString"],["in",["get","kind"],["literal",["river","canal"]]]],"layout":{"line-cap":"round","line-join":"round"},"paint":{"line-color":"${c.agua}","line-width":["interpolate",["exponential",1.5],["zoom"],7,0.6,12,2,16,7]}"""),
            camada("riacho", "line", "water", """"minzoom":11,"filter":["all",["==",["geometry-type"],"LineString"],["in",["get","kind"],["literal",["stream","ditch","drain"]]]],"paint":{"line-color":"${c.agua}","line-width":["interpolate",["exponential",1.5],["zoom"],11,0.5,16,3]}"""),
        )

        fun caminhos(): List<String> {
            val rodovia = """["any",["==",["get","kind"],"highway"],["in",["get","kind_detail"],["literal",["motorway","trunk"]]]]"""
            val avenida = """["all",["==",["get","kind"],"major_road"],["!",["in",["get","kind_detail"],["literal",["trunk"]]]]]"""
            val rua = """["in",["get","kind"],["literal",["minor_road","other"]]]"""
            fun largura(a: Double, b: Double, d: Double, extra: Double) = """["interpolate",["exponential",1.6],["zoom"],7,${a + extra * 0.8},12,${b + extra},18,${d + extra * 2}]"""
            fun via(id: String, filtro: String, cor: String, contorno: String, a: Double, b: Double, d: Double, desde: Int) = listOf(true, false).map { ehContorno ->
                camada((if (ehContorno) "contorno-" else "") + id, "line", "roads", """"minzoom":$desde,"filter":$filtro,"layout":{"line-cap":"round","line-join":"round"},"paint":{"line-color":"${if (ehContorno) contorno else cor}","line-width":${largura(a, b, d, if (ehContorno) 1.5 else 0.0)}$brilho}""")
            }
            val ruas = via("rua", rua, c.rua, c.contornoDaRua, 0.1, 0.8, 16.0, 12)
            val avenidas = via("avenida", avenida, c.avenida, c.contornoDaAvenida, 1.1, 2.6, 20.0, 6)
            val rodovias = via("rodovia", rodovia, c.rodovia, c.contornoDaRodovia, 1.8, 3.8, 24.0, 5)
            return listOfNotNull(
                if (sobreFoto) null else camada("predio", "fill", "buildings", """"minzoom":14,"filter":["==",["geometry-type"],"Polygon"],"paint":{"fill-color":"${c.predio}","fill-opacity":["interpolate",["linear"],["zoom"],14,0,15,1]}"""),
                camada("pista", "line", "roads", """"minzoom":10,"filter":["==",["get","kind"],"aeroway"],"paint":{"line-color":"${c.predio}","line-width":["interpolate",["exponential",1.6],["zoom"],10,1,16,24]}"""),
                camada("caminho", "line", "roads", """"minzoom":11,"filter":["==",["get","kind"],"path"],"paint":{"line-color":"${c.trilha}","line-dasharray":[2,1.4],"line-width":["interpolate",["exponential",1.4],["zoom"],11,0.6,14,1.4,18,3.5]}"""),
                ruas[0], avenidas[0], rodovias[0], ruas[1], avenidas[1], rodovias[1],
                camada("trem", "line", "roads", """"minzoom":9,"filter":["==",["get","kind"],"rail"],"paint":{"line-color":"${c.trem}","line-dasharray":[4,2],"line-width":1.4}"""),
                camada("balsa", "line", "roads", """"minzoom":8,"filter":["==",["get","kind"],"ferry"],"paint":{"line-color":"${c.nomeDaAgua}","line-dasharray":[3,2],"line-width":1.2}"""),
            )
        }

        private fun texto(cor: String) = """"text-color":"$cor","text-halo-color":"${c.halo}","text-halo-width":1.6"""
        private val sigla = """["any",["has","ref"],["has","shield_text"]]"""

        fun nomes() = listOf(
            camada("nome-rio", "symbol", "water", """"minzoom":11,"filter":["all",["==",["geometry-type"],"LineString"],["has","name"]],"layout":{"symbol-placement":"line","text-field":["get","name"],"text-font":["Noto Sans Italic"],"text-size":12},"paint":{${texto(c.nomeDaAgua)}}"""),
            camada("nome-agua", "symbol", "water", """"minzoom":9,"filter":["all",["==",["geometry-type"],"Point"],["has","name"]],"layout":{"text-field":["get","name"],"text-font":["Noto Sans Italic"],"text-size":12,"text-max-width":8},"paint":{${texto(c.nomeDaAgua)}}"""),
            camada("nome-rua", "symbol", "roads", """"minzoom":13,"filter":["all",["has","name"],["in",["get","kind"],["literal",["minor_road","major_road","highway","path","other"]]]],"layout":{"symbol-placement":"line","text-field":["get","name"],"text-font":["Noto Sans Regular"],"text-size":["interpolate",["linear"],["zoom"],13,11,18,15]},"paint":{${texto(c.texto)}}"""),
            camada("sigla", "symbol", "roads", """"minzoom":7,"filter":["all",$sigla,["in",["get","kind"],["literal",["highway","major_road"]]]],"layout":{"symbol-placement":"line","symbol-spacing":320,"text-rotation-alignment":"viewport","text-field":["coalesce",["get","ref"],["get","shield_text"]],"text-font":["Noto Sans Medium"],"text-size":11},"paint":{"text-color":"${c.halo}","text-halo-color":"${c.contornoDaRodovia}","text-halo-width":3}""").let { if (c === CoresDoMapa.ESCURO || c === CoresDoMapa.VERMELHO) it.replace(""""text-color":"${c.halo}"""", """"text-color":"${c.texto}"""") else it },
            camada("bairro", "symbol", "places", """"minzoom":12,"filter":["in",["get","kind"],["literal",["neighbourhood","macrohood"]]],"layout":{"text-field":["get","name"],"text-font":["Noto Sans Medium"],"text-size":["interpolate",["linear"],["zoom"],12,11,16,15],"text-max-width":7,"text-letter-spacing":0.04},"paint":{${texto(c.textoFraco)}}"""),
            camada("lugarejo", "symbol", "places", """"minzoom":10,"filter":["all",["==",["get","kind"],"locality"],["!",["in",["get","kind_detail"],["literal",["city","town"]]]]],"layout":{"symbol-sort-key":["get","min_zoom"],"text-field":["get","name"],"text-font":["Noto Sans Regular"],"text-size":["interpolate",["linear"],["zoom"],10,11,15,15],"text-max-width":8},"paint":{${texto(c.textoFraco)}}"""),
            camada("cidades", "symbol", "places", """"minzoom":5,"filter":["all",["==",["get","kind"],"locality"],["in",["get","kind_detail"],["literal",["city","town"]]]],"layout":{"symbol-sort-key":["get","min_zoom"],"text-field":["get","name"],"text-font":["Noto Sans Medium"],"text-size":["interpolate",["linear"],["zoom"],5,["case",["<=",["get","min_zoom"],5],13,11],12,["case",["<=",["get","min_zoom"],7],20,16]],"text-max-width":8},"paint":{${texto(c.texto)}}"""),
        )

        private fun foraDosEstados(): String = cobertos.joinToString("") { e ->
            val (o, s, l, n) = e.caixa
            """,["!",["within",{"type":"Polygon","coordinates":[[[$o,$s],[$l,$s],[$l,$n],[$o,$n],[$o,$s]]]}]]"""
        }

        fun estradasDoMundo() = camada("estrada", "line", "roads", """"minzoom":4,"maxzoom":9,"filter":["in",["get","kind"],["literal",["highway","major_road"]]],"paint":{"line-color":"${c.rodovia}","line-width":["interpolate",["linear"],["zoom"],4,0.4,8,1.4],"line-opacity":0.8}""")

        fun divisas() = camada("divisa", "line", "boundaries", """"paint":{"line-color":"${c.divisa}","line-dasharray":[3,2],"line-width":["case",["==",["get","kind"],"country"],1.6,0.8]}""")

        fun nomesDoMundo() = listOf(
            camada("oceano", "symbol", "water", """"filter":["all",["==",["geometry-type"],"Point"],["has","name"]],"layout":{"text-field":["get","name"],"text-font":["Noto Sans Italic"],"text-size":13,"text-max-width":7},"paint":{${texto(c.nomeDaAgua)}}"""),
            camada("cidade-longe", "symbol", "places", """"minzoom":3,"filter":["all",["==",["get","kind"],"locality"]${foraDosEstados()}],"layout":{"symbol-sort-key":["get","min_zoom"],"text-field":["get","name"],"text-font":["Noto Sans Regular"],"text-size":["interpolate",["linear"],["zoom"],3,11,8,15],"text-max-width":8},"paint":{${texto(c.texto)}}"""),
            camada("regiao", "symbol", "places", """"minzoom":4,"maxzoom":8,"filter":["==",["get","kind"],"region"],"layout":{"text-field":["get","name"],"text-font":["Noto Sans Medium"],"text-size":12,"text-letter-spacing":0.08,"text-max-width":8},"paint":{${texto(c.textoFraco)}}"""),
            camada("pais", "symbol", "places", """"maxzoom":6,"filter":["==",["get","kind"],"country"],"layout":{"symbol-sort-key":["get","min_zoom"],"text-field":["get","name"],"text-font":["Noto Sans Medium"],"text-size":["interpolate",["linear"],["zoom"],1,11,5,16],"text-max-width":7},"paint":{${texto(c.texto)}}"""),
        )
    }

    private fun linhasDoAplicativo(c: CoresDoMapa): List<String> {
        val redonda = """"layout":{"line-cap":"round","line-join":"round"}"""
        return listOf(
            """{"id":"riscos","type":"line","source":"$RISCOS",$redonda,"paint":{"line-color":["coalesce",["get","cor"],"${c.gravada}"],"line-width":["coalesce",["get","largura"],4]}}""",
            """{"id":"trilha","type":"line","source":"$TRILHA",$redonda,"paint":{"line-color":"${c.gravada}","line-width":["interpolate",["linear"],["zoom"],8,2,16,5]}}""",
            """{"id":"rota-contorno","type":"line","source":"$ROTA",$redonda,"paint":{"line-color":"${c.contornoDaRota}","line-width":["interpolate",["linear"],["zoom"],8,5,16,13]}}""",
            """{"id":"rota","type":"line","source":"$ROTA",$redonda,"paint":{"line-color":"${c.rota}","line-width":["interpolate",["linear"],["zoom"],8,3,16,9]}}""",
            """{"id":"andado","type":"line","source":"$ANDADO",$redonda,"paint":{"line-color":"${c.textoFraco}","line-width":["interpolate",["linear"],["zoom"],8,3,16,9]}}""",
        )
    }

    private fun simbolosDoAplicativo(c: CoresDoMapa): List<String> {
        fun simbolo(id: String, fonte: String, letra: Int, sobrepoe: Boolean, desdeNome: Int) =
            """{"id":"$id","type":"symbol","source":"$fonte","layout":{"icon-image":["get","icone"],"icon-allow-overlap":$sobrepoe,"icon-size":["interpolate",["linear"],["zoom"],8,0.7,14,1],"symbol-sort-key":["coalesce",["get","ordem"],0],"text-field":["step",["zoom"],"",$desdeNome,["get","nome"]],"text-font":["Noto Sans Medium"],"text-size":$letra,"text-offset":[0,1.4],"text-anchor":"top","text-optional":true,"text-max-width":9},"paint":{"text-color":"${c.texto}","text-halo-color":"${c.halo}","text-halo-width":1.8}}"""
        return listOf(
            simbolo("lugares", LUGARES, 12, false, 13),
            simbolo("soro", SORO, 12, true, 10),
            simbolo("marcadores", MARCADORES, 13, true, 9),
            simbolo("escolhido", ESCOLHIDO, 14, true, 0),
            """{"id":"precisao","type":"fill","source":"$POSICAO","filter":["==",["geometry-type"],"Polygon"],"paint":{"fill-color":"${c.rota}","fill-opacity":0.15}}""",
            """{"id":"posicao","type":"symbol","source":"$POSICAO","filter":["==",["geometry-type"],"Point"],"layout":{"icon-image":["get","icone"],"icon-allow-overlap":true,"icon-ignore-placement":true,"icon-rotation-alignment":"map","icon-rotate":["coalesce",["get","rumo"],0]}}""",
        )
    }
}

/** Monta GeoJSON para as fontes do mapa. */
object GeoJson {
    val VAZIO = colecao(emptyList())

    fun colecao(partes: List<JsonObject>) = JsonObject(mapOf("type" to JsonPrimitive("FeatureCollection"), "features" to JsonArray(partes))).toString()

    fun ponto(lugar: Lugar, dados: Map<String, Any?> = emptyMap()) = peca("Point", par(lugar), dados)

    fun linha(pontos: List<Lugar>, dados: Map<String, Any?> = emptyMap()) = peca("LineString", JsonArray(pontos.map(::par)), dados)

    fun circulo(centro: Lugar, metros: Double) = peca("Polygon", JsonArray(listOf(JsonArray((0..36).map { par(centro.aFrente(metros, it * 10.0)) }))), emptyMap())

    private fun par(l: Lugar) = JsonArray(listOf(JsonPrimitive(l.longitude), JsonPrimitive(l.latitude)))

    private fun peca(tipo: String, coordenadas: JsonArray, dados: Map<String, Any?>) = JsonObject(mapOf(
        "type" to JsonPrimitive("Feature"),
        "properties" to JsonObject(dados.filterValues { it != null }.mapValues { (_, v) -> when (v) { is Number -> JsonPrimitive(v); is Boolean -> JsonPrimitive(v); else -> JsonPrimitive(v.toString()) } }),
        "geometry" to JsonObject(mapOf("type" to JsonPrimitive(tipo), "coordinates" to coordenadas)),
    ))

    internal fun confere(texto: String) = Json.parseToJsonElement(texto)
}
