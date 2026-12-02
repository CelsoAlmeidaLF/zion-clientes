package com.systekna.zion.clientes.domain

import java.time.LocalDate

/**
 * Aniversariantes por dia/mês, com ou sem ano de nascimento (o ano é ignorado).
 * Regra do 29/02: em ano não bissexto o aniversário é comemorado em 28/02.
 * "Semana" = hoje e os 6 dias seguintes (janela móvel de 7 dias; atravessa a virada de ano).
 */
object Aniversariantes {
    const val DIAS_SEMANA = 7

    fun deHoje(clientes: List<Cliente>, hoje: LocalDate): List<Cliente> =
        clientes.filter { c -> c.aniversario?.ocorrenciaEm(hoje.year) == hoje }.sortedBy { it.nome.lowercase() }

    /** Ordenado pela data do aniversário (hoje primeiro) e depois por nome. */
    fun daSemana(clientes: List<Cliente>, hoje: LocalDate): List<Cliente> =
        (0 until DIAS_SEMANA).flatMap { n ->
            val dia = hoje.plusDays(n.toLong())
            clientes.filter { c -> c.aniversario?.ocorrenciaEm(dia.year) == dia }.sortedBy { it.nome.lowercase() }
        }
}
