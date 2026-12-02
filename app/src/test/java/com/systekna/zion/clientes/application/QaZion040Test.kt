package com.systekna.zion.clientes.application

import androidx.lifecycle.SavedStateHandle
import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.DadosContato
import com.systekna.zion.clientes.infrastructure.db.ClienteDao
import com.systekna.zion.clientes.infrastructure.db.ClienteEntity
import com.systekna.zion.clientes.seguranca.RepoBloqueioFalso
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.TempoBloqueio
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * QA (Thiago), ZION Clientes 0.4.0: o que a suíte de entrega não amarrava. Bloqueio x fila com o EnvioViewModel REAL,
 * exclusão em lote (fatiamento do DAO, cliente aberto na fila), dados do contato e guardas de código-fonte.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QaZion040Test {
    private val repo = RepoFalso()
    private val modelos = ModeloRepoFalso()

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun semear(vararg ids: String) {
        repo.dados.value = ids.mapIndexed { i, id -> Cliente.novo("Nome $id", "1191234%04d".format(i), id = id) }
    }
    private fun envio(estado: SavedStateHandle, abridor: AbridorFalso) =
        EnvioViewModel(estado, ListarModelos(modelos), repo, AbrirMensagem(repo, abridor) { LocalDate.of(2026, 12, 2) })

    // ---------- bloqueio x fila (EnvioViewModel real + portão real)
    private fun portao(): com.systekna.zion.clientes.application.BloqueioGatePadrao =
        BloqueioGatePadrao(RepoBloqueioFalso(EstadoBloqueio(ativo = true, temPin = true, tempoBloqueio = TempoBloqueio.APOS_1_MINUTO)))

    @Test fun fila_de_20_no_whatsapp_a_45s_cada_nunca_tranca_e_abre_um_por_toque() {
        val ids = (1..20).map { "c$it" }
        repo.dados.value = ids.mapIndexed { i, id -> Cliente.novo("Nome $id", "1191234%04d".format(i), id = id) }
        val abridor = AbridorFalso(); val v = envio(SavedStateHandle(), abridor); val g = portao()
        var agora = 0L
        g.aoIniciar(agora)                                    // abertura a frio
        g.desbloquear()
        v.iniciarFila(ids, "Oi") {}
        repeat(19) {
            g.aoParar(agora); agora += 45_000; g.aoIniciar(agora)   // ida ao WhatsApp e volta
            assertFalse("trancou no envio ${it + 1}", g.bloqueado.value)
            v.proximo()
        }
        assertEquals(20, abridor.urls.size)
        assertEquals(19, v.fila.value!!.indice)
    }

    @Test fun trancar_no_meio_nao_perde_a_fila_nem_reabre_o_whatsapp_e_continua_do_mesmo_ponto() {
        semear("a", "b", "c", "d")
        val estado = SavedStateHandle(); val abridor = AbridorFalso(); val g = portao()
        g.aoIniciar(0); g.desbloquear()
        var v = envio(estado, abridor)
        v.iniciarFila(listOf("a", "b", "c", "d"), "Oi") {}; v.proximo()      // em "b", aberto
        g.aoParar(10_000); g.aoIniciar(10_000 + 5 * 60_000)                  // 5 min fora, tranca
        assertTrue(g.bloqueado.value)
        assertEquals("b", v.fila.value!!.atualId)                            // portão não mexe na fila
        v = envio(estado, abridor)                                           // processo vivo, Activity recriada
        g.desbloquear()
        assertEquals("b", v.fila.value!!.atualId); assertTrue(v.fila.value!!.aberto)
        assertEquals(2, abridor.urls.size)                                   // nada reaberto sozinho
        v.proximo(); assertEquals("c", v.fila.value!!.atualId)
    }

    // ---------- exclusão em lote
    @Test fun lote_de_1203_clientes_no_repositorio_remove_todos_e_conta_certo() = runBlocking<Unit> {
        repo.dados.value = (1..1500).map { Cliente.novo("N$it", "119%08d".format(it), id = "id$it") }
        val n = ExcluirClientes(repo)((1..1203).map { "id$it" })
        assertEquals(1203, n); assertEquals(297, repo.dados.value.size)
    }

    /** DAO sem Room: mede o fatiamento real de [ClienteDao.excluirVarios] (a atomicidade é do @Transaction, ver teste de fonte). */
    private class DaoMedidor(val falharNoBloco: Int? = null) : ClienteDao() {
        val blocos = mutableListOf<List<String>>()
        override suspend fun excluirLote(ids: List<String>): Int {
            blocos += ids
            if (falharNoBloco == blocos.size) throw IllegalStateException("SQLITE_FULL")
            return ids.size
        }
        override fun observarTodos(): Flow<List<ClienteEntity>> = emptyFlow()
        override suspend fun buscarPorId(id: String): ClienteEntity? = null
        override suspend fun buscarPorChave(chave: String): ClienteEntity? = null
        override suspend fun chaves(): List<String> = emptyList()
        override suspend fun inserir(c: ClienteEntity) {}
        override suspend fun atualizar(c: ClienteEntity) {}
        override suspend fun registrarUltimaMensagem(id: String, data: String) {}
        override suspend fun excluir(id: String) {}
    }

    @Test fun dao_fatia_1203_ids_em_blocos_de_no_maximo_500_sem_perder_nem_repetir_id() = runBlocking<Unit> {
        val ids = (1..1203).map { "id$it" }
        val dao = DaoMedidor()
        assertEquals(1203, dao.excluirVarios(ids))
        assertEquals(listOf(500, 500, 203), dao.blocos.map { it.size })
        assertEquals(ids, dao.blocos.flatten())
        assertTrue("limite de variaveis do SQLite antigo e 999", dao.blocos.all { it.size <= 999 })
    }

    @Test fun dao_com_exatamente_500_e_501_e_zero_ids() = runBlocking<Unit> {
        assertEquals(listOf(500), DaoMedidor().also { it.excluirVarios((1..500).map { n -> "i$n" }) }.blocos.map { it.size })
        assertEquals(listOf(500, 1), DaoMedidor().also { it.excluirVarios((1..501).map { n -> "i$n" }) }.blocos.map { it.size })
        assertEquals(0, DaoMedidor().also { assertEquals(0, it.excluirVarios(emptyList())) }.blocos.size)
    }

    @Test fun falha_no_segundo_bloco_propaga_a_excecao_para_o_room_desfazer_a_transacao() {
        val dao = DaoMedidor(falharNoBloco = 2)
        val erro = runCatching { runBlocking { dao.excluirVarios((1..1203).map { "id$it" }) } }.exceptionOrNull()
        assertTrue("a falha nao pode ser engolida: sem excecao o Room nao reverte", erro is IllegalStateException)
        assertEquals(2, dao.blocos.size)                      // parou: nao tentou o 3o bloco
    }

    @Test fun excluir_varios_e_transacional_e_o_repositorio_remove_repetidos() {
        val dao = File("src/main/java/com/systekna/zion/clientes/infrastructure/db/ClienteDao.kt").readText()
        assertTrue(Regex("""@Transaction\s+open suspend fun excluirVarios""").containsMatchIn(dao))
        assertTrue(Regex("""TAMANHO_LOTE = (\d+)""").find(dao)!!.groupValues[1].toInt() in 1..999)
        assertTrue(File("src/main/java/com/systekna/zion/clientes/infrastructure/db/RoomClienteRepository.kt").readText().contains("ids.distinct()"))
    }

    @Test fun excluir_em_lote_o_cliente_que_esta_aberto_na_fila_segue_para_o_proximo_vivo() = runBlocking<Unit> {
        semear("a", "b", "c", "d")
        val abridor = AbridorFalso(); val v = envio(SavedStateHandle(), abridor)
        v.iniciarFila(listOf("a", "b", "c", "d"), "Oi") {}    // "a" aberto, aguardando o toque
        ExcluirClientes(repo)(listOf("a", "b"))               // apaga o atual e o seguinte
        v.proximo()
        assertEquals("c", v.fila.value!!.atualId)
        assertEquals(2, abridor.urls.size)                    // abriu so o "a" (antes) e o "c"; nunca o "b"
        assertFalse(abridor.urls.any { it.contains("Nome%20b") })
    }

    @Test fun excluir_em_lote_todos_da_fila_inclusive_o_atual_encerra_sem_abrir_mais() = runBlocking<Unit> {
        semear("a", "b", "c")
        val abridor = AbridorFalso(); val v = envio(SavedStateHandle(), abridor)
        v.iniciarFila(listOf("a", "b", "c"), "Oi") {}
        ExcluirClientes(repo)(listOf("a", "b", "c"))
        v.proximo()
        assertEquals(1, abridor.urls.size); assertTrue(v.fila.value!!.encerrada)
    }

    // ---------- dados do contato
    private fun cli(nome: String, cel: String, a: Aniversario?) = Cliente.novo(nome, cel, a)

    @Test fun nome_com_acento_cedilha_e_trema_vai_intacto_e_so_aparado() {
        val d = DadosContato.de(cli("  Ângela Conceição Müller-São João  ", "11912345678", null))
        assertEquals("Ângela Conceição Müller-São João", d.nome)
    }

    @Test fun celular_em_qualquer_entrada_vira_mais_55_com_mascara_e_nunca_55_duplicado() {
        for (entrada in listOf("11912345678", "(11) 91234-5678", "+55 11 91234-5678", "5511912345678", "0055 11 91234 5678"))
            assertEquals(entrada, "+55 (11) 91234-5678", DadosContato.de(cli("A", entrada, null)).celular)
        assertEquals("+55 (11) 1234-5678", DadosContato.de(cli("A", "1112345678", null)).celular)
    }

    @Test fun aniversario_com_e_sem_ano_inclusive_29_de_fevereiro_e_zeros_a_esquerda() {
        assertEquals("1985-01-05", DadosContato.de(cli("A", "11912345678", Aniversario(5, 1, 1985))).aniversario)
        assertEquals("--01-05", DadosContato.de(cli("A", "11912345678", Aniversario(5, 1))).aniversario)
        assertEquals("--02-29", DadosContato.de(cli("A", "11912345678", Aniversario(29, 2))).aniversario)
        assertEquals("2000-02-29", DadosContato.de(cli("A", "11912345678", Aniversario(29, 2, 2000))).aniversario)
        assertEquals(null, DadosContato.de(cli("A", "11912345678", null)).aniversario)
    }

    // ---------- guardas de fonte
    private fun fonte(caminho: String) = File("src/main/java/com/systekna/zion/clientes/$caminho").readText()

    @Test fun preferencia_do_whatsapp_so_e_lida_e_gravada_num_lugar() {
        val todos = File("src/main/java/com/systekna/zion/clientes").walkTopDown().filter { it.extension == "kt" }.toList()
        val comChave = todos.filter { it.readText().contains("whatsapp_preferido") }.map { it.name }
        assertEquals(listOf("PreferenciaWhatsAppAndroid.kt"), comChave)
        val comPrefs = todos.filter { it.readText().contains("zion-clientes-prefs") }.map { it.name }
        assertEquals(listOf("PreferenciaWhatsAppAndroid.kt"), comPrefs)
        val config = fonte("ui/configuracoes/ConfiguracoesScreen.kt")
        assertFalse(config.contains("SharedPreferences") || config.contains("getSharedPreferences"))
        assertTrue(config.contains("perguntarDeNovo") && config.contains("trocarWhatsApp"))
    }

    @Test fun tempo_do_bloqueio_nao_usa_relogio_de_parede_em_lugar_nenhum() {
        val arquivos = listOf("application/Bloqueio.kt", "domain/Seguranca.kt", "ui/seguranca/BloqueioViewModel.kt", "infrastructure/seguranca/TentativasPreferencias.kt", "ui/MainActivity.kt")
        for (a in arquivos) {
            val f = fonte(a)
            for (proibido in listOf("currentTimeMillis", "Instant.now", "LocalDateTime", "LocalDate.now", "Date()", "Calendar"))
                assertFalse("$a usa $proibido", f.contains(proibido))
        }
        assertEquals(2, Regex("""SystemClock\.elapsedRealtime\(\)""").findAll(fonte("ui/MainActivity.kt")).count())
        assertTrue(fonte("infrastructure/seguranca/TentativasPreferencias.kt").contains("SystemClock.elapsedRealtime()"))
    }

    @Test fun barra_da_lista_nao_tem_importar_nem_modelos_so_no_estado_vazio() {
        val l = fonte("ui/lista/ListaScreen.kt")
        assertFalse(l.contains("onModelos") || l.contains("ic_file_text") || l.contains("Modelos de mensagem"))
        val barra = l.substring(l.indexOf("ic_list_checks"), l.indexOf("ic_settings"))
        assertFalse("a barra da lista nao pode ter Importar", barra.contains("onImportar") || barra.contains("ic_download") || barra.contains("Importar"))
        assertEquals(1, Regex("""R\.drawable\.ic_settings""").findAll(l).count())
        assertEquals(1, Regex("""BotaoAcao\("Importar contatos"""").findAll(l).count())
    }

    @Test fun esquema_do_room_continua_na_versao_3_sem_4_json_e_entidades_intactas() {
        val db = fonte("infrastructure/db/AppDatabase.kt")
        assertTrue(db.contains("version = 3"))
        assertFalse(File("schemas/com.systekna.zion.clientes.infrastructure.db.AppDatabase/4.json").exists())
        assertTrue(db.contains("MIGRATION_1_2") && db.contains("MIGRATION_2_3"))
    }
}
