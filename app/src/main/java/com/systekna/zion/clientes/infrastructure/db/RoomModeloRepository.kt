package com.systekna.zion.clientes.infrastructure.db

import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.ModeloRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomModeloRepository(private val dao: ModeloDao) : ModeloRepository {
    override fun observarTodos(): Flow<List<ModeloMensagem>> = dao.observarTodos().map { l -> l.map { it.paraDominio() } }
    override suspend fun buscarPorId(id: String) = dao.buscarPorId(id)?.paraDominio()
    override suspend fun inserir(modelo: ModeloMensagem) = dao.inserir(ModeloEntity.deDominio(modelo))
    override suspend fun atualizar(modelo: ModeloMensagem) = dao.atualizar(ModeloEntity.deDominio(modelo))
    override suspend fun excluir(id: String) = dao.excluir(id)
}
