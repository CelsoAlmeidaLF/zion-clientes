package com.systekna.zion.clientes.application

import androidx.lifecycle.SavedStateHandle
import com.systekna.zion.clientes.domain.AppWhatsApp
import com.systekna.zion.clientes.domain.ArquivoCache
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.LimpezaCache
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.Redimensionamento
import com.systekna.zion.clientes.domain.ResultadoAbertura
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Repositório de modelos que pode falhar na gravação (simula banco recusando). */
private class ModeloRepoQueFalha : ModeloRepoFalsoBase() {
    var falharInserir = false
    var falharAtualizar = false
    override suspend fun inserir(modelo: ModeloMensagem) { if (falharInserir) error("banco recusou"); super.inserir(modelo) }
    override suspend fun atualizar(modelo: ModeloMensagem) { if (falharAtualizar) error("banco recusou"); super.atualizar(modelo) }
}

private open class ModeloRepoFalsoBase : com.systekna.zion.clientes.domain.ModeloRepository {
    val dados = kotlinx.coroutines.flow.MutableStateFlow<List<ModeloMensagem>>(emptyList())
    override fun observarTodos(): kotlinx.coroutines.flow.Flow<List<ModeloMensagem>> = dados
    override suspend fun buscarPorId(id: String) = dados.value.firstOrNull { it.id == id }
    override suspend fun inserir(modelo: ModeloMensagem) { dados.value = dados.value + modelo }
    override suspend fun atualizar(modelo: ModeloMensagem) { dados.value = dados.value.map { if (it.id == modelo.id) modelo else it } }
    override suspend fun excluir(id: String) { dados.value = dados.value.filterNot { it.id == id } }
}

/** QA (Thiago): bordas do modelo com imagem (persistência e consistência com o arquivo). */
class QaModeloImagemBordaTest {
    private val repo = ModeloRepoQueFalha()
    private val arquivos = ArquivosFalsos()
    private val t0 = Instant.parse("2026-12-02T10:00:00Z")
    private val salvar = SalvarModelo(repo, arquivos) { t0 }

    @Test fun banco_recusa_modelo_novo_com_imagem_nao_deixa_arquivo_orfao() = runBlocking<Unit> {
        repo.falharInserir = true
        try { salvar(null, "A", "b", AlteracaoImagem.Nova("/x")); fail("deveria propagar") } catch (e: IllegalStateException) { }
        assertTrue(arquivos.modelos.isEmpty())
        assertTrue(repo.dados.value.isEmpty())
    }

    @Test fun banco_recusa_remocao_de_imagem_o_arquivo_antigo_continua_porque_o_banco_ainda_aponta_para_ele() = runBlocking<Unit> {
        val m = (salvar(null, "A", "b", AlteracaoImagem.Nova("/x")) as ResultadoSalvarModelo.Sucesso).modelo
        repo.falharAtualizar = true
        try { salvar(m.id, "A", "b", AlteracaoImagem.Remover); fail("deveria propagar") } catch (e: IllegalStateException) { }
        assertEquals(m.imagem, repo.dados.value.single().imagem)
        assertTrue(m.imagem in arquivos.modelos)
    }

    @Test fun trocar_imagem_que_falha_ao_importar_preserva_modelo_e_arquivo_antigos() = runBlocking<Unit> {
        val m = (salvar(null, "A", "b", AlteracaoImagem.Nova("/x")) as ResultadoSalvarModelo.Sucesso).modelo
        arquivos.falharImportacao = true
        val r = salvar(m.id, "Novo título", "novo corpo", AlteracaoImagem.Nova("/corrompida")) as ResultadoSalvarModelo.Invalido
        assertNotNull(r.erroImagem)
        val atual = repo.dados.value.single()
        assertEquals("A", atual.titulo); assertEquals(m.imagem, atual.imagem)
        assertTrue(m.imagem in arquivos.modelos)
    }

    @Test fun excluir_modelo_inexistente_ou_sem_imagem_nao_lanca_nem_apaga_nada() = runBlocking<Unit> {
        arquivos.modelos += "/files/modelos/outro.jpg"
        ExcluirModelo(repo, arquivos)("nao-existe")
        assertEquals(setOf("/files/modelos/outro.jpg"), arquivos.modelos)
    }

    @Test fun validacao_reprovada_nao_importa_a_imagem() = runBlocking<Unit> {
        val r = salvar(null, "", "corpo", AlteracaoImagem.Nova("/x"))
        assertTrue(r is ResultadoSalvarModelo.Invalido)
        assertTrue(arquivos.modelos.isEmpty())
    }
}

/** QA (Thiago): a fila com imagem quando o mundo muda no meio (modelo excluído, cache limpo, WhatsApp instalado/desinstalado). */
@OptIn(ExperimentalCoroutinesApi::class)
class QaFilaImagemBordaTest {
    private val repo = RepoFalso()
    private val abridor = AbridorFalso()
    private val arquivos = ArquivosFalsos()
    private val modelos = ModeloRepoFalso()

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun vm(estado: SavedStateHandle = SavedStateHandle(), pref: PreferenciaFalsa = PreferenciaFalsa()) = EnvioViewModel(
        estado, ListarModelos(modelos), repo,
        AbrirMensagem(repo, abridor, arquivos, pref) { LocalDate.of(2026, 12, 2) },
        PrepararImagem(arquivos),
    )

    private fun semear(vararg ids: String) {
        repo.dados.value = ids.mapIndexed { i, id -> Cliente.novo("Nome $id", "1191234567$i", null, id = id) }
    }

    @Test fun modelo_excluido_no_meio_da_fila_nao_afeta_a_fila_que_usa_a_copia_em_cache() = runBlocking<Unit> {
        semear("a", "b", "c")
        val salvar = SalvarModelo(modelos, arquivos) { Instant.parse("2026-12-02T10:00:00Z") }
        val m = (salvar(null, "Cartão", "Oi", AlteracaoImagem.Nova("/x")) as ResultadoSalvarModelo.Sucesso).modelo
        val v = vm(); v.iniciarFila(listOf("a", "b", "c"), "Oi", m.imagem) {}
        val copia = v.fila.value!!.imagem!!
        assertTrue(copia.startsWith("/cache/compartilhar/"))                       // a fila nunca aponta para o arquivo do modelo

        ExcluirModelo(modelos, arquivos)(m.id)                                      // exclui no meio da fila
        assertTrue(arquivos.modelos.isEmpty())

        v.proximo(); v.proximo()
        assertEquals(3, abridor.pedidos.size)
        assertEquals(setOf(copia), abridor.pedidos.map { it.caminhoImagem }.toSet())
        assertNull(v.aviso.value)
        assertEquals(3, v.fila.value!!.abertos)
    }

    @Test fun cache_limpo_com_fila_aberta_nao_abre_nao_grava_data_e_nao_pula_ninguem() {
        semear("a", "b", "c")
        val v = vm(); v.iniciarFila(listOf("a", "b", "c"), "x", "/files/modelos/m.jpg") {}
        arquivos.compartilhar.clear()                                               // limpeza das 24 h / sistema limpou o cache

        v.proximo()
        assertEquals(1, abridor.pedidos.size)                                       // nada novo foi aberto
        assertTrue(v.aviso.value!!.contains("imagem"))
        assertNull(repo.dados.value.first { it.id == "b" }.ultimaMensagem)
        assertEquals("b", v.fila.value!!.atualId)                                   // continua no cliente da vez, sem pular
        assertEquals(0, v.fila.value!!.pulados)
        assertFalse(v.fila.value!!.encerrada)
    }

    @Test fun cache_limpo_e_depois_de_nova_tentativa_ainda_avisa_e_parar_encerra_a_fila() {
        semear("a", "b")
        val v = vm(); v.iniciarFila(listOf("a", "b"), "x", "/f.jpg") {}
        arquivos.compartilhar.clear()
        v.proximo(); v.dispensarAviso(); v.abrirAtual()
        assertEquals(1, abridor.pedidos.size); assertNotNull(v.aviso.value)
        v.parar(); assertTrue(v.fila.value!!.encerrada)
        v.concluir(); assertNull(v.fila.value)
    }

    @Test fun cache_limpo_depois_da_morte_do_processo_continua_avisando_sem_derrubar() {
        semear("a", "b")
        val estado = SavedStateHandle()
        vm(estado).iniciarFila(listOf("a", "b"), "x", "/f.jpg") {}
        arquivos.compartilhar.clear()
        val v2 = vm(estado); v2.proximo()
        assertEquals(1, abridor.pedidos.size); assertNotNull(v2.aviso.value)
    }

    @Test fun whatsapp_instalado_no_meio_da_fila_pergunta_uma_vez_e_abre_so_o_cliente_da_vez() {
        semear("a", "b", "c")
        val pref = PreferenciaFalsa()
        val v = vm(pref = pref); v.iniciarFila(listOf("a", "b", "c"), "x", "/f.jpg") {}
        assertEquals(1, abridor.pedidos.size)
        abridor.instalados = AppWhatsApp.entries                                     // o Business foi instalado no meio
        v.proximo()
        assertTrue(v.escolhendoWhatsApp.value)
        assertEquals(1, abridor.pedidos.size)                                       // perguntou, não abriu
        assertEquals("b", v.fila.value!!.atualId); assertFalse(v.fila.value!!.aberto)
        v.escolherWhatsApp(AppWhatsApp.BUSINESS)
        assertEquals(2, abridor.pedidos.size)                                       // exatamente um: o "b"
        assertEquals(AppWhatsApp.BUSINESS, abridor.pedidos.last().app)
        assertEquals("5511912345671@s.whatsapp.net", abridor.pedidos.last().jid)
        v.proximo()
        assertEquals(3, abridor.pedidos.size)                                       // sem nova pergunta
        assertFalse(v.escolhendoWhatsApp.value)
    }

    @Test fun whatsapp_salvo_desinstalado_no_meio_da_fila_segue_no_que_sobrou_sem_perguntar() {
        semear("a", "b")
        abridor.instalados = AppWhatsApp.entries
        val v = vm(pref = PreferenciaFalsa(AppWhatsApp.BUSINESS)); v.iniciarFila(listOf("a", "b"), "x", "/f.jpg") {}
        assertEquals(AppWhatsApp.BUSINESS, abridor.pedidos[0].app)
        abridor.instalados = listOf(AppWhatsApp.WHATSAPP)                            // Business desinstalado
        v.proximo()
        assertFalse(v.escolhendoWhatsApp.value)
        assertEquals(AppWhatsApp.WHATSAPP, abridor.pedidos[1].app)
    }

    @Test fun reinstalar_o_whatsapp_salvo_volta_a_usar_a_escolha_antiga() {
        semear("a")
        val pref = PreferenciaFalsa(AppWhatsApp.BUSINESS)
        abridor.instalados = listOf(AppWhatsApp.WHATSAPP)
        val v = vm(pref = pref)
        val cli = Cliente.novo("N", "11912345670", null, id = "a")
        v.abrirIndividual(cli, "x", "/f.jpg")
        assertEquals(AppWhatsApp.WHATSAPP, abridor.pedidos[0].app)
        assertEquals(AppWhatsApp.BUSINESS, pref.preferido)                           // preferência não é apagada
        abridor.instalados = AppWhatsApp.entries
        v.abrirIndividual(cli, "x", "/f.jpg")
        assertEquals(AppWhatsApp.BUSINESS, abridor.pedidos[1].app)
    }

    @Test fun cliente_com_celular_invalido_no_meio_da_fila_com_imagem_avisa_nao_copia_e_pular_destrava() {
        repo.dados.value = listOf(
            Cliente.novo("A", "11912345670", null, id = "a"),
            Cliente.novo("B", "11812345678", null, id = "b"),                        // 11 dígitos sem o 9
            Cliente.novo("C", "11912345672", null, id = "c"),
        )
        val v = vm(); v.iniciarFila(listOf("a", "b", "c"), "x", "/f.jpg") {}
        val copias = arquivos.compartilhar.size
        v.proximo()
        assertTrue(v.aviso.value!!.contains("celular"))
        assertEquals(1, abridor.pedidos.size); assertEquals(copias, arquivos.compartilhar.size)
        assertNull(repo.dados.value.first { it.id == "b" }.ultimaMensagem)
        assertEquals("b", v.fila.value!!.atualId)                                   // fila fica no cliente inválido, à espera de Pular/Parar
    }

    @Test fun primeiro_cliente_invalido_com_imagem_nao_cria_a_fila() {
        repo.dados.value = listOf(Cliente.novo("B", "11812345678", null, id = "b"))
        val v = vm(); var iniciou = false
        v.iniciarFila(listOf("b"), "x", "/f.jpg") { iniciou = true }
        assertFalse(iniciou); assertNull(v.fila.value)
        assertTrue(abridor.pedidos.isEmpty()); assertNotNull(v.aviso.value)
    }

    @Test fun legenda_vazia_na_fila_com_imagem_abre_com_texto_vazio() {
        semear("a", "b")
        val v = vm(); v.iniciarFila(listOf("a", "b"), "", "/f.jpg") {}
        assertEquals("", abridor.pedidos.single().texto)
    }

    @Test fun cliente_excluido_no_meio_da_fila_com_imagem_conta_como_pulado_e_abre_o_seguinte() {
        semear("a", "b", "c")
        val v = vm(); v.iniciarFila(listOf("a", "b", "c"), "x", "/f.jpg") {}
        repo.dados.value = repo.dados.value.filterNot { it.id == "b" }
        v.proximo()
        assertEquals(2, abridor.pedidos.size)
        assertEquals("5511912345672@s.whatsapp.net", abridor.pedidos.last().jid)
        assertEquals(1, v.fila.value!!.pulados)
    }

    @Test fun fila_sem_imagem_nao_toca_em_arquivos_nem_pergunta_qual_whatsapp() {
        semear("a", "b"); abridor.instalados = AppWhatsApp.entries
        val v = vm(); v.iniciarFila(listOf("a", "b"), "x") {}
        v.proximo()
        assertEquals(2, abridor.urls.size); assertFalse(v.escolhendoWhatsApp.value)
        assertTrue(arquivos.compartilhar.isEmpty())
    }
}

/** QA (Thiago): limpeza de 24 h e matemática de redução nos extremos. */
class QaLimpezaERedimensionamentoBordaTest {
    private val h = 60L * 60 * 1000
    private val agora = 1_000_000L * h

    @Test fun limite_exato_de_24h_fica_e_1ms_a_mais_apaga() {
        val l = listOf(ArquivoCache("exato", agora - 24 * h), ArquivoCache("mais1ms", agora - 24 * h - 1))
        assertEquals(listOf("mais1ms"), LimpezaCache.expirados(l, agora))
    }

    @Test fun relogio_atrasado_arquivo_do_futuro_nao_e_apagado() {
        assertTrue(LimpezaCache.expirados(listOf(ArquivoCache("futuro", agora + 5 * h)), agora).isEmpty())
    }

    @Test fun pasta_vazia_nao_apaga_nada() {
        assertEquals(0, LimparCompartilhar(ArquivosFalsos()) { agora }())
    }

    @Test fun limpeza_nao_apaga_a_copia_da_fila_com_menos_de_24h_e_apaga_a_de_ontem() {
        val a = ArquivosFalsos()
        a.compartilhar["fila-de-hoje.jpg"] = agora - 23 * h
        a.compartilhar["fila-de-ontem.jpg"] = agora - 25 * h
        LimparCompartilhar(a) { agora }()
        assertEquals(setOf("fila-de-hoje.jpg"), a.compartilhar.keys)
    }

    @Test fun foto_girada_90_graus_reduz_com_as_mesmas_dimensoes_trocadas() {
        val reta = Redimensionamento.dimensoesFinais(4000, 3000)
        val girada = Redimensionamento.dimensoesFinais(3000, 4000)
        assertEquals(reta.largura, girada.altura); assertEquals(reta.altura, girada.largura)
    }

    @Test fun imagem_gigante_nao_estoura_o_inteiro() {
        val d = Redimensionamento.dimensoesFinais(Int.MAX_VALUE, Int.MAX_VALUE)
        assertEquals(Redimensionamento.Dimensoes(1600, 1600), d)
        assertEquals(1, Redimensionamento.dimensoesFinais(Int.MAX_VALUE, 1).altura)
        val s = Redimensionamento.amostragem(Int.MAX_VALUE, Int.MAX_VALUE)
        assertTrue(s > 0 && (s and (s - 1)) == 0)
    }

    @Test fun amostragem_e_sempre_potencia_de_dois_e_nunca_decodifica_abaixo_do_alvo() {
        for (maior in listOf(1, 2, 799, 800, 1599, 1600, 1601, 3199, 3200, 3201, 6400, 12799, 12800, 48000, 100_000)) {
            val s = Redimensionamento.amostragem(maior, maior / 2 + 1)
            assertTrue("potência de 2 para $maior", s > 0 && (s and (s - 1)) == 0)
            if (maior >= Redimensionamento.LADO_MAX) assertTrue("não decodifica abaixo de 1600 ($maior/$s)", maior / s >= Redimensionamento.LADO_MAX)
            else assertEquals(1, s)
        }
    }

    @Test fun imagem_1x1_e_faixa_finissima_ficam_validas() {
        assertEquals(Redimensionamento.Dimensoes(1, 1), Redimensionamento.dimensoesFinais(1, 1))
        assertEquals(Redimensionamento.Dimensoes(1, 1600), Redimensionamento.dimensoesFinais(1, 100_000))
    }

    @Test(expected = IllegalArgumentException::class) fun largura_negativa_e_rejeitada() { Redimensionamento.dimensoesFinais(-5, 10) }
}

