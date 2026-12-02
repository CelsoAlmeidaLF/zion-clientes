package com.systekna.zion.clientes.domain

import java.time.Instant
import java.util.UUID

/**
 * Cliente do estúdio. Modelo já pensado para exportação futura (CSV/JSON/XLSX):
 * - [id]: UUID em texto, estável (nunca muda, não depende do banco);
 * - [celular]: só dígitos nacionais (a máscara é da tela);
 * - [aniversario]: serializa em ISO (AAAA-MM-DD ou --MM-DD);
 * - [ultimaMensagem]: só a data da última mensagem aberta (local, sem conteúdo);
 * - [criadoEm] / [atualizadoEm]: instantes ISO-8601 em UTC (ex.: 2026-12-02T13:45:10Z).
 */
data class Cliente(
    val id: String,
    val nome: String,
    val celular: String,
    val aniversario: Aniversario? = null,
    val criadoEm: String,
    val atualizadoEm: String,
    /** Data (ISO yyyy-MM-dd) em que a última mensagem foi aberta no WhatsApp. Nunca guarda o texto. */
    val ultimaMensagem: String? = null,
) {

    /** Privacidade: nunca expõe dados pessoais num toString acidental (log, mensagem de exceção, interpolação). */
    override fun toString(): String = "Cliente(id=$id, dados=[omitido])"
    /** Chave de deduplicação por celular. */
    val chaveCelular: String get() = Telefone.chave(celular)

    companion object {
        fun novo(
            nome: String,
            celular: String,
            aniversario: Aniversario? = null,
            agora: Instant = Instant.now(),
            id: String = UUID.randomUUID().toString(),
        ): Cliente {
            val ts = agora.toString()
            return Cliente(id, nome, celular, aniversario, criadoEm = ts, atualizadoEm = ts)
        }
    }
}
