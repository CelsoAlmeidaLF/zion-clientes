package com.systekna.zion.clientes.domain

import java.net.URLEncoder

/** Substituição de variáveis do modelo. */
object Mensagem {
    /** Tamanho máximo do texto final (evita estourar o limite do Intent/URL e o app fechar). */
    const val LIMITE = 2000

    private val VARIAVEL = Regex("""\{([a-z_]+)\}""")

    /**
     * Troca {nome}, {primeiro_nome} e {aniversario} (dd/mm, mesmo quando o cliente tem ano).
     * Valor ausente (nome em branco, sem aniversário) vira texto vazio; variável desconhecida
     * (ex.: {cidade}) fica exatamente como está. Passada única: o valor inserido não é reexpandido.
     */
    fun renderizar(corpo: String, nome: String, aniversario: Aniversario?): String {
        val nomeLimpo = nome.trim()
        val primeiro = nomeLimpo.split(Regex("\\s+")).firstOrNull().orEmpty()
        val diaMes = aniversario?.let { "%02d/%02d".format(it.dia, it.mes) }.orEmpty()
        return VARIAVEL.replace(corpo) { m ->
            when (m.groupValues[1]) {
                "nome" -> nomeLimpo
                "primeiro_nome" -> primeiro
                "aniversario" -> diaMes
                else -> m.value
            }
        }
    }

    fun renderizar(corpo: String, cliente: Cliente): String = renderizar(corpo, cliente.nome, cliente.aniversario)
}

/** Montagem do link https://wa.me/55DDNNNNNNNNN?text=... */
object WhatsAppLink {
    /** Número com DDI: 55 + dígitos nacionais (10 ou 11). Null se o celular não for um número BR plausível. */
    fun numeroInternacional(celular: String): String? {
        if (!Telefone.valido(celular)) return null  // 11 dígitos exigem o nono dígito 9 (ex.: 11812345678 é inválido)
        return "55" + Telefone.normalizar(celular)
    }

    /**
     * JID do contato para o extra não oficial "jid" do WhatsApp: "55DDNNNNNNNNN@s.whatsapp.net".
     * Null se o celular não for válido (nunca monta um jid com número duvidoso).
     */
    fun jid(celular: String): String? = numeroInternacional(celular)?.let { "$it@s.whatsapp.net" }

    /** Percent-encoding UTF-8 estrito: espaço vira %20 (nunca +), quebra de linha %0A, & + # viram %26 %2B %23. */
    fun codificar(texto: String): String =
        URLEncoder.encode(texto, "UTF-8").replace("+", "%20")

    /** Null se o número for inválido. Texto vazio gera link só com a conversa. */
    fun url(celular: String, texto: String): String? {
        val numero = numeroInternacional(celular) ?: return null
        return if (texto.isEmpty()) "https://wa.me/$numero" else "https://wa.me/$numero?text=${codificar(texto)}"
    }
}

/** Exibição da data da última mensagem aberta. */
object UltimaMensagem {
    /** "02/12" (dd/MM); com ano ("02/12/2025") quando não for o ano corrente. Null se inválida/ausente. */
    fun formatar(dataIso: String?, hoje: java.time.LocalDate): String? {
        val d = runCatching { java.time.LocalDate.parse(dataIso ?: return null) }.getOrNull() ?: return null
        val base = "%02d/%02d".format(d.dayOfMonth, d.monthValue)
        return if (d.year == hoje.year) base else "$base/${d.year}"
    }
}
