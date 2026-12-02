package com.systekna.zion.clientes.infrastructure.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.systekna.zion.clientes.domain.ModeloMensagem

@Entity(tableName = "modelos_mensagem")
data class ModeloEntity(
    @PrimaryKey val id: String,
    val titulo: String,
    val corpo: String,
    @ColumnInfo(name = "criado_em") val criadoEm: String,
    @ColumnInfo(name = "atualizado_em") val atualizadoEm: String,
    /** Caminho da imagem fixa (filesDir/modelos/<id>.jpg); só o caminho vai para o banco. */
    val imagem: String? = null,
) {
    /** Privacidade: sem dados pessoais em toString. */
    override fun toString() = "ModeloEntity(id=$id, dados=[omitido])"

    fun paraDominio() = ModeloMensagem(id, titulo, corpo, criadoEm, atualizadoEm, imagem)

    companion object {
        fun deDominio(m: ModeloMensagem) = ModeloEntity(m.id, m.titulo, m.corpo, m.criadoEm, m.atualizadoEm, m.imagem)
    }
}
