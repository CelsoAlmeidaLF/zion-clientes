package com.systekna.zion.clientes.ui

import com.systekna.zion.clientes.application.ConsultarDiagnostico
import com.systekna.zion.clientes.application.RegistroEmMemoria
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.BloqueioRepositorio
import com.systekna.zion.clientes.domain.LeitorAparelho
import com.systekna.zion.clientes.domain.LeitorVersao
import com.systekna.zion.clientes.domain.VersaoApp
import com.systekna.zion.clientes.ui.diagnostico.ErrosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** Tela Registro de erros (0.5.1): lista, detalhe, apagar com confirmação e o aviso de queda sendo "visto". */
@OptIn(ExperimentalCoroutinesApi::class)
class ErrosViewModelTest {
    private val registro = RegistroEmMemoria()
    private val reportar = ReportarErro(registro, "0.5.1", 8)
    private val consultar = ConsultarDiagnostico(
        registro,
        object : LeitorVersao { override fun ler() = VersaoApp("0.5.1", 8) },
        object : LeitorAparelho { override fun modelo() = "Pixel 7"; override fun api() = 35 },
        object : BloqueioRepositorio { override fun ler() = EstadoBloqueio(); override fun salvar(estado: EstadoBloqueio) {} },
    )
    private val io = UnconfinedTestDispatcher()

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun vm(ultimo: Boolean = false) = ErrosViewModel(consultar, reportar, ultimo, io)

    @Test fun carrega_registros_situacao_e_marca_a_queda_como_vista() {
        reportar.queda("main", IllegalStateException("x"))
        reportar.tratado("Exportar clientes", "f", RuntimeException("y"))
        assertTrue(registro.quedaPendente())
        val ui = vm().ui.value
        assertFalse(ui.carregando)
        assertEquals(2, ui.registros.size)
        assertEquals("Pixel 7", ui.situacao?.aparelho)
        assertFalse("abrir a tela é ver o aviso", registro.quedaPendente())
    }

    @Test fun ver_detalhes_do_dialogo_abre_o_registro_mais_recente() {
        reportar.tratado("Importar contatos", "f", RuntimeException("a"))
        reportar.tratado("Exportar clientes", "f", IllegalStateException("b"))
        assertEquals("Exportar clientes", vm(ultimo = true).ui.value.detalhe?.origem)
        assertNull(vm(ultimo = false).ui.value.detalhe)
    }

    @Test fun abrir_e_fechar_detalhe_e_textos_para_copiar() {
        reportar.tratado("Backup local", "f", RuntimeException("a"))
        val v = vm()
        val r = v.ui.value.registros.single()
        v.abrir(r); assertEquals(r, v.ui.value.detalhe)
        assertTrue(v.textoUm(r).contains("Onde: Backup local")); assertTrue(v.textoTudo().contains("Registros: 1"))
        v.fecharDetalhe(); assertNull(v.ui.value.detalhe)
    }

    @Test fun apagar_tudo_pede_confirmacao_e_cancelar_nao_apaga() {
        reportar.tratado("Backup local", "f", RuntimeException("a"))
        val v = vm()
        v.pedirApagar(); assertTrue(v.ui.value.confirmandoApagar)
        v.cancelarApagar(); assertFalse(v.ui.value.confirmandoApagar); assertEquals(1, registro.itens.size)
        v.pedirApagar(); v.apagarTudo()
        assertTrue(registro.itens.isEmpty()); assertTrue(v.ui.value.registros.isEmpty()); assertFalse(v.ui.value.confirmandoApagar)
    }

    @Test fun leitura_que_falha_mostra_aviso_em_vez_de_fechar() {
        val quebrado = ConsultarDiagnostico(
            object : com.systekna.zion.clientes.domain.RegistroErros by registro { override fun listar() = throw java.io.IOException("x") },
            object : LeitorVersao { override fun ler() = VersaoApp("0.5.1", 8) },
            object : LeitorAparelho { override fun modelo() = "m"; override fun api() = 1 },
            object : BloqueioRepositorio { override fun ler() = EstadoBloqueio(); override fun salvar(estado: EstadoBloqueio) {} },
        )
        val ui = ErrosViewModel(quebrado, reportar, false, io).ui.value
        assertTrue(ui.falhou); assertFalse(ui.carregando)
    }
}
