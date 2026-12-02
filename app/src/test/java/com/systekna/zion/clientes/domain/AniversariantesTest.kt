package com.systekna.zion.clientes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AniversariantesTest {
    private fun c(nome: String, aniv: Aniversario?) = Cliente.novo(nome, "11912345678", aniv, id = nome)
    private fun nomes(l: List<Cliente>) = l.map { it.nome }

    @Test fun de_hoje_com_e_sem_ano() {
        val hoje = LocalDate.of(2026, 12, 2)
        val lista = listOf(
            c("ComAno", Aniversario(2, 12, 1985)),
            c("SemAno", Aniversario(2, 12)),
            c("Amanha", Aniversario(3, 12)),
            c("Sem", null),
        )
        assertEquals(listOf("ComAno", "SemAno"), nomes(Aniversariantes.deHoje(lista, hoje)))
    }

    @Test fun da_semana_inclui_hoje_e_os_6_dias_seguintes_em_ordem_de_data() {
        val hoje = LocalDate.of(2026, 12, 2)
        val lista = listOf(
            c("D8", Aniversario(9, 12)),   // fora (hoje + 7)
            c("D6", Aniversario(8, 12)),
            c("D0", Aniversario(2, 12, 1990)),
            c("D3", Aniversario(5, 12)),
            c("Ontem", Aniversario(1, 12)),
        )
        assertEquals(listOf("D0", "D3", "D6"), nomes(Aniversariantes.daSemana(lista, hoje)))
    }

    @Test fun semana_atravessa_a_virada_de_ano() {
        val hoje = LocalDate.of(2026, 12, 29)
        val lista = listOf(c("Ano novo", Aniversario(1, 1, 2000)), c("Reveillon", Aniversario(31, 12)), c("Longe", Aniversario(10, 1)))
        assertEquals(listOf("Reveillon", "Ano novo"), nomes(Aniversariantes.daSemana(lista, hoje)))
    }

    @Test fun vinte_e_nove_de_fevereiro_em_ano_nao_bissexto_cai_em_28_02() {
        val lista = listOf(c("Bissexto", Aniversario(29, 2, 2000)))
        assertEquals(listOf("Bissexto"), nomes(Aniversariantes.deHoje(lista, LocalDate.of(2027, 2, 28))))
        assertTrue(Aniversariantes.deHoje(lista, LocalDate.of(2027, 3, 1)).isEmpty())
    }

    @Test fun vinte_e_nove_de_fevereiro_em_ano_bissexto_cai_em_29_02() {
        val lista = listOf(c("Bissexto", Aniversario(29, 2)))
        assertEquals(listOf("Bissexto"), nomes(Aniversariantes.deHoje(lista, LocalDate.of(2028, 2, 29))))
        assertTrue(Aniversariantes.deHoje(lista, LocalDate.of(2028, 2, 28)).isEmpty())
    }

    @Test fun nao_repete_em_28_02_de_ano_nao_bissexto_na_semana() {
        val lista = listOf(c("Bissexto", Aniversario(29, 2)))
        assertEquals(1, Aniversariantes.daSemana(lista, LocalDate.of(2027, 2, 25)).size)
    }
}
