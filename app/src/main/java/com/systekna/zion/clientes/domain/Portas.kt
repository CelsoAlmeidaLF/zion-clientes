package com.systekna.zion.clientes.domain

import kotlinx.coroutines.flow.Flow

/** Porta de saída: persistência de clientes. */
interface ClienteRepository {
    fun observarTodos(): Flow<List<Cliente>>
    suspend fun buscarPorId(id: String): Cliente?
    suspend fun buscarPorChave(chave: String): Cliente?
    suspend fun chavesExistentes(): Set<String>
    suspend fun inserir(cliente: Cliente)
    suspend fun atualizar(cliente: Cliente)
    suspend fun excluir(id: String)
}

/** Telefone cru vindo da agenda do aparelho. */
data class TelefoneContato(val numero: String, val ehCelular: Boolean)

/** Contato cru vindo da agenda do aparelho. */
data class ContatoBruto(
    val nome: String,
    val telefones: List<TelefoneContato>,
    val aniversario: String? = null,
)

/** Porta de entrada de dados: leitura dos contatos do celular. */
interface FonteDeContatos {
    suspend fun lerContatos(): List<ContatoBruto>
}

/** Resultado da importação mostrado ao usuário. */
data class ResumoImportacao(val importados: Int, val jaExistiam: Int, val semTelefone: Int)
