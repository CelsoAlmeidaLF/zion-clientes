package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.BloqueioRepositorio
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.LeitorAparelho
import com.systekna.zion.clientes.domain.LeitorVersao
import com.systekna.zion.clientes.domain.RegistroErro
import com.systekna.zion.clientes.domain.RegistroErros
import com.systekna.zion.clientes.domain.VersaoApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

/** Imita o SQLiteConstraintException do Android (a classe real da JVM de teste não guarda a mensagem). */
class SQLiteConstraintException(m: String) : RuntimeException(m)

class RegistroEmMemoria : RegistroErros {
    val itens = mutableListOf<RegistroErro>()
    var queda = false
    override fun registrar(erro: RegistroErro) { itens.add(0, erro); if (!erro.tratado) queda = true }
    override fun listar() = itens.toList()
    override fun apagarTudo() { itens.clear(); queda = false }
    override fun quedaPendente() = queda
    override fun marcarQuedaVista() { queda = false }
}

class ReportarErroTest {
    private var agoraMs = 1_000_000L
    private val registro = RegistroEmMemoria()
    private fun novo() = ReportarErro(registro, "0.5.1", 8, relogio = { Instant.ofEpochMilli(agoraMs) })

    @Test fun tratado_grava_com_versao_e_origem_e_publica_o_dialogo() {
        val r = novo()
        val v = r.tratado("Importar contatos", "Não deu.", IllegalStateException("boom"))
        val g = registro.itens.single()
        assertEquals("0.5.1", g.versao); assertEquals(8L, g.codigo); assertEquals("Importar contatos", g.origem)
        assertTrue(g.tratado); assertEquals("java.lang.IllegalStateException", g.tipo); assertEquals("boom", g.mensagem)
        assertEquals("IllegalStateException", v.tipoCurto)
        assertSame(v, r.visivel.value)
        r.dispensar()
        assertNull(r.visivel.value)
        assertEquals("o registro continua guardado ao dispensar o diálogo", 1, registro.itens.size)
    }

    @Test fun sem_mostrar_so_vai_para_o_registro() {
        val r = novo()
        r.tratado("x", "f", RuntimeException("a"), mostrar = false)
        assertEquals(1, registro.itens.size)
        assertNull(r.visivel.value)
    }

    @Test fun mensagem_e_filtrada_antes_de_gravar() {
        novo().tratado("Importar contatos", "f", RuntimeException("falha no contato nome=Maria Souza celular=11912345678"))
        val g = registro.itens.single()
        assertFalse(g.mensagem.contains("Maria")); assertFalse(g.mensagem.contains("9123"))
        assertFalse(g.texto().contains("Maria"))
    }

    @Test fun sqlite_constraint_so_guarda_o_motivo() {
        novo().tratado("Salvar cliente", "f", SQLiteConstraintException("UNIQUE constraint failed: clientes.chave_celular (code 2067) values Maria 11999998888"))
        val g = registro.itens.single()
        assertEquals("UNIQUE constraint failed: clientes.chave_celular", g.mensagem)
    }

    @Test fun o_mesmo_erro_em_3_segundos_grava_uma_vez_so() {
        val r = novo()
        val e = IllegalStateException("x")
        r.tratado("a", "f", e); r.tratado("a", "f", e)
        assertEquals(1, registro.itens.size)
        agoraMs += 3_500
        r.tratado("a", "f", e)
        assertEquals(2, registro.itens.size)
    }

    @Test fun queda_grava_como_nao_tratado_marca_pendente_e_nao_deduplica() {
        val r = novo()
        val e = IllegalStateException("x")
        r.queda("main", e); r.queda("main", e)
        assertEquals(2, registro.itens.size)
        assertTrue(registro.itens.all { !it.tratado })
        assertTrue(registro.quedaPendente())
        assertTrue(registro.itens[0].origem.contains("thread main"))
        assertNull("queda não abre o diálogo (o app já fechou)", r.visivel.value)
    }

    @Test fun rota_vira_nome_do_fluxo_sem_o_valor_do_argumento() {
        val fluxo = FluxoAtual()
        fluxo.rota("form?id={id}"); assertEquals("Cadastro ou ficha do cliente", fluxo.nome)
        fluxo.rota("erros?ultimo={ultimo}"); assertEquals("Registro de erros", fluxo.nome)
        fluxo.rota("importar"); assertEquals("Importar contatos", fluxo.nome)
        fluxo.rota("sei-la"); assertEquals("Início do app", fluxo.nome)
        fluxo.rota(null); assertEquals("Início do app", fluxo.nome)
    }

    @Test fun registro_que_falha_nunca_propaga() {
        val quebrado = object : RegistroErros by registro { override fun registrar(erro: RegistroErro) = throw java.io.IOException("disco cheio") }
        val r = ReportarErro(quebrado, "0.5.1", 8)
        r.tratado("a", "f", RuntimeException("x"))
        r.queda("main", RuntimeException("y"))
    }
}

class ProtegidoTest {
    private val registro = RegistroEmMemoria()
    private val r = ReportarErro(registro, "0.5.1", 8)

    @Test fun sucesso_devolve_o_valor() = runBlocking<Unit> {
        assertEquals(7, r.protegido("o", "f") { 7 })
        assertTrue(registro.itens.isEmpty())
    }

    @Test fun excecao_vira_registro_e_null_e_chama_aoFalhar() = runBlocking<Unit> {
        var visto: String? = null
        val v = r.protegido("Exportar", "Não deu", aoFalhar = { visto = it.frase }) { error("boom") }
        assertNull(v); assertEquals("Não deu", visto)
        assertEquals("Exportar", registro.itens.single().origem)
    }

    @Test fun cancelamento_passa_adiante_e_nao_e_erro() = runBlocking<Unit> {
        try {
            r.protegido("o", "f") { throw CancellationException("cancelado") }
            fail("deveria propagar")
        } catch (e: CancellationException) { /* ok */ }
        assertTrue("cancelar não é erro", registro.itens.isEmpty())
    }

    @Test fun error_como_falta_de_memoria_ou_classe_removida_pelo_R8_tambem_e_pego() = runBlocking<Unit> {
        assertNull(r.protegido("o", "f") { throw NoClassDefFoundError("x.Y") })
        assertNull(r.protegido("o2", "f") { throw OutOfMemoryError() })
        assertEquals(2, registro.itens.size)
    }

    @Test fun sem_reportar_ainda_nao_derruba_e_filtra_a_mensagem() = runBlocking<Unit> {
        val nulo: ReportarErro? = null
        var v: com.systekna.zion.clientes.domain.ErroVisivel? = null
        assertNull(nulo.protegido("o", "f", aoFalhar = { v = it }) { error("tel 11912345678") })
        assertNotNull(v); assertFalse(v!!.mensagem.contains("9123"))
    }

    @Test fun versao_sem_suspensao_tem_o_mesmo_contrato() {
        assertEquals(3, r.protegidoSimples("o", "f") { 3 })
        assertNull(r.protegidoSimples("o", "f") { error("x") })
        assertEquals(1, registro.itens.size)
        try { r.protegidoSimples("o", "f") { throw CancellationException("c") }; fail() } catch (_: CancellationException) { }
    }
}

class ConsultarDiagnosticoTest {
    private val registro = RegistroEmMemoria()
    private var estado = EstadoBloqueio()
    private val bloqueio = object : BloqueioRepositorio { override fun ler() = estado; override fun salvar(estado: EstadoBloqueio) { this@ConsultarDiagnosticoTest.estado = estado } }
    private val versao = object : LeitorVersao { override fun ler() = VersaoApp("0.5.1", 8) }
    private val aparelho = object : LeitorAparelho { override fun modelo() = "Motorola moto g(60)"; override fun api() = 33 }
    private val c = ConsultarDiagnostico(registro, versao, aparelho, bloqueio)

    @Test fun situacao_traz_versao_aparelho_api_e_estado_do_bloqueio() {
        estado = EstadoBloqueio(ativo = true, temPin = true, biometriaAtiva = true)
        val s = c.situacao()
        assertEquals("0.5.1", s.versao); assertEquals(8L, s.codigo); assertEquals("Motorola moto g(60)", s.aparelho); assertEquals(33, s.api)
        assertTrue(s.pinLigado); assertTrue(s.biometriaLigada)
        estado = EstadoBloqueio(ativo = true, temPin = true, biometriaAtiva = false)
        assertFalse(c.situacao().biometriaLigada)
        estado = EstadoBloqueio(ativo = true, temPin = false, biometriaAtiva = true) // sem PIN o bloqueio não vale
        assertFalse(c.situacao().pinLigado); assertFalse(c.situacao().biometriaLigada)
    }

    @Test fun texto_para_copiar_tem_cabecalho_e_registro_e_apagar_limpa() {
        ReportarErro(registro, "0.5.1", 8).tratado("Exportar clientes", "f", IllegalStateException("m"))
        val um = c.textoUm(c.registros().single())
        assertTrue(um.contains("ZION Clientes 0.5.1 (código 8)")); assertTrue(um.contains("Android API 33")); assertTrue(um.contains("Onde: Exportar clientes"))
        assertTrue(c.textoTudo().contains("Registros: 1"))
        c.apagarTudo()
        assertTrue(c.registros().isEmpty())
    }

    @Test fun queda_pendente_some_depois_de_vista() {
        ReportarErro(registro, "0.5.1", 8).queda("main", RuntimeException("x"))
        assertTrue(c.quedaPendente())
        c.marcarQuedaVista()
        assertFalse(c.quedaPendente())
    }
}
