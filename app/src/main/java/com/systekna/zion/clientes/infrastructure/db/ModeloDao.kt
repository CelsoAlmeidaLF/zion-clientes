package com.systekna.zion.clientes.infrastructure.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ModeloDao {
    @Query("SELECT * FROM modelos_mensagem ORDER BY titulo COLLATE NOCASE")
    fun observarTodos(): Flow<List<ModeloEntity>>

    @Query("SELECT * FROM modelos_mensagem WHERE id = :id")
    suspend fun buscarPorId(id: String): ModeloEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun inserir(m: ModeloEntity)

    @Update
    suspend fun atualizar(m: ModeloEntity)

    @Query("DELETE FROM modelos_mensagem WHERE id = :id")
    suspend fun excluir(id: String)
}
