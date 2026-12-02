package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.ContatoBruto
import com.systekna.zion.clientes.domain.FonteDeContatos
import com.systekna.zion.clientes.domain.TelefoneContato
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.UUID

class RepoFalso : ClienteRepository {
    val dados = MutableStateFlow<List<Cliente>>(emptyList())
    override fun observarTodos(): Flow<List<Cliente>> = dados
    override suspend fun buscarPorId(id: String) = dados.value.firstOrNull { it.id == id }
    override suspend fun buscarPorChave(chave: String) = dados.value.firstOrNull { it.chaveCelular == chave }
    override suspend fun chavesExistentes() = dados.value.map { it.chaveCelular }.toSet()
    override suspend fun inserir(cliente: Cliente) { dados.value = dados.value + cliente }
    override suspend fun atualizar(cliente: Cliente) { dados.value = dados.value.map { if (it.id == cliente.id) cliente else it } }
    override suspend fun excluir(id: String) { dados.value = dados.value.filterNot { it.id == id } }
    override suspend fun excluirVarios(ids: Collection<String>): Int {
        val alvo = ids.toSet()
        val antes = dados.value.size
        dados.value = dados.value.filterNot { it.id in alvo }
        return antes - dados.value.size
    }
    override suspend fun registrarUltimaMensagem(id: String, dataIso: String) {
        dados.value = dados.value.map { if (it.id == id) it.copy(ultimaMensagem = dataIso) else it }
    }
}

class FonteFalsa(private val contatos: List<ContatoBruto>) : FonteDeContatos {
    override suspend fun lerContatos() = contatos
}

private val T0 = Instant.parse("2026-12-02T10:00:00Z")
private val T1 = Instant.parse("2026-12-03T11:30:00Z")

class ImportarContatosTest {
    @Test fun importa_dedupica_e_conta_sem_telefone() = runBlocking<Unit> {
        val repo = RepoFalso()
        repo.inserir(Cliente.novo("Ana Existente", "11912345678", agora = T0))
        val fonte = FonteFalsa(listOf(
            ContatoBruto("Ana", listOf(TelefoneContato("+55 (11) 91234-5678", true))),            // já existe
            ContatoBruto("Bia", listOf(TelefoneContato("(21) 3333-4444", false), TelefoneContato("(21) 98888-7777", true)), "--03-08"),
            ContatoBruto("Caio", listOf(TelefoneContato("(31) 97777-1111", true)), "1985-10-20"),
            ContatoBruto("Caio duplicado", listOf(TelefoneContato("31 97777-1111", true))),       // duplicado no lote
            ContatoBruto("Sem fone", emptyList()),
            ContatoBruto("Vazio", listOf(TelefoneContato("---", false))),
        ))
        val r = ImportarContatos(fonte, repo) { T1 }()
        assertEquals(2, r.importados)
        assertEquals(2, r.jaExistiam)
        assertEquals(2, r.semTelefone)
        val bia = repo.dados.value.first { it.nome == "Bia" }
        assertEquals("21988887777", bia.celular)          // preferiu o tipo mobile
        assertEquals(Aniversario(8, 3), bia.aniversario)  // sem ano
        assertEquals(Aniversario(20, 10, 1985), repo.dados.value.first { it.nome == "Caio" }.aniversario)
        assertEquals(T1.toString(), bia.criadoEm)
        UUID.fromString(bia.id) // id é UUID válido
    }

    @Test fun reimportar_nao_duplica() = runBlocking<Unit> {
        val repo = RepoFalso()
        val uc = ImportarContatos(FonteFalsa(listOf(ContatoBruto("Ana", listOf(TelefoneContato("11 91234-5678", true))))), repo)
        assertEquals(1, uc().importados)
        val segunda = uc()
        assertEquals(0, segunda.importados)
        assertEquals(1, segunda.jaExistiam)
        assertEquals(1, repo.dados.value.size)
    }

    @Test fun contato_sem_nome_usa_o_numero() = runBlocking<Unit> {
        val repo = RepoFalso()
        ImportarContatos(FonteFalsa(listOf(ContatoBruto(" ", listOf(TelefoneContato("11912345678", true))))), repo)()
        assertEquals("(11) 91234-5678", repo.dados.value.single().nome)
    }
}

class SalvarClienteTest {
    @Test fun cria_cliente_valido_com_uuid_e_timestamps() = runBlocking<Unit> {
        val repo = RepoFalso()
        val r = SalvarCliente(repo) { T0 }(null, "  Maria ", "(11) 91234-5678", Aniversario(1, 2, 1990)) as ResultadoSalvar.Sucesso
        val c = r.cliente
        assertEquals("Maria", c.nome)
        assertEquals("11912345678", c.celular)
        assertEquals(T0.toString(), c.criadoEm)
        assertEquals(c.criadoEm, c.atualizadoEm)
        UUID.fromString(c.id)
        assertEquals(1, repo.dados.value.size)
    }

    @Test fun atualiza_mantendo_id_e_criadoEm() = runBlocking<Unit> {
        val repo = RepoFalso()
        val criado = (SalvarCliente(repo) { T0 }(null, "Maria", "11912345678", null) as ResultadoSalvar.Sucesso).cliente
        val editado = (SalvarCliente(repo) { T1 }(criado.id, "Maria Silva", "11912345678", Aniversario(5, 5)) as ResultadoSalvar.Sucesso).cliente
        assertEquals(criado.id, editado.id)
        assertEquals(T0.toString(), editado.criadoEm)
        assertEquals(T1.toString(), editado.atualizadoEm)
        assertEquals(1, repo.dados.value.size)
        assertEquals("Maria Silva", repo.dados.value.single().nome)
    }

    @Test fun nome_e_celular_obrigatorios() = runBlocking<Unit> {
        val r = SalvarCliente(RepoFalso())(null, " ", "", null) as ResultadoSalvar.Invalido
        assertEquals("Informe o nome", r.erroNome)
        assertEquals("Informe o celular", r.erroCelular)
    }

    @Test fun celular_invalido() = runBlocking<Unit> {
        val r = SalvarCliente(RepoFalso())(null, "Ana", "123", null) as ResultadoSalvar.Invalido
        assertNull(r.erroNome)
        assertTrue(r.erroCelular!!.startsWith("Celular inválido"))
    }

    @Test fun impede_celular_duplicado_em_outro_cliente() = runBlocking<Unit> {
        val repo = RepoFalso()
        val salvar = SalvarCliente(repo)
        salvar(null, "Ana", "11912345678", null)
        val outro = (salvar(null, "Bia", "11988887777", null) as ResultadoSalvar.Sucesso).cliente
        val r = salvar(outro.id, "Bia", "+55 (11) 91234-5678", null) as ResultadoSalvar.Invalido
        assertTrue(r.erroCelular!!.contains("Ana"))
        assertNotEquals(null, repo.buscarPorId(outro.id))
    }

    @Test fun editar_o_proprio_cliente_com_mesmo_celular_e_permitido() = runBlocking<Unit> {
        val repo = RepoFalso()
        val c = (SalvarCliente(repo)(null, "Ana", "11912345678", null) as ResultadoSalvar.Sucesso).cliente
        assertTrue(SalvarCliente(repo)(c.id, "Ana B", "(11) 91234-5678", null) is ResultadoSalvar.Sucesso)
    }
}

class ListarEExcluirTest {
    @Test fun busca_por_nome_sem_acento_e_por_celular_ordenado() = runBlocking<Unit> {
        val repo = RepoFalso()
        repo.inserir(Cliente.novo("Zélia", "11911112222", agora = T0))
        repo.inserir(Cliente.novo("André", "21933334444", agora = T0))
        val listar = ListarClientes(repo)
        assertEquals(listOf("André", "Zélia"), listar().first().map { it.nome })
        assertEquals(listOf("Zélia"), listar("zelia").first().map { it.nome })
        assertEquals(listOf("André"), listar("(21) 9333").first().map { it.nome })
        assertTrue(listar("xyz").first().isEmpty())
    }

    @Test fun exclui_cliente() = runBlocking<Unit> {
        val repo = RepoFalso()
        val c = Cliente.novo("Ana", "11912345678", agora = T0)
        repo.inserir(c)
        ExcluirCliente(repo)(c.id)
        assertTrue(repo.dados.value.isEmpty())
    }
}
