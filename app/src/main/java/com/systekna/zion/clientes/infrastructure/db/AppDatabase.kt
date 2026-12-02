package com.systekna.zion.clientes.infrastructure.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant

@Database(entities = [ClienteEntity::class, ModeloEntity::class], version = 3, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun clienteDao(): ClienteDao
    abstract fun modeloDao(): ModeloDao

    companion object {
        /** v1 para v2: coluna ultima_mensagem em clientes + tabela de modelos já com os 3 iniciais. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MigracaoSql.v1ParaV2(Instant.now().toString()).forEach { db.execSQL(it) }
            }
        }

        /** v2 para v3: coluna imagem em modelos_mensagem. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MigracaoSql.v2ParaV3().forEach { db.execSQL(it) }
            }
        }

        /** Instalação nova: semeia os modelos iniciais (só na criação; excluí-los não os recria). */
        private val semente = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                MigracaoSql.sementes(Instant.now().toString()).forEach { db.execSQL(it) }
            }
        }

        fun criar(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "zion-clientes.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(semente)
                .build()
    }
}
