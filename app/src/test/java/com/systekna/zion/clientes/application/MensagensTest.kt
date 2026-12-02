package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.AbridorWhatsApp
import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.Mensagem
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.ModeloRepository
import com.systekna.zion.clientes.domain.ResultadoAbertura
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ModeloRepoFalso : ModeloRepository {
    val dados = MutableStateFlow<List<ModeloMensagem>>(emptyList())
    override fun observarTodos(): Flow<List<ModeloMensagem>> = dados
    override suspend fun buscarPorId(id: String) = dados.value.firstOrNull { it.id == id }
    override suspend fun inserir(modelo: ModeloMensagem) { dados.value = dados.value + modelo }
    override suspend fun atualizar(modelo: ModeloMensagem) { dados.value = dados.value.map { if (it.id == modelo.id) modelo else it } }
    override suspend fun excluir(id: String) { dados.value = dados.value.filterNot { it.id == id } }
}

class AbridorFalso(var resultado: ResultadoAbertura = ResultadoAbertura.ABERTO) : AbridorWhatsApp {
    val urls = mutableListOf<String>()
    val pedidos = mutableListOf<com.systekna.zion.clientes.domain.PedidoImagem>()
    var instalados: List<com.systekna.zion.clientes.domain.AppWhatsApp> = listOf(com.systekna.zion.clientes.domain.AppWhatsApp.WHATSAPP)
    override fun abrir(url: String): ResultadoAbertura { urls += url; return resultado }
    override fun instalados() = instalados
    override fun abrirComImagem(pedido: com.systekna.zion.clientes.domain.PedidoImagem): ResultadoAbertura { pedidos += pedido; return resultado }
}

private val T0 = Instant.parse("2026-12-02T10:00:00Z")
private val T1 = Instant.parse("2026-12-03T10:00:00Z")

class ModelosCrudTest {
    private val repo = ModeloRepoFalso()

    @Test fun cria_lista_ordenado_edita_e_exclui() = runBlocking<Unit> {
        val salvar = SalvarModelo(repo) { T0 }
        val b = (salvar(null, "  banana ", " Oi {nome} ") as ResultadoSalvarModelo.Sucesso).modelo
        salvar(null, "Abacate", "Texto")
        assertEquals("banana", b.titulo); assertEquals("Oi {nome}", b.corpo)  // aparado
        assertEquals(listOf("Abacate", "banana"), ListarModelos(repo)().first().map { it.titulo })

        val editar = SalvarModelo(repo) { T1 }
        val e = (editar(b.id, "Banana", "Novo corpo") as ResultadoSalvarModelo.Sucesso).modelo
        assertEquals(b.id, e.id); assertEquals(T0.toString(), e.criadoEm); assertEquals(T1.toString(), e.atualizadoEm)
        assertEquals(2, repo.dados.value.size)
        assertEquals("Novo corpo", repo.buscarPorId(b.id)!!.corpo)

        ExcluirModelo(repo)(b.id)
        assertEquals(listOf("Abacate"), repo.dados.value.map { it.titulo })
    }

    @Test fun rejeita_titulo_e_corpo_vazios_sem_gravar() = runBlocking<Unit> {
        val r = SalvarModelo(repo)(null, "  ", "") as ResultadoSalvarModelo.Invalido
        assertEquals("Informe o título", r.erroTitulo); assertEquals("Escreva o texto da mensagem", r.erroCorpo)
        assertTrue(repo.dados.value.isEmpty())
    }

    @Test fun rejeita_texto_acima_do_limite() = runBlocking<Unit> {
        val r = SalvarModelo(repo)(null, "t".repeat(ModeloMensagem.TITULO_MAX + 1), "c".repeat(ModeloMensagem.CORPO_MAX + 1)) as ResultadoSalvarModelo.Invalido
        assertTrue(r.erroTitulo != null && r.erroCorpo != null)
    }

    @Test fun editar_id_inexistente_cria_novo() = runBlocking<Unit> {
        val r = SalvarModelo(repo)("nao-existe", "T", "C") as ResultadoSalvarModelo.Sucesso
        assertEquals(1, repo.dados.value.size); assertEquals(r.modelo, repo.dados.value.single())
    }

    @Test fun modelos_iniciais_sao_tres_sem_emoji_e_usam_so_variaveis_conhecidas() {
        assertEquals(listOf("Aniversário", "Lembrete de horário", "Promoção"), ModeloMensagem.INICIAIS.map { it.second })
        val conhecidas = setOf("nome", "primeiro_nome", "aniversario")
        ModeloMensagem.INICIAIS.forEach { (_, _, corpo) ->
            assertTrue(corpo.all { it.code < 0x2190 })  // só texto latino/pontuação, sem emoji
            Regex("""\{([a-z_]+)\}""").findAll(corpo).forEach { assertTrue(it.groupValues[1] in conhecidas) }
        }
    }
}

class AbrirMensagemTest {
    private val repo = RepoFalso()
    private val abridor = AbridorFalso()
    private val cliente = Cliente.novo("Maria Souza", "11912345678", Aniversario(2, 12), T0, id = "c1")
    private fun caso() = AbrirMensagem(repo, abridor) { LocalDate.of(2026, 12, 2) }

    @Test fun abre_com_texto_renderizado_e_registra_so_a_data() = runBlocking<Unit> {
        repo.inserir(cliente)
        val r = caso().comModelo(cliente, "Oi {primeiro_nome}, {aniversario}!")
        assertEquals(ResultadoAbertura.ABERTO, r)
        assertEquals("https://wa.me/5511912345678?text=Oi%20Maria%2C%2002%2F12%21", abridor.urls.single())
        val salvo = repo.buscarPorId("c1")!!
        assertEquals("2026-12-02", salvo.ultimaMensagem)
        assertEquals(cliente.atualizadoEm, salvo.atualizadoEm)       // registrar não é "editar"
        assertTrue(!salvo.toString().contains("Oi Maria"))  // o texto não é guardado em lugar nenhum do cliente
    }

    @Test fun sem_whatsapp_nao_registra_nada() = runBlocking<Unit> {
        repo.inserir(cliente)
        abridor.resultado = ResultadoAbertura.SEM_WHATSAPP
        assertEquals(ResultadoAbertura.SEM_WHATSAPP, caso().comTexto(cliente, "Oi"))
        assertNull(repo.buscarPorId("c1")!!.ultimaMensagem)
    }

    @Test fun texto_acima_do_limite_nao_abre_e_nao_registra() = runBlocking<Unit> {
        repo.inserir(cliente)
        assertEquals(ResultadoAbertura.TEXTO_LONGO, caso().comTexto(cliente, "a".repeat(Mensagem.LIMITE + 1)))
        assertTrue(abridor.urls.isEmpty()); assertNull(repo.buscarPorId("c1")!!.ultimaMensagem)
        assertEquals(ResultadoAbertura.ABERTO, caso().comTexto(cliente, "a".repeat(Mensagem.LIMITE)))
    }

    @Test fun modelo_que_expande_alem_do_limite_tambem_e_barrado() = runBlocking<Unit> {
        val longo = cliente.copy(nome = "N".repeat(500))
        assertEquals(ResultadoAbertura.TEXTO_LONGO, caso().comModelo(longo, "{nome}{nome}{nome}{nome}{nome}"))
    }

    @Test fun celular_invalido_falha_sem_abrir() = runBlocking<Unit> {
        val ruim = cliente.copy(celular = "11812345678")
        assertEquals(ResultadoAbertura.FALHA, caso().comTexto(ruim, "Oi"))
        assertTrue(abridor.urls.isEmpty())
    }
}
