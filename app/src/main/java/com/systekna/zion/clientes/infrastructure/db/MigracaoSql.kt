package com.systekna.zion.clientes.infrastructure.db

import com.systekna.zion.clientes.domain.ModeloMensagem

/**
 * SQL puro (sem Android) do esquema v1 para v2 e da semeadura dos modelos iniciais.
 * Fica separado da classe Migration para poder ser testado na JVM contra um SQLite real.
 */
object MigracaoSql {
    const val CRIAR_MODELOS =
        "CREATE TABLE IF NOT EXISTS `modelos_mensagem` (`id` TEXT NOT NULL, `titulo` TEXT NOT NULL, " +
            "`corpo` TEXT NOT NULL, `criado_em` TEXT NOT NULL, `atualizado_em` TEXT NOT NULL, PRIMARY KEY(`id`))"

    /** Coluna nova e anulável: os clientes existentes ficam intactos (ultima_mensagem = NULL). */
    const val ADICIONAR_ULTIMA_MENSAGEM = "ALTER TABLE `clientes` ADD COLUMN `ultima_mensagem` TEXT"

    /** v2 para v3: coluna anulável com o caminho da imagem do modelo; clientes e modelos existentes ficam intactos. */
    const val ADICIONAR_IMAGEM_MODELO = "ALTER TABLE `modelos_mensagem` ADD COLUMN `imagem` TEXT"

    fun v2ParaV3(): List<String> = listOf(ADICIONAR_IMAGEM_MODELO)

    private fun literal(s: String) = "'" + s.replace("'", "''") + "'"

    /** INSERTs dos 3 modelos iniciais (instalação nova e migração). */
    fun sementes(agoraIso: String): List<String> = ModeloMensagem.INICIAIS.map { (id, titulo, corpo) ->
        "INSERT OR IGNORE INTO `modelos_mensagem` (`id`, `titulo`, `corpo`, `criado_em`, `atualizado_em`) VALUES " +
            "(${literal(id)}, ${literal(titulo)}, ${literal(corpo)}, ${literal(agoraIso)}, ${literal(agoraIso)})"
    }

    fun v1ParaV2(agoraIso: String): List<String> = listOf(ADICIONAR_ULTIMA_MENSAGEM, CRIAR_MODELOS) + sementes(agoraIso)
}
