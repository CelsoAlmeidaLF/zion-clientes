package com.systekna.zion.clientes.infrastructure

import androidx.sqlite.db.SupportSQLiteDatabase
import com.systekna.zion.clientes.infrastructure.db.AppDatabase
import com.systekna.zion.clientes.infrastructure.db.MigracaoSql
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import java.sql.DriverManager

/**
 * QA (Thiago): (1) a ligação dos objetos Migration do Room (versões e SQL executado), que o MigracaoTest
 * não cobre porque testa só o SQL; (2) a cadeia 1 para 3 sobre dados reais, incluindo índice único do celular.
 */
class QaMigracaoRoomTest {

    /** SupportSQLiteDatabase falso que só registra execSQL. */
    private fun gravador(sqls: MutableList<String>): SupportSQLiteDatabase =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SupportSQLiteDatabase::class.java)) { _, m, args ->
            if (m.name == "execSQL") sqls += args!![0] as String
            null
        } as SupportSQLiteDatabase

    @Test fun migration_2_3_vai_de_2_para_3_e_executa_exatamente_o_sql_da_coluna_imagem() {
        val m = AppDatabase.MIGRATION_2_3
        assertEquals(2, m.startVersion); assertEquals(3, m.endVersion)
        val sqls = mutableListOf<String>(); m.migrate(gravador(sqls))
        assertEquals(MigracaoSql.v2ParaV3(), sqls)
        assertTrue(sqls.single().startsWith("ALTER TABLE `modelos_mensagem` ADD COLUMN `imagem`"))
        assertTrue("migração não pode destruir dados", sqls.none { it.contains("DROP", true) || it.contains("DELETE", true) })
    }

    @Test fun migration_1_2_continua_de_1_para_2_sem_apagar_clientes() {
        val m = AppDatabase.MIGRATION_1_2
        assertEquals(1, m.startVersion); assertEquals(2, m.endVersion)
        val sqls = mutableListOf<String>(); m.migrate(gravador(sqls))
        assertTrue(sqls.none { it.contains("DROP", true) || it.contains("DELETE", true) })
    }

    @Test fun esquema_3_exportado_e_versao_3_e_o_2_continua_versionado() {
        val dir = File("schemas/com.systekna.zion.clientes.infrastructure.db.AppDatabase")
        assertTrue(File(dir, "1.json").isFile && File(dir, "2.json").isFile && File(dir, "3.json").isFile)
        assertTrue(Regex(""""version"\s*:\s*3""").containsMatchIn(File(dir, "3.json").readText()))
    }

    @Test fun cadeia_1_para_3_preserva_todos_os_campos_do_cliente_e_mantem_o_indice_unico() {
        val dir = File("schemas/com.systekna.zion.clientes.infrastructure.db.AppDatabase")
        fun ddl(v: Int) = Regex(""""tableName"\s*:\s*"([^"]+)"\s*,\s*"createSql"\s*:\s*"((?:[^"\\]|\\.)*)"""")
            .findAll(File(dir, "$v.json").readText()).associate { it.groupValues[1] to it.groupValues[2].replace("\\u0060", "`").replace("\\\"", "\"").replace("\${TABLE_NAME}", it.groupValues[1]) }
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            fun exec(s: String) = c.createStatement().use { it.execute(s) }
            fun q(s: String): List<List<String?>> = c.createStatement().use { st -> st.executeQuery(s).use { rs -> buildList { while (rs.next()) add((1..rs.metaData.columnCount).map { rs.getString(it) }) } } }
            ddl(1).values.forEach { exec(it) }
            exec("CREATE UNIQUE INDEX IF NOT EXISTS `index_clientes_chave_celular` ON `clientes` (`chave_celular`)")
            exec("INSERT INTO clientes VALUES ('id1','Ana D''Ávila','11911112222','11911112222','--02-29','2026-12-01T10:00:00Z','2026-12-01T10:00:00Z')")
            exec("INSERT INTO clientes VALUES ('id2','Bia','11933334444','11933334444','1990-05-04','2026-12-01T11:00:00Z','2026-12-01T11:00:00Z')")
            val antes = q("SELECT id, nome, celular, chave_celular, aniversario, criado_em, atualizado_em FROM clientes ORDER BY id")

            MigracaoSql.v1ParaV2("2026-12-02T00:00:00Z").forEach { exec(it) }
            MigracaoSql.v2ParaV3().forEach { exec(it) }

            assertEquals(antes, q("SELECT id, nome, celular, chave_celular, aniversario, criado_em, atualizado_em FROM clientes ORDER BY id"))
            assertEquals(listOf(null, null), q("SELECT ultima_mensagem FROM clientes ORDER BY id").map { it[0] })
            assertEquals(3, q("SELECT COUNT(*) FROM modelos_mensagem")[0][0]!!.toInt())
            // o índice único do celular sobrevive à cadeia (reimportar não pode duplicar)
            val falhou = runCatching { exec("INSERT INTO clientes (id,nome,celular,chave_celular,aniversario,criado_em,atualizado_em,ultima_mensagem) VALUES ('id3','Dup','11911112222','11911112222',NULL,'x','x',NULL)") }.isFailure
            assertTrue("índice único do celular perdido na migração", falhou)
            // imagem é gravável nos modelos semeados
            exec("UPDATE modelos_mensagem SET imagem='/f/modelos/x.jpg' WHERE id='modelo-aniversario'")
            assertEquals("/f/modelos/x.jpg", q("SELECT imagem FROM modelos_mensagem WHERE id='modelo-aniversario'")[0][0])
        }
    }
}
