package com.systekna.zion.clientes.domain

import java.time.LocalDate
import java.time.YearMonth

/** Data de aniversário; [ano] é nulo quando o contato só informa dia e mês (formato --MM-DD). */
data class Aniversario(val dia: Int, val mes: Int, val ano: Int? = null) {

    /** Privacidade: nunca expõe dados pessoais num toString acidental (log, mensagem de exceção, interpolação). */
    override fun toString(): String = "Aniversario([omitido])"

    init {
        require(mes in 1..12) { "Mês inválido: $mes" }
        val maxDia = if (ano != null) YearMonth.of(ano, mes).lengthOfMonth() else YearMonth.of(2000, mes).lengthOfMonth()
        require(dia in 1..maxDia) { "Dia inválido: $dia/$mes" }
    }

    /** Forma persistida: yyyy-MM-dd ou --MM-dd. */
    fun serializar(): String = if (ano != null) "%04d-%02d-%02d".format(ano, mes, dia) else "--%02d-%02d".format(mes, dia)

    /** Forma exibida: dd/MM/yyyy ou dd/MM. */
    fun formatar(): String = if (ano != null) "%02d/%02d/%04d".format(dia, mes, ano) else "%02d/%02d".format(dia, mes)

    /**
     * Data em que o aniversário cai no [ano] informado (ignora o ano de nascimento).
     * Regra: 29/02 em ano não bissexto é comemorado em 28/02.
     */
    fun ocorrenciaEm(ano: Int): LocalDate =
        LocalDate.of(ano, mes, dia.coerceAtMost(YearMonth.of(ano, mes).lengthOfMonth()))

    fun comoLocalDate(anoPadrao: Int): LocalDate =
        LocalDate.of(ano ?: anoPadrao, mes, dia.coerceAtMost(YearMonth.of(ano ?: anoPadrao, mes).lengthOfMonth()))

    companion object {
        /**
         * Lê o valor de ContactsContract (START_DATE) ou o formato persistido.
         * Aceita yyyy-MM-dd, --MM-dd, --MMdd, yyyyMMdd e yyyy-MM-ddTHH:mm... Retorna null se inválido.
         */
        fun parse(bruto: String?): Aniversario? {
            val s = bruto?.trim().orEmpty()
            if (s.isEmpty()) return null
            val semHora = s.substringBefore('T').substringBefore(' ')
            val candidatos = listOf(
                Regex("""^--(\d{2})-?(\d{2})$""") to false,
                Regex("""^(\d{4})-(\d{2})-(\d{2})$""") to true,
                Regex("""^(\d{4})(\d{2})(\d{2})$""") to true,
            )
            for ((regex, comAno) in candidatos) {
                val m = regex.matchEntire(semHora) ?: continue
                val g = m.groupValues.drop(1).map { it.toInt() }
                return runCatching {
                    if (comAno) Aniversario(dia = g[2], mes = g[1], ano = g[0].takeIf { it >= 1900 })
                    else Aniversario(dia = g[1], mes = g[0])
                }.getOrNull()
            }
            return null
        }
    }
}
