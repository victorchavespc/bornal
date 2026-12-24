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
        aparelho.findObjects(By.pkg(PACOTE).text("Apagar")).last().click()
        ver("Nenhuma nota ainda")
        voltar()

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

@RunWith(AndroidJUnit4::class)
class CriaDados {
    @Test fun notaESenha() = Robo().run {
        abrir()
        tocar("Notas")
        tocar("Nova nota")
        escrever(0, NOTA)
        tocar("Salvar")
        ver(NOTA)
        voltar()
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
        tocar("Notas")
        ver(NOTA)
        voltar()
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
