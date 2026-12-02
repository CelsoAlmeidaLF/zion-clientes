package com.systekna.zion.clientes.domain

/**
 * Fila de envio um a um (imutável). Nada é enviado nem aberto sozinho: cada abertura é um toque.
 *
 * Ciclo: [indice] aponta o cliente atual. Depois de abrir o WhatsApp dele ([abrirAtual]), o app
 * pergunta "Enviado para X? Próximo: Y": [avancar] (Próximo), [pular] (pula Y) ou [parar].
 */
data class FilaEnvio(
    val clienteIds: List<String>,
    /** Corpo do modelo com variáveis; é renderizado por cliente na hora de abrir. */
    val corpo: String,
    val indice: Int = 0,
    /** true quando o WhatsApp do cliente atual já foi aberto (aguardando a confirmação ao voltar). */
    val aberto: Boolean = false,
    val abertos: Int = 0,
    val pulados: Int = 0,
    val parada: Boolean = false,
    /** Caminho da cópia em cache da imagem enviada a todos (ou null: só texto). */
    val imagem: String? = null,
) {
    /** Privacidade: nunca expõe dados pessoais num toString acidental (log, mensagem de exceção, interpolação). */
    override fun toString(): String = "FilaEnvio(total=${clienteIds.size}, indice=$indice, corpo=[omitido])"

    val total: Int get() = clienteIds.size
    val encerrada: Boolean get() = parada || indice >= total
    val atualId: String? get() = if (encerrada) null else clienteIds[indice]
    val temProximo: Boolean get() = !encerrada && indice + 1 < total
    val proximoId: String? get() = if (temProximo) clienteIds[indice + 1] else null

    /** Posição para exibir ("2 de 15"), nunca acima do total. */
    val posicao: Int get() = (indice + 1).coerceAtMost(total)

    /** Registra que o WhatsApp do cliente atual foi aberto. */
    fun abrirAtual(): FilaEnvio = if (encerrada || aberto) this else copy(aberto = true, abertos = abertos + 1)

    /** Próximo: vai para o seguinte. Ao passar do último, a fila termina. */
    fun avancar(): FilaEnvio = if (encerrada) this else copy(indice = indice + 1, aberto = false)

    /** Pular: descarta o próximo cliente e vai para o seguinte a ele. Sem próximo, só encerra. */
    fun pular(): FilaEnvio = when {
        encerrada -> this
        temProximo -> copy(indice = indice + 2, aberto = false, pulados = pulados + 1)
        else -> copy(indice = total, aberto = false)
    }

    fun parar(): FilaEnvio = copy(parada = true)

    companion object {
        /** Null se não houver ninguém (fila vazia não existe). Ids repetidos são removidos. */
        fun criar(clienteIds: List<String>, corpo: String, imagem: String? = null): FilaEnvio? {
            val ids = clienteIds.distinct()
            return if (ids.isEmpty()) null else FilaEnvio(ids, corpo, imagem = imagem?.takeIf { it.isNotBlank() })
        }
    }
}
