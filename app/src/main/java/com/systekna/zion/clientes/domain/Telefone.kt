package com.systekna.zion.clientes.domain

/**
 * Regras de telefone brasileiro (camada domain, sem dependência de Android).
 *
 * Forma canônica armazenada: só dígitos nacionais, DDD + número (10 ou 11 dígitos), sem +55.
 */
object Telefone {

    /** Remove tudo que não for dígito. */
    fun somenteDigitos(bruto: String?): String = bruto.orEmpty().filter { it in '0'..'9' }

    /**
     * Normaliza para a forma nacional: tira prefixo internacional (00 / +55 / 55) quando o
     * resultado ainda for um número BR plausível. Números fora do padrão voltam só com dígitos.
     */
    fun normalizar(bruto: String?): String {
        var d = somenteDigitos(bruto)
        if (d.startsWith("00")) d = d.removePrefix("00")
        if (d.startsWith("55") && d.length in 12..13) d = d.drop(2)
        return d
    }

    /**
     * Chave de deduplicação: os 11 dígitos nacionais. Celular antigo de 10 dígitos
     * (DDD + 8 dígitos começando em 6-9) ganha o nono dígito, para casar com a versão de 11.
     */
    fun chave(bruto: String?): String {
        val d = normalizar(bruto)
        val nacional = if (d.length == 10 && d[2] in '6'..'9') d.substring(0, 2) + "9" + d.substring(2) else d
        return if (nacional.length > 11) nacional.takeLast(11) else nacional
    }

    /** Validação simples BR: 10 ou 11 dígitos, DDD de 11 a 99 e, com 11 dígitos, nono dígito 9. */
    fun valido(bruto: String?): Boolean {
        val d = normalizar(bruto)
        if (d.length !in 10..11) return false
        if (d[0] == '0' || d[1] == '0') return false
        if (d.length == 11 && d[2] != '9') return false
        return true
    }

    /** Máscara de exibição/edição: (DD) 9XXXX-XXXX ou (DD) XXXX-XXXX; parcial enquanto digita. */
    fun formatar(bruto: String?): String {
        val d = somenteDigitos(bruto).take(11)
        if (d.isEmpty()) return ""
        val sb = StringBuilder("(")
        sb.append(d.take(2))
        if (d.length < 2) return sb.toString()
        sb.append(")")
        if (d.length == 2) return sb.toString()
        sb.append(" ")
        val corpo = d.drop(2)
        val corte = if (d.length > 10) 5 else 4
        if (corpo.length <= corte) sb.append(corpo) else sb.append(corpo.take(corte)).append("-").append(corpo.drop(corte))
        return sb.toString()
    }
}
