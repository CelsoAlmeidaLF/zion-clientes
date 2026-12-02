package com.systekna.zion.clientes.infrastructure.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClienteDao {
    @Query("SELECT * FROM clientes ORDER BY nome COLLATE NOCASE")
    fun observarTodos(): Flow<List<ClienteEntity>>

    @Query("SELECT * FROM clientes WHERE id = :id")
    suspend fun buscarPorId(id: String): ClienteEntity?

    @Query("SELECT * FROM clientes WHERE chave_celular = :chave LIMIT 1")
    suspend fun buscarPorChave(chave: String): ClienteEntity?

    @Query("SELECT chave_celular FROM clientes")
    suspend fun chaves(): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun inserir(c: ClienteEntity)

    @Update
    suspend fun atualizar(c: ClienteEntity)

    @Query("UPDATE clientes SET ultima_mensagem = :data WHERE id = :id")
    suspend fun registrarUltimaMensagem(id: String, data: String)

    @Query("DELETE FROM clientes WHERE id = :id")
    suspend fun excluir(id: String)
}
