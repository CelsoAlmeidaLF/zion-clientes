package com.systekna.zion.clientes.infrastructure

import android.app.Application
import android.content.ContentResolver
import com.systekna.zion.clientes.infrastructure.arquivos.ArquivosImagemAndroid
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Application de teste: só cacheDir e filesDir apontam para uma árvore temporária (isReturnDefaultValues cobre o resto). */
private class AppFalsa(private val cache: File, private val files: File, private val resolver: ContentResolver? = null) : Application() {
    override fun getCacheDir(): File = cache
    override fun getFilesDir(): File = files
    override fun getContentResolver(): ContentResolver? = resolver
}

/** ContentResolver inerte: com isReturnDefaultValues, getType e openInputStream (finais) devolvem null, como um seletor sem a URI. */
private class ResolverInerte : ContentResolver(null)

/**
 * QA (Thiago): o adaptador REAL de arquivos (ArquivosImagemAndroid) contra um sistema de arquivos de verdade,
 * sem Android. Cobre path traversal, symlink, pasta irmã com prefixo igual, apagar fora de modelos/ e limites
 * do cache. Decodificação de bitmap (EXIF, PNG transparente, corrompida, enorme) NÃO roda na JVM: fica no roteiro de aparelho.
 */
class QaArquivosImagemAndroidTest {
    private lateinit var raiz: File
    private lateinit var cache: File
    private lateinit var files: File
    private lateinit var arq: ArquivosImagemAndroid
    private val compartilhar get() = File(cache, "compartilhar")
    private val modelos get() = File(files, "modelos")

    @Before fun montar() {
        raiz = Files.createTempDirectory("zion-qa").toFile()
        cache = File(raiz, "cache").apply { mkdirs() }
        files = File(raiz, "files").apply { mkdirs() }
        File(raiz, "databases").mkdirs()
        arq = ArquivosImagemAndroid(AppFalsa(cache, files))
        modelos.mkdirs(); compartilhar.mkdirs()
    }

    @After fun limpar() { raiz.deleteRecursively() }

    private fun arquivo(pasta: File, nome: String, conteudo: String = "dados"): File =
        File(pasta, nome).apply { parentFile.mkdirs(); writeText(conteudo) }

    // ---------- apagarImagemModelo: só dentro de filesDir/modelos ----------

    @Test fun apaga_imagem_dentro_de_modelos() {
        val f = arquivo(modelos, "m1.jpg")
        arq.apagarImagemModelo(f.path)
        assertFalse(f.exists())
    }

    @Test fun nao_apaga_arquivo_fora_de_modelos() {
        val fora = arquivo(files, "importante.txt")
        val banco = arquivo(File(raiz, "databases"), "zion-clientes.db")
        arq.apagarImagemModelo(fora.path)
        arq.apagarImagemModelo(banco.path)
        assertTrue(fora.exists()); assertTrue(banco.exists())
    }

    @Test fun nao_apaga_com_path_traversal_saindo_de_modelos() {
        val banco = arquivo(File(raiz, "databases"), "zion-clientes.db")
        arq.apagarImagemModelo(modelos.path + "/../../databases/zion-clientes.db")
        val irmao = arquivo(files, "importante.txt")
        arq.apagarImagemModelo(modelos.path + "/../importante.txt")
        assertTrue(banco.exists()); assertTrue(irmao.exists())
    }

    @Test fun nao_apaga_imagem_do_cache_de_compartilhar_pela_porta_de_modelos() {
        val c = arquivo(compartilhar, "x.jpg")
        arq.apagarImagemModelo(c.path)
        assertTrue(c.exists())
    }

    @Test fun nao_apaga_pasta_irma_com_prefixo_parecido_nem_subpasta() {
        val irma = arquivo(File(files, "modelos-evil"), "a.jpg")
        val sub = arquivo(File(modelos, "sub"), "a.jpg")
        arq.apagarImagemModelo(irma.path); arq.apagarImagemModelo(sub.path)
        assertTrue(irma.exists()); assertTrue(sub.exists())
    }

    @Test fun nao_apaga_a_propria_pasta_nem_diretorio() {
        arq.apagarImagemModelo(modelos.path)
        arq.apagarImagemModelo(files.path)
        assertTrue(modelos.isDirectory); assertTrue(files.isDirectory)
    }

    @Test fun symlink_em_modelos_apontando_para_fora_nao_apaga_o_alvo() {
        val alvo = arquivo(File(raiz, "databases"), "segredo.db")
        val link = File(modelos, "link.jpg")
        val ok = runCatching { Files.createSymbolicLink(link.toPath(), alvo.toPath()) }.isSuccess
        assumeTrue("sistema sem symlink", ok)
        arq.apagarImagemModelo(link.path)
        assertTrue("o alvo do symlink não pode ser apagado", alvo.exists())
    }

    @Test fun caminho_vazio_ou_inexistente_nao_lanca() {
        arq.apagarImagemModelo("")
        arq.apagarImagemModelo(modelos.path + "/nao-existe.jpg")
        arq.apagarImagemModelo("\u0000ruim")
    }

    // ---------- copiarParaCompartilhar: só aceita content:// ou as duas pastas do app ----------

    @Test fun copia_de_modelo_gera_arquivo_novo_no_cache_e_preserva_o_original() = runBlocking<Unit> {
        val m = arquivo(modelos, "m1.jpg", "foto")
        val copia = File(arq.copiarParaCompartilhar(m.path)!!)
        assertEquals(compartilhar.canonicalFile, copia.canonicalFile.parentFile)
        assertEquals("foto", copia.readText())
        assertTrue(m.exists())
        assertNotEquals(m.canonicalPath, copia.canonicalPath)
    }

    @Test fun ja_no_cache_reaproveita_o_mesmo_arquivo_sem_duplicar() = runBlocking<Unit> {
        val c = arquivo(compartilhar, "fila.jpg", "foto")
        assertEquals(c.path, arq.copiarParaCompartilhar(c.path))
        assertEquals(1, compartilhar.listFiles()!!.size)
    }

    @Test fun recusa_origem_fora_das_pastas_do_app_e_nao_deixa_lixo() = runBlocking<Unit> {
        val banco = arquivo(File(raiz, "databases"), "zion-clientes.db", "SQLite format 3")
        val prefs = arquivo(File(files, "datastore"), "x.preferences", "pref")
        assertNull(arq.copiarParaCompartilhar(banco.path))
        assertNull(arq.copiarParaCompartilhar(prefs.path))
        assertNull(arq.copiarParaCompartilhar(modelos.path + "/../../databases/zion-clientes.db"))
        assertNull(arq.copiarParaCompartilhar(compartilhar.path + "/../../databases/zion-clientes.db"))
        assertEquals(0, compartilhar.listFiles()!!.size)
    }

    @Test fun recusa_file_scheme_e_uri_estranha() = runBlocking<Unit> {
        arquivo(files, "x.jpg")
        assertNull(arq.copiarParaCompartilhar("file://" + files.path + "/x.jpg"))
        assertNull(arq.copiarParaCompartilhar("http://exemplo.com/a.jpg"))
        assertNull(arq.copiarParaCompartilhar("javascript:alert(1)"))
        assertNull(arq.copiarParaCompartilhar(""))
        assertNull(arq.copiarParaCompartilhar("   "))
        assertEquals(0, compartilhar.listFiles()!!.size)
    }

    @Test fun content_uri_sem_fluxo_devolve_null_sem_arquivo_orfao() = runBlocking<Unit> {
        // JVM: openInputStream devolve null (URI revogada/inexistente na vida real). SecurityException e FileNotFound
        // reais dependem do aparelho (o código as absorve com catch Exception, ver roteiro).
        val a = ArquivosImagemAndroid(AppFalsa(cache, files, ResolverInerte()))
        assertNull(a.copiarParaCompartilhar("content://media/picker/0/x/2"))
        assertNull(a.importarParaModelo("m1", "content://media/picker/0/x/2"))
        assertEquals(0, compartilhar.listFiles()!!.size); assertEquals(0, modelos.listFiles()!!.size)
    }

    @Test fun origem_vazia_nao_vira_arquivo_de_zero_bytes() = runBlocking<Unit> {
        val vazio = arquivo(modelos, "vazio.jpg", "")
        assertNull(arq.copiarParaCompartilhar(vazio.path))
        assertEquals(0, compartilhar.listFiles()!!.size)
    }

    @Test fun symlink_em_modelos_para_fora_nao_e_copiado() = runBlocking<Unit> {
        val alvo = arquivo(File(raiz, "databases"), "segredo.db", "segredo")
        val link = File(modelos, "link.jpg")
        assumeTrue(runCatching { Files.createSymbolicLink(link.toPath(), alvo.toPath()) }.isSuccess)
        assertNull(arq.copiarParaCompartilhar(link.path))
        assertEquals(0, compartilhar.listFiles()!!.size)
    }

    @Test fun cada_copia_tem_nome_proprio_sem_colidir() = runBlocking<Unit> {
        val m = arquivo(modelos, "m1.jpg", "foto")
        val a = arq.copiarParaCompartilhar(m.path)!!; val b = arq.copiarParaCompartilhar(m.path)!!
        assertNotEquals(a, b)
    }

    // ---------- importarParaModelo: recusa origem fora das pastas antes de decodificar ----------

    @Test fun importar_de_origem_fora_das_pastas_devolve_null_e_nao_cria_nada_em_modelos() = runBlocking<Unit> {
        val banco = arquivo(File(raiz, "databases"), "zion-clientes.db", "SQLite format 3")
        assertNull(arq.importarParaModelo("m1", banco.path))
        assertNull(arq.importarParaModelo("../../etc/x", modelos.path + "/../../databases/zion-clientes.db"))
        assertEquals(0, modelos.listFiles()!!.size)
    }

    @Test fun importar_arquivo_que_nao_e_imagem_devolve_null_sem_tmp_sobrando() = runBlocking<Unit> {
        // Na JVM o BitmapFactory é stub (largura 0): equivale a "arquivo corrompido / não decodificável".
        val lixo = arquivo(compartilhar, "lixo.jpg", "isto não é uma imagem")
        assertNull(arq.importarParaModelo("m1", lixo.path))
        assertEquals(emptyList<String>(), modelos.listFiles()!!.map { it.name })
        assertTrue(lixo.exists())
    }

    // ---------- cache de compartilhar ----------

    @Test fun apagar_compartilhar_ignora_nomes_com_separador_ou_ponto_ponto() {
        val fora = arquivo(cache, "fora.txt"); val c = arquivo(compartilhar, "a.jpg")
        arq.apagarCompartilhar("../fora.txt"); arq.apagarCompartilhar("..\\fora.txt"); arq.apagarCompartilhar("..")
        assertTrue(fora.exists()); assertTrue(c.exists()); assertTrue(cache.isDirectory)
        arq.apagarCompartilhar("a.jpg"); assertFalse(c.exists())
    }

    @Test fun apagar_compartilhar_com_nome_vazio_nao_quebra_a_pasta_para_o_proximo_uso() {
        arq.apagarCompartilhar("")
        assertNotNull(arq.listarCompartilhar())          // pasta é recriada sob demanda
        assertTrue(compartilhar.isDirectory)
    }

    @Test fun listar_compartilhar_ignora_subpastas_e_traz_data_de_modificacao() {
        val c = arquivo(compartilhar, "a.jpg"); c.setLastModified(1_700_000_000_000L)
        File(compartilhar, "subpasta").mkdirs()
        val l = arq.listarCompartilhar()
        assertEquals(listOf("a.jpg"), l.map { it.nome })
        assertEquals(1_700_000_000_000L, l[0].modificadoEm)
    }

    @Test fun existe_nao_confunde_pasta_com_arquivo() {
        assertFalse(arq.existe(modelos.path))
        assertTrue(arq.existe(arquivo(modelos, "m.jpg").path))
    }
}
