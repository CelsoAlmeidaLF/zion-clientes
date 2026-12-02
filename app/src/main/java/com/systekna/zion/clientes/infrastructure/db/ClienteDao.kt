package com.systekna.zion.clientes.infrastructure.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ClienteDao {
    @Query("SELECT * FROM clientes ORDER BY nome COLLATE NOCASE")
    abstract fun observarTodos(): Flow<List<ClienteEntity>>

    @Query("SELECT * FROM clientes WHERE id = :id")
    abstract suspend fun buscarPorId(id: String): ClienteEntity?

    @Query("SELECT * FROM clientes WHERE chave_celular = :chave LIMIT 1")
    abstract suspend fun buscarPorChave(chave: String): ClienteEntity?

    @Query("SELECT chave_celular FROM clientes")
    abstract suspend fun chaves(): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun inserir(c: ClienteEntity)

    @Update
    abstract suspend fun atualizar(c: ClienteEntity)

    @Query("UPDATE clientes SET ultima_mensagem = :data WHERE id = :id")
    abstract suspend fun registrarUltimaMensagem(id: String, data: String)

    @Query("DELETE FROM clientes WHERE id = :id")
    abstract suspend fun excluir(id: String)

    @Query("DELETE FROM clientes WHERE id IN (:ids)")
    protected abstract suspend fun excluirLote(ids: List<String>): Int

    /**
     * Exclusão em lote numa única transação Room: ou saem todos ou nenhum. O SQLite limita os parâmetros de uma
     * consulta (999 nas versões antigas), então a lista é fatiada em blocos dentro da mesma transação.
     */
    @Transaction
    open suspend fun excluirVarios(ids: List<String>): Int = ids.chunked(TAMANHO_LOTE).sumOf { excluirLote(it) }

}

private const val TAMANHO_LOTE = 500
