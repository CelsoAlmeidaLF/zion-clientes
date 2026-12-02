package com.systekna.zion.clientes.infrastructure.diagnostico

import android.util.Log
import com.systekna.zion.clientes.domain.FormatoRegistro
import com.systekna.zion.clientes.domain.RegistroErro
import com.systekna.zion.clientes.domain.RegistroErros
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Guarda os registros em arquivos de texto num diretório interno do app (filesDir/diagnostico): só este app lê, fora
 * do Room, do backup (allowBackup=false) e de qualquer exportação. Um arquivo por registro, nome ordenável pelo
 * instante. Rotação: no máximo [maxRegistros] registros e cerca de [maxBytes] no total; saem os mais antigos
 * (o mais recente sempre fica). Nenhuma operação lança; falha de disco só vai para o Log, com a classe da exceção.
 */
class RegistroErrosArquivo(
    private val dir: File,
    private val relogioMs: () -> Long = System::currentTimeMillis,
    private val maxRegistros: Int = 200,
    private val maxBytes: Long = 1_000_000,
) : RegistroErros {
    private val sequencia = AtomicInteger()
    private val marcador get() = File(dir, "queda-pendente")

    @Synchronized
    override fun registrar(erro: RegistroErro) {
        try {
            dir.mkdirs()
            val nome = "%013d-%04d.err".format(relogioMs(), sequencia.getAndIncrement() % 10_000)
            File(dir, nome).writeText(FormatoRegistro.serializar(erro))
            if (!erro.tratado) marcador.writeText("1")
            girar()
        } catch (e: Throwable) {
            log("registrar", e)
        }
    }

    @Synchronized
    override fun listar(): List<RegistroErro> = try {
        arquivos().asReversed().mapNotNull { f -> runCatching { FormatoRegistro.ler(f.readText()) }.getOrNull() }
    } catch (e: Throwable) {
        log("listar", e); emptyList()
    }

    @Synchronized
    override fun apagarTudo() {
        try {
            arquivos().forEach { it.delete() }
            marcador.delete()
        } catch (e: Throwable) { log("apagar", e) }
    }

    override fun quedaPendente(): Boolean = try { marcador.isFile } catch (e: Throwable) { false }

    override fun marcarQuedaVista() {
        try { marcador.delete() } catch (e: Throwable) { log("marcar", e) }
    }

    /** Do mais antigo para o mais novo. */
    private fun arquivos(): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".err") }?.sortedBy { it.name }.orEmpty()

    private fun girar() {
        val todos = arquivos().toMutableList()
        var total = todos.sumOf { it.length() }
        while (todos.size > 1 && (todos.size > maxRegistros || total > maxBytes)) {
            val velho = todos.removeAt(0)
            total -= velho.length()
            velho.delete()
        }
    }

    private fun log(acao: String, e: Throwable) {
        // Só a classe: a mensagem pode trazer caminho ou dado.
        runCatching { Log.e("ZionDiagnostico", "falha ao $acao o registro de erros: ${e.javaClass.name}") }
    }

    companion object { const val NOME_DIRETORIO = "diagnostico" }
}
