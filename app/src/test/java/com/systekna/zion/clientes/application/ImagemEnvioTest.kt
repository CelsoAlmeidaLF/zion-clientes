package com.systekna.zion.clientes.application

import androidx.lifecycle.SavedStateHandle
import com.systekna.zion.clientes.domain.AppWhatsApp
import com.systekna.zion.clientes.domain.ArquivoCache
import com.systekna.zion.clientes.domain.ArquivosImagem
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.EstrategiaEnvio
import com.systekna.zion.clientes.domain.FilaEnvio
import com.systekna.zion.clientes.domain.LimpezaCache
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.PreferenciaWhatsApp
import com.systekna.zion.clientes.domain.Redimensionamento
import com.systekna.zion.clientes.domain.ResultadoAbertura
import com.systekna.zion.clientes.domain.WhatsAppLink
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Porta de arquivos falsa: duas "pastas" (cache de compartilhar e modelos) em memória. */
class ArquivosFalsos : ArquivosImagem {
    val compartilhar = mutableMapOf<String, Long>()          // nome -> modificadoEm
    val modelos = mutableSetOf<String>()                     // caminhos
    var falharImportacao = false
    var falharCopia = false
    private var seq = 0

    override suspend fun copiarParaCompartilhar(ref: String): String? {
        if (falharCopia) return null
        if (ref.startsWith("/cache/compartilhar/")) return ref.takeIf { it.removePrefix("/cache/compartilhar/") in compartilhar }
        val nome = "c${++seq}.jpg"; compartilhar[nome] = 0L
        return "/cache/compartilhar/$nome"
    }
    override suspend fun importarParaModelo(modeloId: String, ref: String): String? {
        if (falharImportacao) return null
        return "/files/modelos/$modeloId.jpg".also { modelos += it }
    }
    override fun existe(caminho: String) = caminho in modelos || caminho.removePrefix("/cache/compartilhar/") in compartilhar
    override fun apagarImagemModelo(caminho: String) { modelos -= caminho }
    override fun listarCompartilhar() = compartilhar.map { ArquivoCache(it.key, it.value) }
    override fun apagarCompartilhar(nome: String) { compartilhar -= nome }
}

class PreferenciaFalsa(override var preferido: AppWhatsApp? = null) : PreferenciaWhatsApp

class JidTest {
    @Test fun jid_de_celular_valido_leva_55_e_dominio() {
        assertEquals("5511912345678@s.whatsapp.net", WhatsAppLink.jid("(11) 91234-5678"))
        assertEquals("551132345678@s.whatsapp.net", WhatsAppLink.jid("1132345678"))
    }
    @Test fun jid_nao_duplica_o_55_quando_o_numero_ja_vem_com_ddi() {
        assertEquals("5511912345678@s.whatsapp.net", WhatsAppLink.jid("+55 11 91234-5678"))
    }
    @Test fun celular_invalido_nao_gera_jid() {
        assertNull(WhatsAppLink.jid("11812345678"))   // 11 dígitos sem o nono dígito 9
        assertNull(WhatsAppLink.jid("123"))
        assertNull(WhatsAppLink.jid(""))
    }
}

class EstrategiaERedimensionamentoTest {
    @Test fun sem_imagem_usa_wa_me_e_com_imagem_usa_action_send() {
        assertEquals(EstrategiaEnvio.WA_ME, EstrategiaEnvio.para(null))
        assertEquals(EstrategiaEnvio.WA_ME, EstrategiaEnvio.para("  "))
        assertEquals(EstrategiaEnvio.ACTION_SEND, EstrategiaEnvio.para("/cache/compartilhar/a.jpg"))
    }
    @Test fun reduz_mantendo_proporcao_pelo_lado_maior() {
        assertEquals(Redimensionamento.Dimensoes(1600, 1200), Redimensionamento.dimensoesFinais(4000, 3000))
        assertEquals(Redimensionamento.Dimensoes(900, 1600), Redimensionamento.dimensoesFinais(1800, 3200))
        assertEquals(Redimensionamento.Dimensoes(1600, 1600), Redimensionamento.dimensoesFinais(2000, 2000))
    }
    @Test fun nao_amplia_e_nunca_zera_um_lado() {
        assertEquals(Redimensionamento.Dimensoes(800, 600), Redimensionamento.dimensoesFinais(800, 600))
        assertEquals(Redimensionamento.Dimensoes(1600, 1600), Redimensionamento.dimensoesFinais(1600, 1600))
        assertEquals(Redimensionamento.Dimensoes(1600, 1), Redimensionamento.dimensoesFinais(20000, 5))
    }
    @Test(expected = IllegalArgumentException::class) fun dimensao_invalida_e_rejeitada() { Redimensionamento.dimensoesFinais(0, 100) }
    @Test fun amostragem_e_potencia_de_dois_que_ainda_deixa_o_lado_maior_acima_do_alvo() {
        assertEquals(1, Redimensionamento.amostragem(1600, 1200))
        assertEquals(1, Redimensionamento.amostragem(3199, 2000))
        assertEquals(2, Redimensionamento.amostragem(3200, 2000))
        assertEquals(4, Redimensionamento.amostragem(6400, 4800))
        assertEquals(8, Redimensionamento.amostragem(12800, 9600))
    }
}

class LimpezaCacheTest {
    private val h = 60L * 60 * 1000
    private val agora = 1_000_000L * h

    @Test fun so_apaga_o_que_passou_de_24h() {
        val l = listOf(ArquivoCache("velho", agora - 25 * h), ArquivoCache("limite", agora - 24 * h), ArquivoCache("novo", agora - 1 * h))
        assertEquals(listOf("velho"), LimpezaCache.expirados(l, agora))
    }

    @Test fun limpa_o_cache_antigo_e_nunca_toca_nas_imagens_de_modelo() {
        val a = ArquivosFalsos()
        a.compartilhar["velho.jpg"] = agora - 30 * h
        a.compartilhar["novo.jpg"] = agora - 2 * h
        a.modelos += "/files/modelos/m1.jpg"
        val apagados = LimparCompartilhar(a) { agora }()
        assertEquals(1, apagados)
        assertEquals(setOf("novo.jpg"), a.compartilhar.keys)
        assertEquals(setOf("/files/modelos/m1.jpg"), a.modelos)
    }
}

class ModeloComImagemTest {
    private val repo = ModeloRepoFalso()
    private val arquivos = ArquivosFalsos()
    private val t0 = Instant.parse("2026-12-02T10:00:00Z")
    private val salvar = SalvarModelo(repo, arquivos) { t0 }

    @Test fun cria_modelo_com_imagem_grava_so_o_caminho() = runBlocking<Unit> {
        val m = (salvar(null, "Cartão", "Parabéns", AlteracaoImagem.Nova("/cache/compartilhar/x.jpg")) as ResultadoSalvarModelo.Sucesso).modelo
        assertEquals("/files/modelos/${m.id}.jpg", m.imagem)
        assertEquals(m.imagem, repo.buscarPorId(m.id)!!.imagem)
        assertTrue(m.imagem in arquivos.modelos)
    }

    @Test fun manter_preserva_remover_apaga_o_arquivo() = runBlocking<Unit> {
        val m = (salvar(null, "A", "b", AlteracaoImagem.Nova("/x")) as ResultadoSalvarModelo.Sucesso).modelo
        val mantido = (salvar(m.id, "A2", "b") as ResultadoSalvarModelo.Sucesso).modelo
        assertEquals(m.imagem, mantido.imagem); assertEquals(1, arquivos.modelos.size)
        val sem = (salvar(m.id, "A2", "b", AlteracaoImagem.Remover) as ResultadoSalvarModelo.Sucesso).modelo
        assertNull(sem.imagem); assertNull(repo.buscarPorId(m.id)!!.imagem)
        assertTrue(arquivos.modelos.isEmpty())
    }

    @Test fun excluir_modelo_apaga_o_arquivo_da_imagem() = runBlocking<Unit> {
        val m = (salvar(null, "A", "b", AlteracaoImagem.Nova("/x")) as ResultadoSalvarModelo.Sucesso).modelo
        val outro = (salvar(null, "B", "c", AlteracaoImagem.Nova("/y")) as ResultadoSalvarModelo.Sucesso).modelo
        ExcluirModelo(repo, arquivos)(m.id)
        assertNull(repo.buscarPorId(m.id))
        assertEquals(setOf(outro.imagem), arquivos.modelos)     // só o dele
    }

    @Test fun excluir_modelo_sem_imagem_nao_mexe_em_arquivos() = runBlocking<Unit> {
        val m = (salvar(null, "A", "b") as ResultadoSalvarModelo.Sucesso).modelo
        arquivos.modelos += "/files/modelos/outro.jpg"
        ExcluirModelo(repo, arquivos)(m.id)
        assertEquals(setOf("/files/modelos/outro.jpg"), arquivos.modelos)
    }

    @Test fun imagem_que_falha_ao_importar_nao_grava_o_modelo() = runBlocking<Unit> {
        arquivos.falharImportacao = true
        val r = salvar(null, "A", "b", AlteracaoImagem.Nova("/x")) as ResultadoSalvarModelo.Invalido
        assertTrue(r.erroImagem!!.contains("imagem"))
        assertTrue(repo.dados.value.isEmpty())
    }

    @Test fun validacao_de_texto_continua_valendo_com_imagem() = runBlocking<Unit> {
        val r = salvar(null, "", "", AlteracaoImagem.Nova("/x")) as ResultadoSalvarModelo.Invalido
        assertEquals("Informe o título", r.erroTitulo)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AbrirComImagemTest {
    private val repo = RepoFalso()
    private val abridor = AbridorFalso()
    private val arquivos = ArquivosFalsos()
    private val pref = PreferenciaFalsa()
    private val cli = Cliente.novo("Ana Souza", "11912345678", null, id = "a")

    private fun caso() = AbrirMensagem(repo, abridor, arquivos, pref) { LocalDate.of(2026, 12, 2) }
    private fun semear() { repo.dados.value = listOf(cli) }

    @Test fun sem_imagem_continua_no_wa_me() = runBlocking<Unit> {
        semear()
        assertEquals(ResultadoAbertura.ABERTO, caso().comTexto(cli, "Oi"))
        assertEquals(listOf("https://wa.me/5511912345678?text=Oi"), abridor.urls)
        assertTrue(abridor.pedidos.isEmpty())
    }

    @Test fun com_imagem_usa_action_send_com_jid_legenda_e_copia_em_cache() = runBlocking<Unit> {
        semear()
        assertEquals(ResultadoAbertura.ABERTO, caso().comTexto(cli, "Parabéns!", "/files/modelos/m.jpg"))
        assertTrue(abridor.urls.isEmpty())
        val p = abridor.pedidos.single()
        assertEquals("5511912345678@s.whatsapp.net", p.jid)
        assertEquals("Parabéns!", p.texto)
        assertEquals(AppWhatsApp.WHATSAPP, p.app)
        assertTrue(p.caminhoImagem.startsWith("/cache/compartilhar/"))   // nunca o caminho do modelo nem a URI do seletor
        assertEquals("2026-12-02", repo.dados.value.single().ultimaMensagem)
    }

    @Test fun so_o_business_instalado_vai_direto_nele() = runBlocking<Unit> {
        semear(); abridor.instalados = listOf(AppWhatsApp.BUSINESS)
        caso().comTexto(cli, "x", "/f.jpg")
        assertEquals(AppWhatsApp.BUSINESS, abridor.pedidos.single().app)
    }

    @Test fun dois_instalados_sem_escolha_pede_para_escolher_e_nao_abre_nem_grava_data() = runBlocking<Unit> {
        semear(); abridor.instalados = AppWhatsApp.entries
        assertEquals(ResultadoAbertura.ESCOLHER_WHATSAPP, caso().comTexto(cli, "x", "/f.jpg"))
        assertTrue(abridor.pedidos.isEmpty()); assertNull(repo.dados.value.single().ultimaMensagem)
    }

    @Test fun dois_instalados_com_escolha_salva_usa_a_escolhida() = runBlocking<Unit> {
        semear(); abridor.instalados = AppWhatsApp.entries
        val c = caso(); c.definirPreferido(AppWhatsApp.BUSINESS)
        assertEquals(ResultadoAbertura.ABERTO, c.comTexto(cli, "x", "/f.jpg"))
        assertEquals(AppWhatsApp.BUSINESS, abridor.pedidos.single().app)
    }

    @Test fun preferido_desinstalado_e_ignorado() = runBlocking<Unit> {
        semear(); pref.preferido = AppWhatsApp.BUSINESS; abridor.instalados = listOf(AppWhatsApp.WHATSAPP, AppWhatsApp.BUSINESS)
        val c = caso(); abridor.instalados = listOf(AppWhatsApp.WHATSAPP)
        assertEquals(null, c.preferido())
        assertEquals(ResultadoAbertura.ABERTO, c.comTexto(cli, "x", "/f.jpg"))   // um só instalado: vai nele
    }

    @Test fun nenhum_whatsapp_com_imagem_avisa() = runBlocking<Unit> {
        semear(); abridor.instalados = emptyList()
        assertEquals(ResultadoAbertura.SEM_WHATSAPP, caso().comTexto(cli, "x", "/f.jpg"))
    }

    @Test fun celular_invalido_com_imagem_nao_abre() = runBlocking<Unit> {
        val ruim = Cliente.novo("Bia", "11812345678", null, id = "b"); repo.dados.value = listOf(ruim)
        assertEquals(ResultadoAbertura.FALHA, caso().comTexto(ruim, "x", "/f.jpg"))
        assertTrue(abridor.pedidos.isEmpty())
    }

    @Test fun imagem_que_nao_pode_ser_copiada_nao_abre_e_nao_grava_data() = runBlocking<Unit> {
        semear(); arquivos.falharCopia = true
        assertEquals(ResultadoAbertura.IMAGEM_INDISPONIVEL, caso().comTexto(cli, "x", "/f.jpg"))
        assertTrue(abridor.pedidos.isEmpty()); assertNull(repo.dados.value.single().ultimaMensagem)
    }

    @Test fun texto_longo_vale_tambem_com_imagem() = runBlocking<Unit> {
        semear()
        assertEquals(ResultadoAbertura.TEXTO_LONGO, caso().comTexto(cli, "x".repeat(2001), "/f.jpg"))
    }

    @Test fun legenda_vazia_com_imagem_e_permitida() = runBlocking<Unit> {
        semear()
        assertEquals(ResultadoAbertura.ABERTO, caso().comTexto(cli, "", "/f.jpg"))
        assertEquals("", abridor.pedidos.single().texto)
    }

    @Test fun falha_do_adaptador_nao_grava_data() = runBlocking<Unit> {
        semear(); abridor.resultado = ResultadoAbertura.FALHA
        caso().comTexto(cli, "x", "/f.jpg")
        assertNull(repo.dados.value.single().ultimaMensagem)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class FilaComImagemTest {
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

    @Test fun mesma_copia_em_cache_para_todos_e_so_uma_copia_criada() {
        semear("a", "b", "c")
        val v = vm(); v.iniciarFila(listOf("a", "b", "c"), "Oi {primeiro_nome}", "/files/modelos/m.jpg") {}
        v.proximo(); v.proximo()
        assertEquals(3, abridor.pedidos.size)
        assertEquals(1, abridor.pedidos.map { it.caminhoImagem }.toSet().size)
        assertEquals(1, arquivos.compartilhar.size)
        assertEquals(listOf("Oi Nome", "Oi Nome", "Oi Nome"), abridor.pedidos.map { it.texto })
        assertEquals(
            listOf("5511912345670@s.whatsapp.net", "5511912345671@s.whatsapp.net", "5511912345672@s.whatsapp.net"),
            abridor.pedidos.map { it.jid },
        )
        assertTrue(abridor.urls.isEmpty())
    }

    @Test fun fila_com_imagem_sobrevive_a_recriacao_do_viewmodel() {
        semear("a", "b", "c")
        val estado = SavedStateHandle()
        val v1 = vm(estado); v1.iniciarFila(listOf("a", "b", "c"), "x", "/files/modelos/m.jpg") {}
        val caminho = v1.fila.value!!.imagem!!
        v1.proximo()
        val v2 = vm(estado)
        assertEquals(caminho, v2.fila.value!!.imagem)
        assertEquals(1, v2.fila.value!!.indice)
        v2.proximo()                                   // continua enviando com a mesma imagem
        assertEquals(caminho, abridor.pedidos.last().caminhoImagem)
        v2.concluir(); assertNull(vm(estado).fila.value)
    }

    @Test fun fila_sem_imagem_continua_no_wa_me() {
        semear("a", "b")
        val v = vm(); v.iniciarFila(listOf("a", "b"), "x") {}
        v.proximo()
        assertEquals(2, abridor.urls.size); assertTrue(abridor.pedidos.isEmpty()); assertNull(v.fila.value!!.imagem)
    }

    @Test fun imagem_que_nao_copia_nao_cria_a_fila() {
        semear("a"); arquivos.falharCopia = true
        val v = vm(); var iniciou = false
        v.iniciarFila(listOf("a"), "x", "content://picker/1") { iniciou = true }
        assertFalse(iniciou); assertNull(v.fila.value)
        assertTrue(v.aviso.value!!.contains("imagem"))
    }

    @Test fun dois_whatsapp_sem_escolha_pergunta_e_depois_da_escolha_abre_a_fila() {
        semear("a", "b")
        abridor.instalados = AppWhatsApp.entries
        val pref = PreferenciaFalsa()
        val v = vm(pref = pref); var iniciou = false
        v.iniciarFila(listOf("a", "b"), "x", "/f.jpg") { iniciou = true }
        assertTrue(v.escolhendoWhatsApp.value); assertFalse(iniciou); assertNull(v.fila.value)
        v.escolherWhatsApp(AppWhatsApp.BUSINESS)
        assertFalse(v.escolhendoWhatsApp.value); assertTrue(iniciou)
        assertEquals(AppWhatsApp.BUSINESS, pref.preferido)
        assertEquals(AppWhatsApp.BUSINESS, abridor.pedidos.single().app)
        assertTrue(v.fila.value!!.aberto)
    }

    @Test fun trocar_whatsapp_so_muda_a_preferencia_sem_abrir_nada() {
        semear("a")
        abridor.instalados = AppWhatsApp.entries
        val v = vm(pref = PreferenciaFalsa(AppWhatsApp.WHATSAPP))
        v.trocarWhatsApp(); assertTrue(v.escolhendoWhatsApp.value)
        v.escolherWhatsApp(AppWhatsApp.BUSINESS)
        assertTrue(abridor.pedidos.isEmpty())
        assertEquals(AppWhatsApp.BUSINESS, v.whatsApp.value.preferido)
    }

    @Test fun envio_individual_com_imagem_e_escolha_pendente_refaz_depois_de_escolher() {
        semear("a"); abridor.instalados = AppWhatsApp.entries
        val v = vm()
        v.abrirIndividual(repo.dados.value[0], "Oi", "/files/modelos/m.jpg")
        assertTrue(v.escolhendoWhatsApp.value); assertNull(v.aviso.value)
        v.escolherWhatsApp(AppWhatsApp.WHATSAPP)
        assertEquals(1, abridor.pedidos.size)
    }

    @Test fun cancelar_a_escolha_nao_abre_nada() {
        semear("a"); abridor.instalados = AppWhatsApp.entries
        val v = vm()
        v.abrirIndividual(repo.dados.value[0], "Oi", "/f.jpg")
        v.cancelarEscolhaWhatsApp()
        assertFalse(v.escolhendoWhatsApp.value); assertTrue(abridor.pedidos.isEmpty())
    }

    @Test fun domain_fila_criar_ignora_imagem_em_branco() {
        assertNull(FilaEnvio.criar(listOf("a"), "x", "  ")!!.imagem)
        assertEquals("/c.jpg", FilaEnvio.criar(listOf("a"), "x", "/c.jpg")!!.imagem)
    }

    @Test fun modelo_domain_guarda_imagem() {
        assertEquals("/p.jpg", ModeloMensagem.novo("t", "c", imagem = "/p.jpg").imagem)
        assertNull(ModeloMensagem.novo("t", "c").imagem)
    }
}

class OrientacaoExifTest {
    @Test fun mapeia_as_oito_orientacoes_do_exif() {
        val esperado = mapOf(
            1 to (0 to false), 2 to (0 to true), 3 to (180 to false), 4 to (180 to true),
            5 to (90 to true), 6 to (90 to false), 7 to (270 to true), 8 to (270 to false),
        )
        esperado.forEach { (o, v) ->
            val t = com.systekna.zion.clientes.domain.OrientacaoExif.transformacao(o)
            assertEquals("orientação $o", v, t.graus to t.espelharHorizontal)
        }
    }
    @Test fun orientacao_normal_ou_desconhecida_nao_transforma() {
        assertTrue(com.systekna.zion.clientes.domain.OrientacaoExif.transformacao(1).identidade)
        assertTrue(com.systekna.zion.clientes.domain.OrientacaoExif.transformacao(0).identidade)
        assertTrue(com.systekna.zion.clientes.domain.OrientacaoExif.transformacao(99).identidade)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class FilaImagemSumidaTest {
    private val repo = RepoFalso()
    private val abridor = AbridorFalso()
    private val arquivos = ArquivosFalsos()

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun vm(estado: SavedStateHandle = SavedStateHandle()) = EnvioViewModel(
        estado, ListarModelos(ModeloRepoFalso()), repo,
        AbrirMensagem(repo, abridor, arquivos, PreferenciaFalsa()) { LocalDate.of(2026, 12, 2) },
        PrepararImagem(arquivos),
    )

    private fun fila3(v: EnvioViewModel): String {
        repo.dados.value = listOf("a", "b", "c").mapIndexed { i, id -> Cliente.novo("Nome $id", "1191234567$i", null, id = id) }
        v.iniciarFila(listOf("a", "b", "c"), "x", "/f.jpg") {}
        return v.fila.value!!.imagem!!
    }

    @Test fun cache_some_a_fila_fica_no_cliente_atual_e_escolher_imagem_reabre_so_ele() {
        val v = vm(); val antiga = fila3(v)
        arquivos.compartilhar.clear()                      // limpeza apagou a cópia
        v.proximo()
        assertEquals("b", v.fila.value!!.atualId); assertFalse(v.fila.value!!.aberto)
        assertTrue(v.aviso.value!!.contains("imagem"))
        v.dispensarAviso()
        val enviosAntes = abridor.pedidos.size
        v.trocarImagemDaFila("/cache/compartilhar/nova.jpg".also { arquivos.compartilhar["nova.jpg"] = 0L })
        assertEquals("/cache/compartilhar/nova.jpg", v.fila.value!!.imagem)
        assertTrue(antiga != v.fila.value!!.imagem)
        assertEquals(enviosAntes + 1, abridor.pedidos.size)             // só o cliente atual
        assertEquals("/cache/compartilhar/nova.jpg", abridor.pedidos.last().caminhoImagem)
        assertEquals("b", v.fila.value!!.atualId); assertTrue(v.fila.value!!.aberto)
        v.proximo()                                                     // o próximo já usa a imagem nova
        assertEquals("/cache/compartilhar/nova.jpg", abridor.pedidos.last().caminhoImagem)
    }

    @Test fun seguir_sem_imagem_abre_o_atual_pelo_wa_me_e_a_fila_continua_sem_imagem() {
        val v = vm(); fila3(v)
        arquivos.compartilhar.clear()
        v.proximo(); v.dispensarAviso()
        v.seguirSemImagem()
        assertNull(v.fila.value!!.imagem)
        assertEquals(1, abridor.urls.size); assertTrue(v.fila.value!!.aberto)
        v.proximo()
        assertEquals(2, abridor.urls.size)
        assertEquals(1, abridor.pedidos.size)               // só o 1º cliente foi com imagem
    }

    @Test fun a_troca_de_imagem_sobrevive_a_recriacao() {
        val estado = SavedStateHandle()
        val v = vm(estado); fila3(v)
        arquivos.compartilhar["nova.jpg"] = 0L
        v.trocarImagemDaFila("/cache/compartilhar/nova.jpg")
        assertEquals("/cache/compartilhar/nova.jpg", vm(estado).fila.value!!.imagem)
    }

    @Test fun fila_encerrada_ignora_troca_e_seguir_sem_imagem() {
        val v = vm(); fila3(v)
        v.parar()
        val antes = abridor.pedidos.size
        v.trocarImagemDaFila("/x"); v.seguirSemImagem()
        assertEquals(antes, abridor.pedidos.size)
    }
}
