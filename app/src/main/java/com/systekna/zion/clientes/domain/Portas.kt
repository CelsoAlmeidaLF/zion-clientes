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

    /** Grava só a data da última mensagem (não mexe em atualizadoEm). */
    suspend fun registrarUltimaMensagem(id: String, dataIso: String)
}

/** Resultado de tentar abrir o WhatsApp. */
enum class ResultadoAbertura { ABERTO, SEM_WHATSAPP, FALHA, TEXTO_LONGO }

/** Porta de saída: abre o WhatsApp numa conversa já com o texto pronto. Nunca envia sozinho. */
interface AbridorWhatsApp {
    fun abrir(url: String): ResultadoAbertura
}

/** Porta de saída: persistência dos modelos de mensagem. */
interface ModeloRepository {
    fun observarTodos(): Flow<List<ModeloMensagem>>
    suspend fun buscarPorId(id: String): ModeloMensagem?
    suspend fun inserir(modelo: ModeloMensagem)
    suspend fun atualizar(modelo: ModeloMensagem)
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
