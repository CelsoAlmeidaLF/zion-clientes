package com.systekna.zion.clientes.infrastructure

import com.systekna.zion.clientes.domain.RegistroErro
import com.systekna.zion.clientes.infrastructure.diagnostico.RegistroErrosArquivo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Registro de erros no disco (0.5.1): ordem, rotação (200 registros ou 1 MB), marcador de queda e fora de backup. */
class RegistroErrosArquivoTest {
    @get:Rule val pasta = TemporaryFolder()

    private var agora = 1_000L
    private fun registro(n: Int, tratado: Boolean = true, stack: String = "pilha") =
        RegistroErro("2026-12-02T10:00:00Z", "0.5.1", 8, "Fluxo $n", "x.Erro", "m$n", stack, tratado)

    private fun novo(dir: File = File(pasta.root, "diagnostico"), maxRegistros: Int = 200, maxBytes: Long = 1_000_000) =
        RegistroErrosArquivo(dir, relogioMs = { agora++ }, maxRegistros = maxRegistros, maxBytes = maxBytes)

    @Test fun lista_do_mais_recente_para_o_mais_antigo() {
        val r = novo()
        (1..3).forEach { r.registrar(registro(it)) }
        assertEquals(listOf("Fluxo 3", "Fluxo 2", "Fluxo 1"), r.listar().map { it.origem })
    }

    @Test fun limite_de_200_registros_derruba_os_mais_antigos() {
        val r = novo()
        (1..230).forEach { r.registrar(registro(it)) }
        val lista = r.listar()
        assertEquals(200, lista.size)
        assertEquals("Fluxo 230", lista.first().origem)
        assertEquals("Fluxo 31", lista.last().origem)
    }

    @Test fun limite_de_bytes_derruba_os_mais_antigos_mas_o_mais_recente_fica() {
        val r = novo(maxBytes = 5_000)
        (1..40).forEach { r.registrar(registro(it, stack = "x".repeat(1_000))) }
        val tamanho = File(pasta.root, "diagnostico").listFiles()!!.sumOf { it.length() }
        assertTrue("ocupa $tamanho", tamanho <= 5_000 + 1_100)
        assertEquals("Fluxo 40", r.listar().first().origem)
        assertTrue(r.listar().size < 40)
    }

    @Test fun registro_maior_que_o_limite_ainda_e_guardado() {
        val r = novo(maxBytes = 100)
        r.registrar(registro(1, stack = "x".repeat(5_000)))
        assertEquals(1, r.listar().size)
    }

    @Test fun queda_marca_pendente_e_tratado_nao() {
        val r = novo()
        r.registrar(registro(1, tratado = true))
        assertFalse(r.quedaPendente())
        r.registrar(registro(2, tratado = false))
        assertTrue(r.quedaPendente())
        r.marcarQuedaVista()
        assertFalse(r.quedaPendente())
        assertEquals(2, r.listar().size) // ver o aviso não apaga o registro
    }

    @Test fun apagar_tudo_limpa_registros_e_marcador() {
        val r = novo()
        r.registrar(registro(1, tratado = false))
        r.apagarTudo()
        assertTrue(r.listar().isEmpty())
        assertFalse(r.quedaPendente())
        r.registrar(registro(2)) // continua funcionando depois
        assertEquals(1, r.listar().size)
    }

    @Test fun arquivo_corrompido_e_ignorado_e_nao_derruba_a_listagem() {
        val r = novo()
        r.registrar(registro(1))
        File(pasta.root, "diagnostico/0000000000999-0000.err").writeText("isto nao e um registro")
        File(pasta.root, "diagnostico/outro.txt").writeText("ignorado")
        assertEquals(listOf("Fluxo 1"), r.listar().map { it.origem })
    }

    @Test fun nenhuma_operacao_lanca_mesmo_com_o_diretorio_impossivel() {
        val arquivoNoLugar = pasta.newFile("diagnostico") // é um arquivo, não uma pasta
        val r = novo(dir = arquivoNoLugar)
        r.registrar(registro(1))
        assertTrue(r.listar().isEmpty())
        r.apagarTudo(); r.marcarQuedaVista()
        assertFalse(r.quedaPendente())
    }

    @Test fun o_registro_nao_guarda_nada_alem_do_que_foi_entregue() {
        // O filtro de privacidade é feito ANTES (ReportarErro); o arquivo só tem os campos do RegistroErro.
        val r = novo()
        r.registrar(registro(1))
        val conteudo = File(pasta.root, "diagnostico").listFiles()!!.single { it.name.endsWith(".err") }.readText()
        assertEquals(setOf("quando", "versao", "codigo", "origem", "tipo", "mensagem", "stack", "tratado"), conteudo.lines().map { it.substringBefore('=') }.toSet())
    }
}

/** O registro mora em filesDir/diagnostico: fora do Room e do backup do sistema; a exportação só toca em clientes. */
class RegistroErrosForaDeBackupTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val regras = File("src/main/res/xml/data_extraction_rules.xml").readText()

    @Test fun backup_do_sistema_desligado_e_arquivos_do_app_excluidos() {
        assertTrue(manifest.contains("""android:allowBackup="false""""))
        assertTrue(manifest.contains("""android:fullBackupContent="false""""))
        // Android 12+: tanto a nuvem quanto a transferência entre aparelhos excluem os arquivos internos (onde fica o registro).
        assertEquals(2, Regex("""<exclude domain="file" path="\." />""").findAll(regras).count())
    }

    @Test fun exportacao_de_clientes_nao_le_o_registro_de_erros() {
        val exportacao = File("src/main/java/com/systekna/zion/clientes/domain/ExportacaoClientes.kt").readText() +
            File("src/main/java/com/systekna/zion/clientes/application/ExportarClientes.kt").readText()
        for (termo in listOf("RegistroErro", "diagnostico", "ReportarErro")) assertFalse(termo, exportacao.contains(termo))
    }

    @Test fun diretorio_do_registro_e_interno_do_app() {
        val app = File("src/main/java/com/systekna/zion/clientes/ZionClientesApp.kt").readText()
        assertTrue(app.contains("File(filesDir, RegistroErrosArquivo.NOME_DIRETORIO)"))
    }

    @Test fun app_continua_sem_permissao_de_internet() {
        assertFalse(manifest.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "").contains("android.permission.INTERNET"))
    }

    @Test fun tela_de_erros_so_existe_dentro_do_ramo_destrancado_do_navhost() {
        val main = File("src/main/java/com/systekna/zion/clientes/ui/MainActivity.kt").readText()
        val iNav = main.indexOf("NavHost(nav, startDestination")
        val iErros = main.indexOf("\"erros?ultimo={ultimo}\"")
        val iTrancado = main.indexOf("trancado -> TelaDesbloqueio")
        assertTrue(iTrancado in 0 until iNav)
        assertTrue("rota erros dentro do NavHost", iErros > iNav)
        assertTrue("a tela é criada dentro da rota", main.indexOf("ErrosScreen(vm", iErros) > iErros)
    }
}
