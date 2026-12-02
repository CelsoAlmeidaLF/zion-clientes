package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.ArquivoExportado
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.ExportadorClientes
import com.systekna.zion.clientes.domain.FormatoExportacao
import com.systekna.zion.clientes.domain.LeitorBackupClientes
import com.systekna.zion.clientes.domain.ResumoImportacaoBackup
import com.systekna.zion.clientes.domain.Telefone
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate

/** Exporta a base local de clientes nos formatos CSV, JSON ou Excel (.xlsx), 100% offline. */
class ExportarClientes(
    private val repositorio: ClienteRepository,
    private val relogio: () -> Instant = Instant::now,
    private val hoje: () -> LocalDate = LocalDate::now,
) {
    suspend operator fun invoke(formato: FormatoExportacao): ArquivoExportado {
        val clientes = repositorio.observarTodos().first()
        return ExportadorClientes.exportar(clientes, formato, relogio(), hoje())
    }
}

/** Restaura clientes de um arquivo de backup JSON ou CSV, deduplicando por chave de celular. */
class ImportarBackupClientes(
    private val repositorio: ClienteRepository,
    private val relogio: () -> Instant = Instant::now,
) {
    suspend operator fun invoke(conteudo: String): ResumoImportacaoBackup {
        val registros = LeitorBackupClientes.ler(conteudo)
        if (registros.isEmpty()) return ResumoImportacaoBackup(0, 0, 0)
        val chaves = repositorio.chavesExistentes().toMutableSet()
        var importados = 0
        var jaExistiam = 0
        var ignorados = 0
        for (reg in registros) {
            val digitos = Telefone.somenteDigitos(reg.celular)
            if (digitos.isEmpty()) {
                ignorados++
                continue
            }
            val celular = Telefone.normalizar(reg.celular)
            val chave = Telefone.chave(celular)
            if (!chaves.add(chave)) {
                jaExistiam++
                continue
            }
            val nome = reg.nome.trim().ifEmpty { Telefone.formatar(celular) }
            val novo = Cliente.novo(
                nome = nome,
                celular = celular,
                aniversario = Aniversario.parse(reg.aniversario),
                agora = relogio(),
            ).copy(ultimaMensagem = LeitorBackupClientes.sanitizarDataIso(reg.ultimaMensagem))
            repositorio.inserir(novo)
            importados++
        }
        return ResumoImportacaoBackup(importados, jaExistiam, ignorados)
    }
}
