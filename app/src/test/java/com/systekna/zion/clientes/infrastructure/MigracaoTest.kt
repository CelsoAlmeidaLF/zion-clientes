package com.systekna.zion.clientes.infrastructure

import com.systekna.zion.clientes.infrastructure.db.MigracaoSql
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Migração v1 para v2 contra um SQLite real (sqlite-jdbc, só na JVM de teste). O DDL de partida é lido
 * de schemas/.../1.json e o de chegada é comparado com 2.json, ambos exportados pelo Room: se a migração
 * divergir do que o Room espera, o teste quebra (equivale ao MigrationTestHelper, sem precisar de aparelho).
 */
class MigracaoTest {
    private lateinit var db: Connection
    private val pastaSchemas = File("schemas/com.systekna.zion.clientes.infrastructure.db.AppDatabase")

    private fun createSqls(versao: Int): Map<String, String> {
        val json = File(pastaSchemas, "$versao.json").readText()
        // Extrai cada "tableName" e seu "createSql" sem depender de lib JSON (o org.json do Android é stub na JVM).
        val tabelas = Regex(""""tableName"\s*:\s*"([^"]+)"\s*,\s*"createSql"\s*:\s*"((?:[^"\\]|\\.)*)"""").findAll(json)
        return tabelas.associate { it.groupValues[1] to it.groupValues[2].replace("\\u0060", "`").replace("\\\"", "\"").replace("\${TABLE_NAME}", it.groupValues[1]) }
    }

    @Before fun abrir() { db = DriverManager.getConnection("jdbc:sqlite::memory:") }
    @After fun fechar() { db.close() }

    private fun exec(sql: String) = db.createStatement().use { it.execute(sql) }
    private fun consulta(sql: String): List<List<String?>> = db.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> buildList { while (rs.next()) add((1..rs.metaData.columnCount).map { rs.getString(it) }) } }
    }

    private fun criarV1ComClientes() {
        createSqls(1).values.forEach { exec(it) }
        exec("CREATE UNIQUE INDEX IF NOT EXISTS `index_clientes_chave_celular` ON `clientes` (`chave_celular`)")
        exec("INSERT INTO clientes VALUES ('id1','Ana','11911112222','11911112222','1990-05-04','2026-12-01T10:00:00Z','2026-12-01T10:00:00Z')")
        exec("INSERT INTO clientes VALUES ('id2','Bia','11933334444','11933334444',NULL,'2026-12-01T11:00:00Z','2026-12-01T11:00:00Z')")
    }

    @Test fun migracao_preserva_clientes_e_semeia_tres_modelos() {
        criarV1ComClientes()
        MigracaoSql.v1ParaV2("2026-12-02T00:00:00Z").forEach { exec(it) }

        assertEquals(2, consulta("SELECT COUNT(*) FROM clientes")[0][0]!!.toInt())
        val ana = consulta("SELECT nome, celular, aniversario, criado_em, ultima_mensagem FROM clientes WHERE id='id1'")[0]
        assertEquals(listOf("Ana", "11911112222", "1990-05-04", "2026-12-01T10:00:00Z", null), ana)
        assertNull(consulta("SELECT ultima_mensagem FROM clientes WHERE id='id2'")[0][0])
        assertEquals(
            listOf("Aniversário", "Lembrete de horário", "Promoção"),
            consulta("SELECT titulo FROM modelos_mensagem ORDER BY titulo").map { it[0] },
        )
        assertTrue(consulta("SELECT corpo FROM modelos_mensagem WHERE id='modelo-aniversario'")[0][0]!!.contains("{primeiro_nome}"))
    }

    @Test fun colunas_resultantes_batem_com_o_esquema_2_exportado_pelo_room() {
        criarV1ComClientes()
        MigracaoSql.v1ParaV2("2026-12-02T00:00:00Z").forEach { exec(it) }
        val v2 = createSqls(2)
        for (tabela in listOf("clientes", "modelos_mensagem")) {
            val migrada = consulta("SELECT name, type, \"notnull\", pk FROM pragma_table_info('$tabela') ORDER BY name")
            // Recria a tabela a partir do DDL do Room v2 num banco limpo e compara coluna a coluna.
            DriverManager.getConnection("jdbc:sqlite::memory:").use { limpo ->
                limpo.createStatement().use { it.execute(v2.getValue(tabela)) }
                val esperada = limpo.createStatement().use { st ->
                    st.executeQuery("SELECT name, type, \"notnull\", pk FROM pragma_table_info('$tabela') ORDER BY name").use { rs ->
                        buildList { while (rs.next()) add((1..4).map { rs.getString(it) }) }
                    }
                }
                assertEquals("tabela $tabela", esperada, migrada)
            }
        }
    }

    @Test fun semente_e_idempotente() {
        MigracaoSql.CRIAR_MODELOS.let { exec(it) }
        repeat(2) { MigracaoSql.sementes("2026-12-02T00:00:00Z").forEach { exec(it) } }
        assertEquals(3, consulta("SELECT COUNT(*) FROM modelos_mensagem")[0][0]!!.toInt())
    }

    // ---- v2 para v3: coluna imagem em modelos_mensagem ----

    private fun criarV2ComDados() {
        createSqls(2).values.forEach { exec(it) }
        exec("CREATE UNIQUE INDEX IF NOT EXISTS `index_clientes_chave_celular` ON `clientes` (`chave_celular`)")
        exec("INSERT INTO clientes VALUES ('id1','Ana','11911112222','11911112222','1990-05-04','2026-12-01T10:00:00Z','2026-12-01T10:00:00Z','2026-12-01')")
        exec("INSERT INTO clientes VALUES ('id2','Bia','11933334444','11933334444',NULL,'2026-12-01T11:00:00Z','2026-12-01T11:00:00Z',NULL)")
        MigracaoSql.sementes("2026-12-01T00:00:00Z").forEach { exec(it) }
        exec("INSERT INTO modelos_mensagem VALUES ('meu','Meu modelo','Oi {nome}, até ''breve''','2026-12-01T12:00:00Z','2026-12-01T12:30:00Z')")
    }

    @Test fun v2_para_v3_preserva_clientes_e_modelos_e_deixa_imagem_nula() {
        criarV2ComDados()
        MigracaoSql.v2ParaV3().forEach { exec(it) }

        assertEquals(2, consulta("SELECT COUNT(*) FROM clientes")[0][0]!!.toInt())
        assertEquals(
            listOf("Ana", "11911112222", "1990-05-04", "2026-12-01"),
            consulta("SELECT nome, celular, aniversario, ultima_mensagem FROM clientes WHERE id='id1'")[0],
        )
        assertEquals(4, consulta("SELECT COUNT(*) FROM modelos_mensagem")[0][0]!!.toInt())
        val meu = consulta("SELECT titulo, corpo, criado_em, atualizado_em, imagem FROM modelos_mensagem WHERE id='meu'")[0]
        assertEquals(listOf("Meu modelo", "Oi {nome}, até 'breve'", "2026-12-01T12:00:00Z", "2026-12-01T12:30:00Z", null), meu)
        assertEquals(0, consulta("SELECT COUNT(*) FROM modelos_mensagem WHERE imagem IS NOT NULL")[0][0]!!.toInt())
    }

    @Test fun v2_para_v3_permite_gravar_o_caminho_da_imagem() {
        criarV2ComDados()
        MigracaoSql.v2ParaV3().forEach { exec(it) }
        exec("UPDATE modelos_mensagem SET imagem='/data/user/0/app/files/modelos/meu.jpg' WHERE id='meu'")
        assertEquals("/data/user/0/app/files/modelos/meu.jpg", consulta("SELECT imagem FROM modelos_mensagem WHERE id='meu'")[0][0])
    }

    @Test fun colunas_resultantes_v3_batem_com_o_esquema_3_exportado_pelo_room() {
        criarV2ComDados()
        MigracaoSql.v2ParaV3().forEach { exec(it) }
        val v3 = createSqls(3)
        for (tabela in listOf("clientes", "modelos_mensagem")) {
            val migrada = consulta("SELECT name, type, \"notnull\", pk FROM pragma_table_info('$tabela') ORDER BY name")
            DriverManager.getConnection("jdbc:sqlite::memory:").use { limpo ->
                limpo.createStatement().use { it.execute(v3.getValue(tabela)) }
                val esperada = limpo.createStatement().use { st ->
                    st.executeQuery("SELECT name, type, \"notnull\", pk FROM pragma_table_info('$tabela') ORDER BY name").use { rs ->
                        buildList { while (rs.next()) add((1..4).map { rs.getString(it) }) }
                    }
                }
                assertEquals("tabela $tabela", esperada, migrada)
            }
        }
    }

    @Test fun cadeia_v1_para_v3_termina_com_a_imagem_e_os_tres_modelos() {
        criarV1ComClientes()
        MigracaoSql.v1ParaV2("2026-12-02T00:00:00Z").forEach { exec(it) }
        MigracaoSql.v2ParaV3().forEach { exec(it) }
        assertEquals(3, consulta("SELECT COUNT(*) FROM modelos_mensagem WHERE imagem IS NULL")[0][0]!!.toInt())
        assertEquals(2, consulta("SELECT COUNT(*) FROM clientes")[0][0]!!.toInt())
    }
}
