package com.systekna.zion.clientes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Casos de borda do QA (Thiago): fila e aniversariantes. */
class QaBordaFilaAniversariosTest {
    private fun fila(vararg ids: String) = FilaEnvio.criar(ids.toList(), "x")!!

    // --- fila ---
    @Test fun fila_com_um_cliente_abre_conclui_e_nao_tem_proximo() {
        val f = fila("a").abrirAtual()
        assertTrue(f.aberto); assertFalse(f.temProximo); assertNull(f.proximoId); assertEquals(1, f.posicao)
        val fim = f.avancar()
        assertTrue(fim.encerrada); assertNull(fim.atualId); assertEquals(1, fim.posicao); assertEquals(1, fim.abertos); assertEquals(0, fim.pulados)
    }

    @Test fun pular_no_ultimo_encerra_sem_contar_pulado_e_sem_estourar_indice() {
        val f = fila("a", "b").abrirAtual().avancar().abrirAtual()
        val fim = f.pular()
        assertTrue(fim.encerrada); assertEquals(0, fim.pulados); assertEquals(2, fim.abertos); assertEquals(2, fim.posicao)
    }

    @Test fun pular_no_penultimo_pula_o_ultimo_e_encerra_na_proxima_acao() {
        val f = fila("a", "b").abrirAtual().pular()
        assertTrue(f.encerrada); assertEquals(1, f.pulados); assertEquals(1, f.abertos)
    }

    @Test fun parar_trava_a_fila_e_nao_ha_como_retomar_nenhuma_acao_muda_nada() {
        val p = fila("a", "b", "c").abrirAtual().parar()
        assertTrue(p.encerrada); assertTrue(p.parada); assertNull(p.atualId)
        assertEquals(p, p.avancar()); assertEquals(p, p.pular()); assertEquals(p, p.abrirAtual())
    }

    @Test fun contas_fecham_abertos_mais_pulados_igual_total_em_percurso_misto() {
        var f = fila("a", "b", "c", "d", "e")
        f = f.abrirAtual().avancar()          // a aberto
        f = f.abrirAtual().pular()            // b aberto, c pulado
        f = f.abrirAtual().avancar()          // d aberto
        f = f.abrirAtual().avancar()          // e aberto
        assertTrue(f.encerrada); assertEquals(4, f.abertos); assertEquals(1, f.pulados); assertEquals(5, f.abertos + f.pulados)
    }

    @Test fun avancar_sem_abrir_nao_conta_aberto() {
        val f = fila("a", "b").avancar()
        assertEquals(0, f.abertos); assertEquals("b", f.atualId)
    }

    // --- aniversariantes ---
    private fun cli(nome: String, a: Aniversario?) = Cliente.novo(nome, "11912345678", a, id = nome)

    @Test fun vinte_e_nove_de_fevereiro_em_ano_nao_bissexto_e_lembrado_em_28_02_e_nao_em_01_03() {
        val c = listOf(cli("Leap", Aniversario(29, 2, 2000)))
        assertEquals(listOf("Leap"), Aniversariantes.deHoje(c, LocalDate.of(2027, 2, 28)).map { it.nome })
        assertTrue(Aniversariantes.deHoje(c, LocalDate.of(2027, 3, 1)).isEmpty())
    }

    @Test fun vinte_e_nove_de_fevereiro_em_ano_bissexto_so_no_dia_29() {
        val c = listOf(cli("Leap", Aniversario(29, 2)))
        assertEquals(1, Aniversariantes.deHoje(c, LocalDate.of(2028, 2, 29)).size)
        assertTrue(Aniversariantes.deHoje(c, LocalDate.of(2028, 2, 28)).isEmpty())
    }

    @Test fun vinte_e_oito_de_fevereiro_real_e_o_29_juntos_em_ano_nao_bissexto_sem_duplicar() {
        val c = listOf(cli("B", Aniversario(29, 2)), cli("A", Aniversario(28, 2)))
        assertEquals(listOf("A", "B"), Aniversariantes.deHoje(c, LocalDate.of(2027, 2, 28)).map { it.nome })
        assertEquals(2, Aniversariantes.daSemana(c, LocalDate.of(2027, 2, 24)).size)
    }

    @Test fun semana_atravessa_a_virada_do_ano_em_ordem_de_data() {
        val c = listOf(
            cli("Jan05", Aniversario(5, 1)), cli("Jan06fora", Aniversario(6, 1)), cli("Jan01", Aniversario(1, 1, 1990)),
            cli("Dez30", Aniversario(30, 12)), cli("Dez29ontem", Aniversario(29, 12)), cli("SemData", null),
        )
        // hoje 30/12 + 6 dias = 05/01
        assertEquals(listOf("Dez30", "Jan01", "Jan05"), Aniversariantes.daSemana(c, LocalDate.of(2026, 12, 30)).map { it.nome })
    }

    @Test fun semana_com_29_02_de_ano_bissexto_no_meio() {
        val c = listOf(cli("Leap", Aniversario(29, 2)))
        assertEquals(1, Aniversariantes.daSemana(c, LocalDate.of(2028, 2, 25)).size)
        assertEquals(0, Aniversariantes.daSemana(c, LocalDate.of(2028, 3, 1)).size)
    }

    @Test fun ano_de_nascimento_e_ignorado_e_ordem_do_dia_e_por_nome_sem_caixa() {
        val c = listOf(cli("bia", Aniversario(2, 12, 1980)), cli("Ana", Aniversario(2, 12)), cli("Caio", Aniversario(2, 12, 2001)))
        assertEquals(listOf("Ana", "bia", "Caio"), Aniversariantes.deHoje(c, LocalDate.of(2026, 12, 2)).map { it.nome })
    }
}
