package com.systekna.zion.clientes.infrastructure.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.Cliente

@Entity(tableName = "clientes", indices = [Index(value = ["chave_celular"], unique = true)])
data class ClienteEntity(
    @PrimaryKey val id: String,
    val nome: String,
    val celular: String,
    @androidx.room.ColumnInfo(name = "chave_celular") val chaveCelular: String,
    /** yyyy-MM-dd ou --MM-dd. */
    val aniversario: String?,
    @androidx.room.ColumnInfo(name = "criado_em") val criadoEm: String,
    @androidx.room.ColumnInfo(name = "atualizado_em") val atualizadoEm: String,
    /** Só a data (yyyy-MM-dd) da última mensagem aberta; null se nunca. */
    @androidx.room.ColumnInfo(name = "ultima_mensagem") val ultimaMensagem: String? = null,
) {
    /** Privacidade: sem dados pessoais em toString. */
    override fun toString() = "ClienteEntity(id=$id, dados=[omitido])"

    fun paraDominio() = Cliente(id, nome, celular, Aniversario.parse(aniversario), criadoEm, atualizadoEm, ultimaMensagem)

    companion object {
        fun deDominio(c: Cliente) = ClienteEntity(c.id, c.nome, c.celular, c.chaveCelular, c.aniversario?.serializar(), c.criadoEm, c.atualizadoEm, c.ultimaMensagem)
    }
}
