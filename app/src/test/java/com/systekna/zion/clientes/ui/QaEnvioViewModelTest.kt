package com.systekna.zion.clientes.ui

import androidx.lifecycle.SavedStateHandle
import com.systekna.zion.clientes.application.AbridorFalso
import com.systekna.zion.clientes.application.AbrirMensagem
import com.systekna.zion.clientes.application.ListarModelos
import com.systekna.zion.clientes.application.ModeloRepoFalso
import com.systekna.zion.clientes.application.RepoFalso
import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ResultadoAbertura
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/**
 * QA (Thiago): a fila no EnvioViewModel com fakes. Prova que cada abertura exige uma chamada
 * explícita (toque), que a fila sobrevive a recriação via SavedStateHandle e que apagar cliente
 * ou modelo no meio não derruba a fila.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QaEnvioViewModelTest {
    private val repo = RepoFalso()
    private val abridor = AbridorFalso()
    private val modelos = ModeloRepoFalso()

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun cli(id: String, cel: String = "11912345678", aniv: Aniversario? = null) =
        Cliente.novo("Nome $id", cel, aniv, id = id)

    private fun vm(estado: SavedStateHandle = SavedStateHandle()) = EnvioViewModel(
        estado, ListarModelos(modelos), repo, AbrirMensagem(repo, abridor) { LocalDate.of(2026, 12, 2) },
    )

    private fun semear(vararg ids: String) { repo.dados.value = ids.map { cli(it, "119${(1000000 + it.hashCode().mod(8999999))}") } }

    @Test fun iniciar_abre_so_o_primeiro_e_nunca_o_segundo_sozinho() {
        semear("a", "b", "c")
        val v = vm(); var iniciou = false
        v.iniciarFila(listOf("a", "b", "c"), "Oi {primeiro_nome}") { iniciou = true }
        assertTrue(iniciou)
        assertEquals(1, abridor.urls.size)
        assertTrue(abridor.urls[0].contains("Oi%20Nome"))
        assertTrue(v.fila.value!!.aberto); assertEquals(0, v.fila.value!!.indice)
        // nada mais acontece sem um toque
        assertEquals(1, abridor.urls.size)
    }

    @Test fun cada_proximo_abre_exatamente_um_cliente() {
        semear("a", "b", "c")
        val v = vm(); v.iniciarFila(listOf("a", "b", "c"), "x") {}
        v.proximo(); assertEquals(2, abridor.urls.size)
        v.proximo(); assertEquals(3, abridor.urls.size)
        v.proximo(); assertEquals(3, abridor.urls.size)    // fim: encerra sem abrir
        assertTrue(v.fila.value!!.encerrada)
        assertEquals(3, repo.dados.value.count { it.ultimaMensagem == "2026-12-02" })
    }

    @Test fun pular_abre_o_seguinte_ao_pulado_e_o_pulado_nao_recebe_data() {
        semear("a", "b", "c")
        val v = vm(); v.iniciarFila(listOf("a", "b", "c"), "x") {}
        v.pular()
        assertEquals(2, abridor.urls.size)
        assertNull(repo.dados.value.first { it.id == "b" }.ultimaMensagem)
        assertEquals("c", v.fila.value!!.atualId); assertEquals(1, v.fila.value!!.pulados)
    }

    @Test fun parar_nao_abre_nada_e_proximo_depois_de_parar_nao_abre() {
        semear("a", "b")
        val v = vm(); v.iniciarFila(listOf("a", "b"), "x") {}
        v.parar(); v.proximo(); v.pular()
        assertEquals(1, abridor.urls.size)
        assertTrue(v.fila.value!!.parada)
        v.concluir(); assertNull(v.fila.value)
    }

    @Test fun fila_de_um_cliente_so_conclui() {
        semear("a")
        val v = vm(); v.iniciarFila(listOf("a"), "x") {}
        v.proximo(); assertEquals(1, abridor.urls.size); assertTrue(v.fila.value!!.encerrada)
    }

    @Test fun sobrevive_a_recriacao_do_viewmodel_pelo_savedstatehandle() {
        semear("a", "b", "c")
        val estado = SavedStateHandle()
        val v1 = vm(estado); v1.iniciarFila(listOf("a", "b", "c"), "Oi {nome}") {}
        v1.proximo()                                   // em "b", aberto
        val v2 = vm(estado)                            // rotação / morte do processo
        val f = v2.fila.value!!
        assertEquals(1, f.indice); assertTrue(f.aberto); assertEquals(2, f.abertos); assertEquals("Oi {nome}", f.corpo)
        assertEquals(2, abridor.urls.size)             // recriar não reabre o WhatsApp
        v2.concluir(); assertNull(vm(estado).fila.value)  // concluir limpa o estado salvo
    }

    @Test fun whatsapp_ausente_na_largada_nao_cria_fila_e_avisa() {
        semear("a", "b")
        abridor.resultado = ResultadoAbertura.SEM_WHATSAPP
        val v = vm(); var iniciou = false
        v.iniciarFila(listOf("a", "b"), "x") { iniciou = true }
        assertTrue(!iniciou); assertNull(v.fila.value)
        assertTrue(v.aviso.value!!.contains("WhatsApp não está instalado"))
        assertNull(repo.dados.value.first().ultimaMensagem)
    }

    @Test fun falha_no_meio_da_fila_mantem_o_cliente_atual_para_tentar_de_novo() {
        semear("a", "b")
        val v = vm(); v.iniciarFila(listOf("a", "b"), "x") {}
        abridor.resultado = ResultadoAbertura.SEM_WHATSAPP
        v.proximo()
        assertNotNull(v.aviso.value)
        assertEquals("b", v.fila.value!!.atualId); assertTrue(!v.fila.value!!.aberto)
        abridor.resultado = ResultadoAbertura.ABERTO
        v.dispensarAviso(); v.abrirAtual()
        assertTrue(v.fila.value!!.aberto); assertEquals(3, abridor.urls.size)  // a + tentativa que falhou + retentativa
    }

    @Test fun cliente_excluido_com_fila_ativa_e_pulado_sem_travar() {
        semear("a", "b", "c")
        val v = vm(); v.iniciarFila(listOf("a", "b", "c"), "x") {}
        repo.dados.value = repo.dados.value.filterNot { it.id == "b" }
        v.proximo()
        assertEquals("c", v.fila.value!!.atualId); assertTrue(v.fila.value!!.aberto)
        assertEquals(1, v.fila.value!!.pulados); assertEquals(2, abridor.urls.size)
    }

    @Test fun todos_os_restantes_excluidos_encerra_a_fila_sem_abrir() {
        semear("a", "b", "c")
        val v = vm(); v.iniciarFila(listOf("a", "b", "c"), "x") {}
        repo.dados.value = repo.dados.value.filter { it.id == "a" }
        v.proximo()
        assertTrue(v.fila.value!!.encerrada); assertEquals(1, abridor.urls.size); assertEquals(2, v.fila.value!!.pulados)
    }

    @Test fun cliente_atual_excluido_a_ui_mostra_fallback_sem_nome() {
        semear("a", "b")
        val v = vm(); v.iniciarFila(listOf("a", "b"), "x") {}
        repo.dados.value = emptyList()
        val ui = kotlinx.coroutines.runBlocking { v.filaUi.first { it != null } }
        assertNull(ui!!.atualNome); assertNull(ui.proximoNome)
    }

    @Test fun modelo_excluido_com_fila_ativa_nao_afeta_a_fila_o_corpo_ja_esta_copiado() {
        semear("a", "b")
        modelos.dados.value = listOf(com.systekna.zion.clientes.domain.ModeloMensagem.novo("M", "Oi {nome}"))
        val v = vm(); v.iniciarFila(listOf("a", "b"), modelos.dados.value[0].corpo) {}
        modelos.dados.value = emptyList()
        v.proximo()
        assertEquals(2, abridor.urls.size); assertTrue(abridor.urls[1].contains("Oi%20Nome%20b"))
    }

    @Test fun celular_invalido_no_meio_da_fila_avisa_e_permanece_no_cliente() {
        repo.dados.value = listOf(cli("a"), cli("b", cel = "123"))
        val v = vm(); v.iniciarFila(listOf("a", "b"), "x") {}
        v.proximo()
        assertTrue(v.aviso.value!!.contains("Confira o celular"))
        assertEquals("b", v.fila.value!!.atualId); assertTrue(!v.fila.value!!.aberto)
    }
}
