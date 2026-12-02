package com.systekna.zion.clientes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilaEnvioTest {
    private fun fila(vararg ids: String) = FilaEnvio.criar(ids.toList(), "Oi {nome}")!!

    @Test fun fila_vazia_nao_existe_e_ids_repetidos_saem() {
        assertNull(FilaEnvio.criar(emptyList(), "x"))
        assertEquals(listOf("a", "b"), FilaEnvio.criar(listOf("a", "b", "a"), "x")!!.clienteIds)
    }

    @Test fun comeca_no_primeiro_com_progresso_1_de_n() {
        val f = fila("a", "b", "c")
        assertEquals("a", f.atualId); assertEquals("b", f.proximoId)
        assertEquals(1, f.posicao); assertEquals(3, f.total)
        assertFalse(f.aberto)
    }

    @Test fun abrir_marca_aberto_e_conta_uma_vez() {
        val f = fila("a", "b").abrirAtual().abrirAtual()
        assertTrue(f.aberto); assertEquals(1, f.abertos)
    }

    @Test fun avancar_vai_ao_proximo_e_zera_aberto() {
        val f = fila("a", "b", "c").abrirAtual().avancar()
        assertEquals("b", f.atualId); assertEquals(2, f.posicao); assertFalse(f.aberto)
        assertEquals(1, f.abertos)
    }

    @Test fun avancar_alem_do_ultimo_encerra() {
        val f = fila("a").abrirAtual().avancar()
        assertTrue(f.encerrada); assertNull(f.atualId); assertEquals(1, f.posicao)
        assertEquals(f, f.avancar())
    }

    @Test fun pular_descarta_o_proximo_e_segue_para_o_seguinte() {
        val f = fila("a", "b", "c", "d").abrirAtual().pular()
        assertEquals("c", f.atualId); assertEquals(1, f.pulados); assertFalse(f.aberto)
    }

    @Test fun pular_o_ultimo_encerra_a_fila() {
        val f = fila("a", "b").abrirAtual().pular()
        assertTrue(f.encerrada); assertEquals(1, f.pulados)
    }

    @Test fun pular_sem_proximo_apenas_encerra_sem_contar_pulado() {
        val f = fila("a").abrirAtual().pular()
        assertTrue(f.encerrada); assertEquals(0, f.pulados)
    }

    @Test fun parar_encerra_e_bloqueia_novas_acoes() {
        val f = fila("a", "b", "c").abrirAtual().parar()
        assertTrue(f.encerrada); assertTrue(f.parada); assertNull(f.atualId); assertNull(f.proximoId)
        assertEquals(f, f.avancar()); assertEquals(f, f.pular()); assertEquals(f, f.abrirAtual())
    }

    @Test fun percurso_completo_com_pulo_conta_abertos_e_pulados() {
        var f = fila("a", "b", "c", "d", "e").abrirAtual()   // a
        f = f.avancar().abrirAtual()                          // b
        f = f.pular().abrirAtual()                            // pula c, abre d
        f = f.avancar().abrirAtual()                          // e
        f = f.avancar()
        assertTrue(f.encerrada); assertFalse(f.parada)
        assertEquals(4, f.abertos); assertEquals(1, f.pulados)
    }
}
