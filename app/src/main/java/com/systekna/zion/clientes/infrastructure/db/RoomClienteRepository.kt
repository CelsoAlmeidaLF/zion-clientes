package com.systekna.zion.clientes.infrastructure.db

import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomClienteRepository(private val dao: ClienteDao) : ClienteRepository {
    override fun observarTodos(): Flow<List<Cliente>> = dao.observarTodos().map { l -> l.map { it.paraDominio() } }
    override suspend fun buscarPorId(id: String) = dao.buscarPorId(id)?.paraDominio()
    override suspend fun buscarPorChave(chave: String) = dao.buscarPorChave(chave)?.paraDominio()
    override suspend fun chavesExistentes() = dao.chaves().toSet()
    override suspend fun inserir(cliente: Cliente) = dao.inserir(ClienteEntity.deDominio(cliente))
    override suspend fun atualizar(cliente: Cliente) = dao.atualizar(ClienteEntity.deDominio(cliente))
    override suspend fun excluir(id: String) = dao.excluir(id)
    override suspend fun excluirVarios(ids: Collection<String>) = dao.excluirVarios(ids.distinct())
    override suspend fun registrarUltimaMensagem(id: String, dataIso: String) = dao.registrarUltimaMensagem(id, dataIso)
}
