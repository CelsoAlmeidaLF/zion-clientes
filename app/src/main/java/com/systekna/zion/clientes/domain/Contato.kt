package com.systekna.zion.clientes.domain

/**
 * Dados que o ZION Clientes entrega ao app de Contatos do celular (tela de novo contato, já preenchida).
 *
 * - [nome]: nome completo do cliente;
 * - [celular]: com +55 e máscara, por exemplo "+55 (11) 91234-5678" (o tipo vai como celular/mobile);
 * - [aniversario]: ISO para a linha Event/TYPE_BIRTHDAY: "1985-10-20" com ano ou "--10-20" sem ano. Nulo sem data.
 */
data class DadosContato(val nome: String, val celular: String, val aniversario: String?) {

    /** Privacidade: nunca expõe dados pessoais num toString acidental (log, mensagem de exceção, interpolação). */
    override fun toString(): String = "DadosContato([omitido])"
    companion object {
        fun de(cliente: Cliente): DadosContato {
            val nacional = Telefone.normalizar(cliente.celular)
            return DadosContato(
                nome = cliente.nome.trim(),
                celular = "+55 " + Telefone.formatar(nacional),
                aniversario = cliente.aniversario?.serializar(),
            )
        }
    }
}

/** Aviso para o usuário quando o app de Contatos não abriu; null quando abriu. */
fun ResultadoAgenda.aviso(): String? = when (this) {
    ResultadoAgenda.ABERTA -> null
    ResultadoAgenda.SEM_APP_DE_CONTATOS -> "Não encontrei um app de Contatos neste celular. Instale ou ative o app de Contatos para salvar o cliente na agenda."
    ResultadoAgenda.FALHA -> "Não foi possível abrir o app de Contatos. Tente de novo."
}
