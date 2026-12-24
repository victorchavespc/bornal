package io.github.victorchavespc.bornal.aparelho

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Cada classe é chamada separadamente por scripts/ci/emulador.sh, na ordem certa e com as permissões certas. */

@RunWith(AndroidJUnit4::class)
class SemPermissao {
    @Test fun seguePelaAreaPropria() = Robo().run {
        abrir()
        ver("Liberar a pasta Bornal")
        fotografar("01-preparar")
        tocar("Continuar sem liberar tudo")
        ver("Pasta única desativada")
        fotografar("02-sem-pasta")
        abrir()
        assertFalse("voltou a insistir na permissão", haNaTela("Liberar a pasta Bornal"))
    }
}

@RunWith(AndroidJUnit4::class)
class PercorreTelas {
    @Test fun todasAsTelas() = Robo().run {
        abrir()
        ver("Arquivos conferidos")
        fotografar("03-inicio")

        tocar("Ferramentas")
        tocar("Notas")
        ver("Nenhuma nota ainda")
        fotografar("04-notas-vazio")
        tocar("Nova nota")
        escrever(0, "Rascunho")
        fotografar("05-nota")
        tocar("Salvar")
        tocar("Rascunho")
        tocar("Apagar")
        ver("Apagar esta nota?")
        confirmar("Apagar")
        ver("Nenhuma nota ainda")
        voltar()
        tocar("Kit")

        tocar("Ajustes")
        ver("/storage/emulated/0/Bornal")
        fotografar("06-ajustes")
        tocar("Copiar tudo")
        ver("Conecte o pendrive")
        fotografar("07-copiar")
        voltar()
        tocar("Teste de velocidade")
        tocar("Começar")
        assertTrue("o teste de velocidade não terminou", aparelho.wait(Until.hasObject(By.pkg(PACOTE).text("Enviar resultado")), 120_000))
        fotografar("08-velocidade")
        voltar()
        tocar("Remover tudo")
        ver("Não dá para desfazer")
        fotografar("09-remover")
        tocar("Cancelar")
        voltar()
        ver("Arquivos conferidos")
        Unit
    }
}

/** Em avião: cada função da Fase 1 abre, e SOCORRO chega à RCP em até 3 toques. */
@RunWith(AndroidJUnit4::class)
class KitSemInternet {
    @Test fun socorroEFerramentas() = Robo().run {
        abrir()
        tocar("SOCORRO")
        fotografar("20-socorro")
        tocar("RCP: não respira")
        ver("Adulto")
        fotografar("21-rcp")
        voltar()
        tocar("Engasgou")
        ver("Passo 1 de")
        fotografar("22-passos")
        tocar("Próximo")
        ver("Passo 2 de")
        voltar()
        voltar()
        tocar("Ferramentas")
        FERRAMENTAS.forEachIndexed { i, nome ->
            tocar(nome)
            ver(nome)
            fotografar("%d-%s".format(30 + i, nome.lowercase().replace(Regex("[^a-z]+"), "-")))
            voltar()
        }
    }

    private companion object {
        val FERRAMENTAS = listOf(
            "RCP", "Emergência em outros países", "Frases de emergência", "Respiração guiada", "Lanterna", "Apito", "Código Morse", "Bússola", "Sol e lua", "Mapa do céu",
            "Tratamento de água", "Distância do raio", "Barômetro", "Nível e altura", "Precipitação nuclear", "Conversor de unidades", "Ficha médica", "Plano de família", "Mantimentos",
        )
    }
}

@RunWith(AndroidJUnit4::class)
class CriaDados {
    @Test fun notaESenha() = Robo().run {
        abrir()
        tocar("Ferramentas")
        tocar("Notas")
        tocar("Nova nota")
        escrever(0, NOTA)
        tocar("Salvar")
        ver(NOTA)
        voltar()
        tocar("Kit")
        tocar("Ajustes")
        tocar("Escolher senha")
        escrever(0, SENHA)
        escrever(1, SENHA)
        tocar("Guardar senha")
        ver("Última cópia")
        Unit
    }
}

@RunWith(AndroidJUnit4::class)
class ConfereDados {
    @Test fun depoisDeAtualizar() = Robo().run {
        abrir()
        ver("Novidades da versão")
        ver("Arquivos conferidos")
        fotografar("10-depois-de-atualizar")
        tocar("Fechar")
        tocar("Ferramentas")
        tocar("Notas")
        ver(NOTA)
        voltar()
        tocar("Kit")
        tocar("Ajustes")
        ver("Última cópia")
        Unit
    }
}

/** Depois de desinstalar e instalar de novo: a pasta ficou, e a senha abre os dados. */
@RunWith(AndroidJUnit4::class)
class RestauraDados {
    @Test fun comASenha() = Robo().run {
        abrir()
        ver("Encontrei seus dados pessoais")
        escrever(0, SENHA)
        tocar("Abrir")
        fotografar("11-restaurar")
        tocar("Ferramentas")
        tocar("Notas")
        ver(NOTA)
        Unit
    }
}

/** Android 10 e 11 sempre pedem confirmação: a pessoa toca no app e depois no aviso do sistema. */
@RunWith(AndroidJUnit4::class)
class ConfirmaAtualizacao {
    @Test fun comUmToque() = Robo().run {
        abrir()
        tocar("Atualizar agora")
        val instalar = By.res("android:id/button1")
        assertTrue("o sistema não pediu a confirmação", aparelho.wait(Until.hasObject(instalar), 30_000))
        fotografar("12-confirmar")
        aparelho.findObject(instalar).click()
        aparelho.waitForIdle()
        Unit
    }
}
