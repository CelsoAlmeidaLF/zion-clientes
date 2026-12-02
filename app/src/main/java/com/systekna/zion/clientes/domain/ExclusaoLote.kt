package com.systekna.zion.clientes.domain

/** Textos da exclusão de vários clientes (pergunta de confirmação e resultado), com singular e plural. */
object ExclusaoLote {
    private fun clientes(n: Int) = if (n == 1) "1 cliente" else "$n clientes"

    fun titulo(n: Int) = "Excluir ${clientes(n)}?"

    const val AVISO = "Não dá para desfazer."

    fun botao(n: Int) = "Excluir ${clientes(n)}"

    fun resultado(n: Int) = if (n == 1) "1 cliente excluído" else "$n clientes excluídos"
}
