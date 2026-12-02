package com.systekna.zion.clientes.application

import androidx.lifecycle.SavedStateHandle
import com.systekna.zion.clientes.domain.AgendaDoCelular
import com.systekna.zion.clientes.domain.AppWhatsApp
import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.ExclusaoLote
import com.systekna.zion.clientes.domain.ResultadoAbertura
import com.systekna.zion.clientes.domain.ResultadoAgenda
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import com.systekna.zion.clientes.ui.form.FormViewModel
import com.systekna.zion.clientes.ui.lista.ListaViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** ZION Clientes 0.4.0 parte 3: exclusão em lote, preferência do WhatsApp num lugar só e cadastro nos contatos. */
@OptIn(ExperimentalCoroutinesApi::class)
class Versao040Test {
    private val repo = RepoFalso()
    private val modelos = ModeloRepoFalso()

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun semear(vararg ids: String) {
        repo.dados.value = ids.mapIndexed { i, id -> Cliente.novo("Nome $id", "1191234%04d".format(i), id = id) }
    }

    // ---------- exclusão em lote
    @Test fun exclui_o_lote_e_conta_so_quem_existia() = runBlocking<Unit> {
        semear("a", "b", "c", "d")
        val n = ExcluirClientes(repo)(listOf("a", "c", "c", "fantasma"))
        assertEquals(2, n)                                   // repetido e inexistente não contam
        assertEquals(listOf("b", "d"), repo.dados.value.map { it.id })
    }

    @Test fun lote_vazio_nao_mexe_em_nada() = runBlocking<Unit> {
        semear("a")
        assertEquals(0, ExcluirClientes(repo)(emptyList()))
        assertEquals(1, repo.dados.value.size)
    }

    @Test fun textos_da_exclusao_em_lote_com_singular_e_plural() {
        assertEquals("Excluir 12 clientes?", ExclusaoLote.titulo(12))
        assertEquals("Excluir 1 cliente?", ExclusaoLote.titulo(1))
        assertEquals("Não dá para desfazer.", ExclusaoLote.AVISO)
        assertEquals("Excluir 12 clientes", ExclusaoLote.botao(12))
        assertEquals("12 clientes excluídos", ExclusaoLote.resultado(12))
        assertEquals("1 cliente excluído", ExclusaoLote.resultado(1))
    }

    @Test fun lista_exclui_selecionados_mostra_a_contagem_e_sai_da_selecao() {
        semear("a", "b", "c")
        val vm = ListaViewModel(ListarClientes(repo), ExcluirCliente(repo), ExcluirClientes(repo))
        vm.entrarSelecao("a"); vm.alternar("c")
        vm.excluirSelecionados()
        assertEquals(listOf("b"), repo.dados.value.map { it.id })
        assertEquals(2, vm.excluidos.value)
        assertFalse(vm.modoSelecao.value)
        assertTrue(vm.selecionados.value.isEmpty())
        vm.consumirExcluidos(); assertNull(vm.excluidos.value)
    }

    @Test fun selecionar_todos_os_filtrados_e_excluir_leva_so_os_da_busca() = kotlinx.coroutines.test.runTest {
        semear("a", "b", "c")
        val vm = ListaViewModel(ListarClientes(repo), ExcluirCliente(repo), ExcluirClientes(repo))
        backgroundScope.launch { vm.clientes.collect { } }          // a lista só existe com alguém coletando
        runCurrent()
        vm.buscar("Nome b"); runCurrent(); vm.entrarSelecao(); vm.selecionarTodosFiltrados()
        vm.excluirSelecionados()
        assertEquals(listOf("a", "c"), repo.dados.value.map { it.id })
        assertEquals(1, vm.excluidos.value)
    }

    @Test fun se_a_exclusao_em_lote_falhar_nada_muda_e_a_selecao_continua() {
        semear("a", "b")
        val quebrado = object : ClienteRepository by repo {
            override suspend fun excluirVarios(ids: Collection<String>): Int = throw IllegalStateException("disco cheio")
        }
        val vm = ListaViewModel(ListarClientes(repo), ExcluirCliente(repo), ExcluirClientes(quebrado))
        vm.entrarSelecao("a")
        vm.excluirSelecionados()
        assertEquals(2, repo.dados.value.size)
        assertNull(vm.excluidos.value)
        assertTrue(vm.modoSelecao.value); assertEquals(setOf("a"), vm.selecionados.value)
    }

    @Test fun fila_ativa_pula_os_clientes_excluidos_em_lote() = runBlocking<Unit> {
        semear("a", "b", "c", "d")
        val abridor = AbridorFalso()
        val envio = EnvioViewModel(SavedStateHandle(), ListarModelos(modelos), repo, AbrirMensagem(repo, abridor) { LocalDate.of(2026, 12, 2) })
        envio.iniciarFila(listOf("a", "b", "c", "d"), "Oi") {}
        assertEquals(1, abridor.urls.size)
        ExcluirClientes(repo)(listOf("b", "c"))              // lote apaga os dois do meio
        envio.proximo()
        assertEquals(2, abridor.urls.size)                   // abriu o "d", não o "b" nem o "c"
        assertEquals("d", envio.fila.value!!.atualId)
        assertEquals(2, envio.fila.value!!.pulados)
        assertEquals(2, envio.fila.value!!.abertos)
    }

    @Test fun fila_com_todos_os_restantes_excluidos_encerra_sem_abrir_ninguem() = runBlocking<Unit> {
        semear("a", "b", "c")
        val abridor = AbridorFalso()
        val envio = EnvioViewModel(SavedStateHandle(), ListarModelos(modelos), repo, AbrirMensagem(repo, abridor) { LocalDate.of(2026, 12, 2) })
        envio.iniciarFila(listOf("a", "b", "c"), "Oi") {}
        ExcluirClientes(repo)(listOf("b", "c"))
        envio.proximo()
        assertEquals(1, abridor.urls.size)
        assertTrue(envio.fila.value!!.encerrada)
        assertEquals(2, envio.fila.value!!.pulados)
    }

    // ---------- WhatsApp padrão: um lugar só
    private fun abrirMensagem(pref: PreferenciaFalsa, abridor: AbridorFalso) = AbrirMensagem(repo, abridor, null, pref) { LocalDate.of(2026, 12, 2) }

    @Test fun preferencia_gravada_pelas_configuracoes_e_lida_pelo_envio_e_vice_versa() {
        val pref = PreferenciaFalsa()
        val abridor = AbridorFalso().apply { instalados = AppWhatsApp.entries }
        val envio = EnvioViewModel(SavedStateHandle(), ListarModelos(modelos), repo, abrirMensagem(pref, abridor))
        assertNull(envio.whatsApp.value.preferido)
        envio.escolherWhatsApp(AppWhatsApp.BUSINESS)          // atalho do envio/fila e Configurações usam a mesma chamada
        assertEquals(AppWhatsApp.BUSINESS, pref.preferido)
        assertEquals(AppWhatsApp.BUSINESS, envio.whatsApp.value.preferido)
        pref.preferido = AppWhatsApp.WHATSAPP                 // mudou por fora (outra tela/instância): a releitura enxerga
        envio.atualizarWhatsApp()
        assertEquals(AppWhatsApp.WHATSAPP, envio.whatsApp.value.preferido)
    }

    @Test fun perguntar_de_novo_apaga_a_escolha_e_o_envio_com_imagem_volta_a_perguntar() = runBlocking<Unit> {
        val pref = PreferenciaFalsa(AppWhatsApp.WHATSAPP)
        val abridor = AbridorFalso().apply { instalados = AppWhatsApp.entries }
        val envio = EnvioViewModel(SavedStateHandle(), ListarModelos(modelos), repo, abrirMensagem(pref, abridor))
        assertEquals(AppWhatsApp.WHATSAPP, envio.whatsApp.value.preferido)
        envio.perguntarDeNovo()
        assertNull(pref.preferido)
        assertNull(envio.whatsApp.value.preferido)
        val c = Cliente.novo("Ana", "11912345678").also { repo.inserir(it) }
        val arquivos = ArquivosFalsos()
        val msg = AbrirMensagem(repo, abridor, arquivos, pref) { LocalDate.of(2026, 12, 2) }
        assertEquals(ResultadoAbertura.ESCOLHER_WHATSAPP, msg.comTexto(c, "Oi", "/x/foto.jpg"))
    }

    @Test fun preferencia_de_app_desinstalado_nao_conta() {
        val pref = PreferenciaFalsa(AppWhatsApp.BUSINESS)
        val abridor = AbridorFalso()                          // só o WhatsApp comum instalado
        assertNull(abrirMensagem(pref, abridor).preferido())
    }

    // ---------- cadastro nos contatos
    private class AgendaFalsa(var resultado: ResultadoAgenda = ResultadoAgenda.ABERTA) : AgendaDoCelular {
        val abertos = mutableListOf<Cliente>()
        override fun abrirCadastro(cliente: Cliente): ResultadoAgenda { abertos += cliente; return resultado }
    }

    private fun formNovo(agenda: AgendaDoCelular?, nome: String = "Ana Souza", cel: String = "11912345678") =
        FormViewModel(null, repo, SalvarCliente(repo), ExcluirCliente(repo), agenda).also { it.alterarNome(nome); it.alterarCelular(cel) }

    @Test fun cadastro_novo_vem_com_a_opcao_desmarcada_e_nao_abre_os_contatos() {
        val agenda = AgendaFalsa()
        val vm = formNovo(agenda)
        assertFalse(vm.state.value.salvarNosContatos)
        vm.salvar()
        assertTrue(vm.state.value.concluido)
        assertTrue(agenda.abertos.isEmpty())
    }

    @Test fun cadastro_novo_com_a_opcao_marcada_salva_no_app_e_depois_abre_os_contatos() {
        val agenda = AgendaFalsa()
        val vm = formNovo(agenda); vm.alterarAniversario(Aniversario(20, 10, 1985)); vm.alterarSalvarNosContatos(true)
        vm.salvar()
        assertEquals(1, repo.dados.value.size)                          // salvou no app primeiro
        assertEquals("Ana Souza", agenda.abertos.single().nome)
        assertEquals(repo.dados.value.single().id, agenda.abertos.single().id)
        assertTrue(vm.state.value.concluido)
    }

    @Test fun sem_app_de_contatos_o_cliente_fica_salvo_avisa_e_fecha_ao_dispensar() {
        val vm = formNovo(AgendaFalsa(ResultadoAgenda.SEM_APP_DE_CONTATOS)); vm.alterarSalvarNosContatos(true)
        vm.salvar()
        assertEquals(1, repo.dados.value.size)
        assertFalse(vm.state.value.concluido)
        assertTrue(vm.state.value.avisoContatos!!.contains("app de Contatos"))
        vm.dispensarAvisoContatos()
        assertNull(vm.state.value.avisoContatos); assertTrue(vm.state.value.concluido)
    }

    @Test fun cadastro_invalido_nao_abre_os_contatos() {
        val agenda = AgendaFalsa()
        val vm = formNovo(agenda, nome = "", cel = "123"); vm.alterarSalvarNosContatos(true)
        vm.salvar()
        assertTrue(agenda.abertos.isEmpty()); assertTrue(repo.dados.value.isEmpty()); assertFalse(vm.state.value.concluido)
    }

    @Test fun ficha_abre_os_contatos_com_o_que_esta_na_tela_e_sem_fechar_a_tela() {
        repo.dados.value = listOf(Cliente.novo("Bia", "21988887777", Aniversario(8, 3), id = "x"))
        val agenda = AgendaFalsa()
        val vm = FormViewModel("x", repo, SalvarCliente(repo), ExcluirCliente(repo), agenda)
        vm.salvarNosContatosAgora()
        assertEquals("Bia", agenda.abertos.single().nome)
        assertEquals(Aniversario(8, 3), agenda.abertos.single().aniversario)
        assertFalse(vm.state.value.concluido); assertNull(vm.state.value.avisoContatos)
    }

    @Test fun ficha_com_celular_invalido_avisa_e_nao_abre_os_contatos() {
        repo.dados.value = listOf(Cliente.novo("Bia", "21988887777", id = "x"))
        val agenda = AgendaFalsa()
        val vm = FormViewModel("x", repo, SalvarCliente(repo), ExcluirCliente(repo), agenda)
        vm.alterarCelular("2198")
        vm.salvarNosContatosAgora()
        assertTrue(agenda.abertos.isEmpty()); assertNotNull(vm.state.value.avisoContatos)
    }

    @Test fun ficha_sem_app_de_contatos_mostra_o_aviso_e_continua_na_tela() {
        repo.dados.value = listOf(Cliente.novo("Bia", "21988887777", id = "x"))
        val vm = FormViewModel("x", repo, SalvarCliente(repo), ExcluirCliente(repo), AgendaFalsa(ResultadoAgenda.SEM_APP_DE_CONTATOS))
        vm.salvarNosContatosAgora()
        assertTrue(vm.state.value.avisoContatos!!.contains("Contatos"))
        vm.dispensarAvisoContatos()
        assertFalse(vm.state.value.concluido)
    }
}
