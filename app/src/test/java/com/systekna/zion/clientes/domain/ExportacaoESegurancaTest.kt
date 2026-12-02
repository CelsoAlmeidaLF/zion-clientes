package com.systekna.zion.clientes.domain

import com.systekna.zion.clientes.application.BloqueioGatePadrao
import com.systekna.zion.clientes.application.ExportarClientes
import com.systekna.zion.clientes.application.GerenciarBloqueio
import com.systekna.zion.clientes.application.ImportarBackupClientes
import com.systekna.zion.clientes.infrastructure.seguranca.TentativasPreferencias
import com.systekna.zion.clientes.infrastructure.seguranca.VerificadorPin
import com.systekna.zion.clientes.seguranca.ApagadorFalso
import com.systekna.zion.clientes.seguranca.BiometriaFalsa
import com.systekna.zion.clientes.seguranca.PrefsMemoria
import com.systekna.zion.clientes.seguranca.RelogioFalso
import com.systekna.zion.clientes.seguranca.RepoBloqueioFalso
import com.systekna.zion.clientes.seguranca.SeladorFalso
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.util.zip.ZipInputStream

/**
 * Testes da v0.5.0: exportação (CSV, JSON, Excel .xlsx), restauração de backup local e
 * regressões das vulnerabilidades corrigidas (SEC-01 a SEC-08, incluindo CWE-1236).
 */
class ExportacaoESegurancaTest {

    private class RepoMemoria(iniciais: List<Cliente> = emptyList()) : ClienteRepository {
        val itens = iniciais.toMutableList()
        private val fluxo = MutableStateFlow(itens.toList())
        override fun observarTodos(): Flow<List<Cliente>> = fluxo
        override suspend fun buscarPorId(id: String) = itens.firstOrNull { it.id == id }
        override suspend fun buscarPorChave(chave: String) = itens.firstOrNull { it.chaveCelular == chave }
        override suspend fun chavesExistentes() = itens.map { it.chaveCelular }.toSet()
        override suspend fun inserir(cliente: Cliente) { itens.add(cliente); fluxo.value = itens.toList() }
        override suspend fun atualizar(cliente: Cliente) {
            val i = itens.indexOfFirst { it.id == cliente.id }
            if (i >= 0) { itens[i] = cliente; fluxo.value = itens.toList() }
        }
        override suspend fun excluir(id: String) { itens.removeAll { it.id == id }; fluxo.value = itens.toList() }
        override suspend fun excluirVarios(ids: Collection<String>): Int {
            val antes = itens.size; itens.removeAll { it.id in ids }; fluxo.value = itens.toList(); return antes - itens.size
        }
        override suspend fun registrarUltimaMensagem(id: String, dataIso: String) = Unit
    }

    private val agora = Instant.parse("2026-12-02T15:00:00Z")
    private val hoje = LocalDate.of(2026, 12, 2)

    private val amostra = listOf(
        Cliente("id-1", "Ana Paula; \"VIP\"", "11987654321", Aniversario(15, 8, 1992), "2026-12-01T10:00:00Z", "2026-12-01T10:00:00Z", "2026-12-01"),
        Cliente("id-2", "=HYPERLINK(\"http://evil\",\"Clique\")", "11912345678", Aniversario(2, 12, null), "2026-12-02T11:00:00Z", "2026-12-02T11:00:00Z", null),
        Cliente("id-3", "  +cmd|' /C calc'!A0", "21999998888", null, "2026-12-02T12:00:00Z", "2026-12-02T12:00:00Z", null),
    )

    @Test fun csv_tem_bom_utf8_neutraliza_formula_injection_cwe_1236_e_escapa_ponto_e_virgula() {
        val bytes = ExportadorClientes.paraCsv(amostra)
        val texto = String(bytes, StandardCharsets.UTF_8)
        assertTrue("deve começar com BOM UTF-8 para Excel PT-BR", texto.startsWith("\uFEFF"))
        assertTrue(texto.contains("\"Ana Paula; \"\"VIP\"\"\""))
        assertTrue("formula iniciada com = deve receber apóstrofo", texto.contains("\"'=HYPERLINK"))
        assertTrue("formula com espaços antes de + deve receber apóstrofo", texto.contains("'  +cmd|"))
        assertEquals("'=1+1", ExportadorClientes.neutralizarFormula("=1+1"))
        assertEquals("'+5511", ExportadorClientes.neutralizarFormula("+5511"))
        assertEquals("'-10", ExportadorClientes.neutralizarFormula("-10"))
        assertEquals("'@SUM(A1)", ExportadorClientes.neutralizarFormula("@SUM(A1)"))
        assertEquals("Maria", ExportadorClientes.neutralizarFormula("Maria"))
    }

    @Test fun xlsx_gera_zip_ooxml_valido_com_xml_escapado_e_protecao_contra_formulas() {
        val bytes = ExportadorClientes.paraXlsx(amostra)
        val entradas = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                entradas[e.name] = String(zip.readBytes(), StandardCharsets.UTF_8)
                zip.closeEntry()
            }
        }
        assertTrue("[Content_Types].xml" in entradas)
        assertTrue("_rels/.rels" in entradas)
        assertTrue("xl/workbook.xml" in entradas)
        assertTrue("xl/_rels/workbook.xml.rels" in entradas)
        val sheet = entradas["xl/worksheets/sheet1.xml"]!!
        assertTrue(sheet.contains("Ana Paula; &quot;VIP&quot;"))
        assertTrue(sheet.contains("&apos;=HYPERLINK(&quot;http://evil&quot;,&quot;Clique&quot;)"))
        assertTrue(sheet.contains("--12-02"))
    }

    @Test fun json_roundtrip_exporta_e_restaura_sem_duplicar_preservando_aniversario_e_ultima_mensagem() = runTest {
        val origem = RepoMemoria(amostra.take(2))
        val exportado = ExportarClientes(origem, { agora }, { hoje })(FormatoExportacao.JSON)
        assertEquals("zion-clientes-2026-12-02.json", exportado.nomeSugerido)
        assertEquals(2, exportado.totalClientes)

        // Destino já tem o 1º cliente (deduplicação deve contar como já existia)
        val destino = RepoMemoria(listOf(amostra[0]))
        val resumo = ImportarBackupClientes(destino, { agora })(String(exportado.bytes, StandardCharsets.UTF_8))
        assertEquals(ResumoImportacaoBackup(importados = 1, jaExistiam = 1, ignorados = 0), resumo)
        assertEquals(2, destino.itens.size)
        val restaurado = destino.itens[1]
        assertEquals(Aniversario(2, 12, null), restaurado.aniversario)
    }

    @Test fun csv_roundtrip_restaura_e_remove_escape_de_formula_com_seguranca() = runTest {
        val csv = String(ExportadorClientes.paraCsv(listOf(amostra[0], amostra[1])), StandardCharsets.UTF_8)
        val destino = RepoMemoria()
        val resumo = ImportarBackupClientes(destino, { agora })(csv)
        assertEquals(2, resumo.importados)
        assertEquals("Ana Paula; \"VIP\"", destino.itens[0].nome)
        assertEquals("2026-12-01", destino.itens[0].ultimaMensagem)
        assertEquals("=HYPERLINK(\"http://evil\",\"Clique\")", destino.itens[1].nome)
    }

    @Test fun backup_json_corrompido_ou_vazio_nunca_lanca_excecao() = runTest {
        val destino = RepoMemoria()
        val caso = ImportarBackupClientes(destino, { agora })
        assertEquals(ResumoImportacaoBackup(0, 0, 0), caso(""))
        assertEquals(ResumoImportacaoBackup(0, 0, 0), caso("{invalido"))
        assertEquals(ResumoImportacaoBackup(0, 0, 0), caso("[[[[[[[[[[[[[[[[[[[[[[[["))
    }

    // --- Regressões de segurança (SEC-01 a SEC-08)
    @Test fun sec01_sec02_sec03_sec04_sec05_sec07_sec08_hardening_presente_no_codigo() {
        val base = "src/main/java/com/systekna/zion/clientes"
        val bloco = File("$base/ui/seguranca/BlocoBloqueio.kt").readText()
        val inicial = File("$base/ui/seguranca/TelaConfigurarPinInicial.kt").readText()
        val desbloqueio = File("$base/ui/seguranca/TelaDesbloqueio.kt").readText()
        val arquivosImg = File("$base/infrastructure/arquivos/ArquivosImagemAndroid.kt").readText()
        val arquivosExp = File("$base/infrastructure/arquivos/ArquivosExportacaoAndroid.kt").readText()
        val whats = File("$base/infrastructure/whatsapp/AbridorWhatsAppAndroid.kt").readText()
        val dataRules = File("src/main/res/xml/data_extraction_rules.xml").readText()

        // SEC-01: FLAG_SECURE nos diálogos de PIN e no onboarding inicial
        assertTrue(bloco.contains("SecureFlagPolicy.SecureOn"))
        assertTrue(inicial.contains("FLAG_SECURE"))
        // SEC-02: biometria bloqueada durante espera
        assertTrue(desbloqueio.contains("espera > 0") && desbloqueio.contains("espera <= 0"))
        // SEC-03 & SEC-05: validação estrita de diretório e anti image-bomb
        assertTrue(arquivosImg.contains("MAX_DIMENSAO_ORIGEM"))
        assertTrue(arquivosImg.contains("dentroDe(pastaCompartilhar, alvo)"))
        assertTrue(arquivosImg.contains("dentroDe(pastaCompartilhar, f) || dentroDe(pastaModelos, f)"))
        // SEC-04: validação de esquema https://wa.me/ e diretório FileProvider
        assertTrue(whats.contains("url.startsWith(\"https://wa.me/\")"))
        assertTrue(whats.contains("arquivo.parentFile != pastaPermitida"))
        // SEC-06: SAF somente content:// e limite de leitura
        assertTrue(arquivosExp.contains("uri.startsWith(\"content://\")"))
        assertTrue(arquivosExp.contains("total > maxBytes"))
        // SEC-07: limpeza de estado temporário do PIN no onDispose
        assertTrue(desbloqueio.contains("DisposableEffect") && inicial.contains("DisposableEffect") && bloco.contains("DisposableEffect"))
        // SEC-08: exclusão explícita path="." em todos os domínios de extração
        assertTrue(dataRules.contains("domain=\"sharedpref\" path=\".\"") && dataRules.contains("domain=\"database\" path=\".\""))
    }

    @Test fun sec02_biometria_recusada_durante_espera_crescente_de_pin() {
        val repo = RepoBloqueioFalso()
        val relogio = RelogioFalso()
        val g = GerenciarBloqueio(
            repo,
            VerificadorPin(PrefsMemoria(), SeladorFalso(), iteracoes = 1_000),
            TentativasPreferencias(PrefsMemoria()),
            relogio,
            BloqueioGatePadrao(repo),
            BiometriaFalsa(),
            ApagadorFalso(),
        )
        g.ativar("482915".toCharArray(), "482915".toCharArray())
        g.prepararBiometria(); g.confirmarBiometria()
        repeat(5) { g.desbloquearComPin("111222".toCharArray()) }
        assertTrue(g.esperaRestanteMs() > 0)
        assertFalse("biometria não pode furar a espera de força bruta", g.desbloquearComBiometria())
        relogio.avancar(30_000)
        assertTrue("após a espera acabar, biometria volta a funcionar", g.desbloquearComBiometria())
    }
}
