package com.systekna.zion.clientes.ui

import androidx.lifecycle.SavedStateHandle
import com.systekna.zion.clientes.application.AbridorFalso
import com.systekna.zion.clientes.application.AbrirMensagem
import com.systekna.zion.clientes.application.ExcluirCliente
import com.systekna.zion.clientes.application.ExcluirClientes
import com.systekna.zion.clientes.application.FonteFalsa
import com.systekna.zion.clientes.application.ImportarContatos
import com.systekna.zion.clientes.application.ListarClientes
import com.systekna.zion.clientes.application.ListarModelos
import com.systekna.zion.clientes.application.ExcluirModelo
import com.systekna.zion.clientes.application.ModeloRepoFalso
import com.systekna.zion.clientes.application.RegistroEmMemoria
import com.systekna.zion.clientes.application.RepoFalso
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.application.SQLiteConstraintException
import com.systekna.zion.clientes.application.SalvarCliente
import com.systekna.zion.clientes.application.SalvarModelo
import com.systekna.zion.clientes.domain.AbridorWhatsApp
import com.systekna.zion.clientes.domain.AgendaDoCelular
import com.systekna.zion.clientes.domain.AppWhatsApp
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.ContatoBruto
import com.systekna.zion.clientes.domain.FonteDeContatos
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.ModeloRepository
import com.systekna.zion.clientes.domain.PedidoImagem
import com.systekna.zion.clientes.domain.ResultadoAbertura
import com.systekna.zion.clientes.domain.ResultadoAgenda
import com.systekna.zion.clientes.domain.TelefoneContato
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import com.systekna.zion.clientes.ui.form.FormViewModel
import com.systekna.zion.clientes.ui.importar.ImportarEstado
import com.systekna.zion.clientes.ui.importar.ImportarViewModel
import com.systekna.zion.clientes.ui.lista.ListaViewModel
import com.systekna.zion.clientes.ui.modelos.ModelosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

/**
 * 0.5.1: nenhum fluxo pode fechar o app. Cada teste faz a camada de baixo lançar (SQLite, E/S, Intent, falta de classe do R8) e
 * confere duas coisas: (1) nenhuma exceção chegou ao UncaughtExceptionHandler, que é o que fecha o app;
 * (2) o erro foi ao registro e a tela ficou utilizável. Sem `reportar` o app também não pode fechar.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FluxosSemFecharOAppTest {
    private val quedas = mutableListOf<Throwable>()
    private var antigo: Thread.UncaughtExceptionHandler? = null
    private val registro = RegistroEmMemoria()
    private val reportar = ReportarErro(registro, "0.5.1", 8)

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        antigo = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> quedas += e }
    }

    @After fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(antigo)
        Dispatchers.resetMain()
        assertTrue("o app teria fechado: $quedas", quedas.isEmpty())
    }

    private class RepoQueFalha(val base: RepoFalso = RepoFalso(), val erro: () -> Throwable = { SQLiteConstraintException("UNIQUE constraint failed: clientes.chave_celular (code 2067)") }) : ClienteRepository by base {
        override suspend fun inserir(cliente: Cliente) { throw erro() }
        override suspend fun excluir(id: String) { throw erro() }
        override suspend fun excluirVarios(ids: Collection<String>): Int { throw erro() }
        override suspend fun buscarPorChave(chave: String): Cliente? { throw erro() }
    }

    // --- importar contatos
    @Test fun importar_com_a_agenda_lancando_vira_estado_de_erro_registrado_e_sem_dados_na_tela() {
        val fonte = object : FonteDeContatos { override suspend fun lerContatos(): List<ContatoBruto> = throw IllegalStateException("contato Maria 11912345678 corrompido") }
        for (rep in listOf(reportar, null)) {
            val vm = ImportarViewModel(ImportarContatos(fonte, RepoFalso()), rep)
            vm.importar()
            val e = vm.estado.value as ImportarEstado.Erro
            assertFalse("a tela não pode mostrar a mensagem crua: ${e.mensagem}", e.mensagem.contains("Maria") || e.mensagem.contains("9123"))
        }
        assertEquals("IllegalStateException", (ImportarViewModel(ImportarContatos(fonte, RepoFalso()), reportar).also { it.importar() }.estado.value as ImportarEstado.Erro).tipo)
        assertTrue(registro.itens.all { it.origem == "Importar contatos" && it.tratado && !it.mensagem.contains("9123") })
    }

    @Test fun importar_com_SQLiteConstraint_na_gravacao_nao_fecha() {
        val fonte = FonteFalsa(listOf(ContatoBruto("Ana", listOf(TelefoneContato("(11) 91234-5678", true)))))
        val vm = ImportarViewModel(ImportarContatos(fonte, RepoQueFalha(erro = { SQLiteConstraintException("UNIQUE constraint failed: clientes.chave_celular (code 2067)") }).also { }), reportar)
        vm.importar()
        assertTrue(vm.estado.value is ImportarEstado.Erro)
    }

    @Test fun importar_sem_permissao_no_meio_do_caminho_volta_ao_pedido() {
        val fonte = object : FonteDeContatos { override suspend fun lerContatos(): List<ContatoBruto> = throw SecurityException("READ_CONTACTS") }
        val vm = ImportarViewModel(ImportarContatos(fonte, RepoFalso()), reportar)
        vm.importar()
        assertEquals(ImportarEstado.Negada(definitivo = true), vm.estado.value)
        assertNull("permissão negada não é o diálogo de erro", reportar.visivel.value)
        assertEquals(1, registro.itens.size) // mas fica no registro
    }

    @Test fun importar_com_classe_removida_pelo_R8_nao_fecha() {
        val fonte = object : FonteDeContatos { override suspend fun lerContatos(): List<ContatoBruto> = throw NoClassDefFoundError("a.b.C") }
        val vm = ImportarViewModel(ImportarContatos(fonte, RepoFalso()), reportar)
        vm.importar()
        assertTrue(vm.estado.value is ImportarEstado.Erro)
    }

    // --- salvar nos contatos do celular
    private class AgendaQueLanca : AgendaDoCelular { override fun abrirCadastro(cliente: Cliente): ResultadoAgenda = throw SecurityException("sem permissão") }

    @Test fun salvar_nos_contatos_pela_ficha_com_Intent_lancando_nao_fecha_e_avisa() {
        val repo = RepoFalso()
        val vm = FormViewModel(null, repo, SalvarCliente(repo), ExcluirCliente(repo), AgendaQueLanca(), reportar)
        vm.alterarNome("Ana"); vm.alterarCelular("11912345678")
        vm.salvarNosContatosAgora()
        assertNotNull(vm.state.value.avisoContatos)
        assertFalse("o aviso não traz dado do cliente", vm.state.value.avisoContatos!!.contains("Ana"))
        assertEquals("Salvar nos contatos do celular", registro.itens.single().origem)
        assertNotNull(reportar.visivel.value)
    }

    @Test fun cadastro_com_salvar_nos_contatos_e_Intent_lancando_salva_o_cliente_e_avisa() {
        val repo = RepoFalso()
        val vm = FormViewModel(null, repo, SalvarCliente(repo), ExcluirCliente(repo), AgendaQueLanca(), reportar)
        vm.alterarNome("Ana"); vm.alterarCelular("11912345678"); vm.alterarSalvarNosContatos(true)
        vm.salvar()
        assertEquals("o cliente foi salvo mesmo assim", 1, repo.dados.value.size)
        assertTrue(vm.state.value.salvoComAviso)
        assertFalse(vm.state.value.salvando)
    }

    @Test fun salvar_cliente_com_banco_lancando_destrava_a_tela() {
        val repo = RepoQueFalha()
        val vm = FormViewModel(null, repo, SalvarCliente(repo), ExcluirCliente(repo), null, reportar)
        vm.alterarNome("Ana"); vm.alterarCelular("11912345678")
        vm.salvar()
        assertFalse("botão Salvar não pode ficar travado", vm.state.value.salvando)
        assertFalse(vm.state.value.concluido)
        assertEquals("UNIQUE constraint failed: clientes.chave_celular", registro.itens.single().mensagem)
    }

    @Test fun excluir_cliente_na_ficha_com_banco_lancando_nao_fecha() {
        val repo = RepoQueFalha(); repo.base.dados.value = listOf(Cliente.novo("Ana", "11912345678", id = "a"))
        val vm = FormViewModel("a", repo, SalvarCliente(repo), ExcluirCliente(repo), null, reportar)
        vm.excluir()
        assertFalse(vm.state.value.concluido)
        assertEquals(1, registro.itens.size)
    }

    @Test fun abrir_ficha_com_banco_lancando_nao_fecha() {
        val repo = object : ClienteRepository by RepoFalso() { override suspend fun buscarPorId(id: String): Cliente? = throw IllegalStateException("db fechado") }
        val vm = FormViewModel("a", repo, SalvarCliente(repo), ExcluirCliente(repo), null, reportar)
        assertTrue(vm.state.value.naoEncontrado)
        assertFalse(vm.state.value.carregando)
    }

    // --- exclusão em lote
    @Test fun exclusao_em_lote_com_banco_lancando_mantem_a_selecao_e_mostra_erro_curto() {
        val repo = RepoQueFalha(); repo.base.dados.value = listOf(Cliente.novo("Ana", "11912345678", id = "a"))
        val vm = ListaViewModel(ListarClientes(repo), ExcluirCliente(repo), ExcluirClientes(repo), reportar)
        vm.entrarSelecao("a")
        vm.excluirSelecionados()
        assertEquals("Não foi possível excluir. Nenhum cliente foi removido.", vm.erroExclusao.value)
        assertEquals(setOf("a"), vm.selecionados.value)
        assertTrue(vm.modoSelecao.value)
        assertEquals("Excluir clientes em lote", registro.itens.single().origem)
    }

    @Test fun exclusao_em_lote_com_Error_do_sistema_tambem_nao_fecha() {
        val repo = RepoQueFalha(erro = { NoClassDefFoundError("x") }); repo.base.dados.value = listOf(Cliente.novo("Ana", "11912345678", id = "a"))
        val vm = ListaViewModel(ListarClientes(repo), ExcluirCliente(repo), ExcluirClientes(repo))
        vm.entrarSelecao("a")
        vm.excluirSelecionados()
        assertNotNull(vm.erroExclusao.value)
    }

    @Test fun exclusao_individual_com_banco_lancando_nao_fecha() {
        val repo = RepoQueFalha()
        val vm = ListaViewModel(ListarClientes(repo), ExcluirCliente(repo), null, reportar)
        vm.excluir(Cliente.novo("Ana", "11912345678", id = "a"))
        assertEquals(1, registro.itens.size)
    }

    // --- modelos com imagem
    private class ModeloRepoQueLanca(val base: ModeloRepoFalso = ModeloRepoFalso()) : ModeloRepository by base {
        override suspend fun inserir(modelo: ModeloMensagem) { throw SQLiteConstraintException("NOT NULL constraint failed: modelos_mensagem.titulo (code 1299)") }
        override suspend fun excluir(id: String) { throw IllegalStateException("db") }
    }

    @Test fun salvar_modelo_com_banco_lancando_nao_fecha_e_mantem_a_edicao() {
        val repo = ModeloRepoQueLanca()
        val vm = ModelosViewModel(ListarModelos(repo), SalvarModelo(repo), ExcluirModelo(repo), null, reportar)
        vm.novo(); vm.alterarTitulo("Promo"); vm.alterarCorpo("Oi {nome}")
        vm.salvar()
        assertNotNull("a edição continua aberta para tentar de novo", vm.edicao.value)
        assertEquals("Modelo com imagem", registro.itens.single().origem)
        assertFalse(registro.itens.single().mensagem.contains("Promo"))
    }

    @Test fun excluir_modelo_com_banco_lancando_nao_fecha() {
        val repo = ModeloRepoQueLanca()
        val vm = ModelosViewModel(ListarModelos(repo), SalvarModelo(repo), ExcluirModelo(repo))
        vm.excluir(ModeloMensagem.novo("t", "c"))
    }

    // --- WhatsApp
    private class AbridorQueLanca : AbridorWhatsApp {
        override fun abrir(url: String): ResultadoAbertura = throw IllegalArgumentException("uri $url")
        override fun instalados() = listOf(AppWhatsApp.WHATSAPP)
        override fun abrirComImagem(pedido: PedidoImagem): ResultadoAbertura = throw SecurityException("Permission Denial")
    }

    private fun envio(rep: ReportarErro?, repo: RepoFalso = RepoFalso().also { it.dados.value = listOf(Cliente.novo("Ana", "11912345678", id = "a"), Cliente.novo("Bia", "11922223333", id = "b")) }) =
        EnvioViewModel(SavedStateHandle(), ListarModelos(ModeloRepoFalso()), repo, AbrirMensagem(repo, AbridorQueLanca(), com.systekna.zion.clientes.application.ArquivosFalsos()), null, rep) to repo

    @Test fun envio_individual_sem_imagem_com_abridor_lancando_nao_fecha() {
        val (vm, repo) = envio(reportar)
        vm.abrirIndividual(repo.dados.value[0], "Oi")
        assertEquals("Enviar pelo WhatsApp", registro.itens.single().origem)
    }

    @Test fun envio_individual_com_imagem_com_abridor_lancando_nao_fecha() {
        val (vm, repo) = envio(reportar)
        vm.abrirIndividual(repo.dados.value[0], "Oi", imagem = "/x/y.jpg")
        assertEquals("Enviar pelo WhatsApp com imagem", registro.itens.single().origem)
    }

    @Test fun fila_com_abridor_lancando_nao_fecha_em_nenhum_passo() {
        val (vm, repo) = envio(reportar)
        vm.iniciarFila(listOf("a", "b"), "Oi {primeiro_nome}") { }
        vm.abrirAtual(); vm.proximo(); vm.pular()
        assertTrue(registro.itens.all { it.origem == "Fila de envio do WhatsApp" })
        assertTrue(registro.itens.isNotEmpty())
        // sem reportar também não fecha
        val (vm2, _) = envio(null, repo)
        vm2.iniciarFila(listOf("a", "b"), "Oi") { }
    }
}
