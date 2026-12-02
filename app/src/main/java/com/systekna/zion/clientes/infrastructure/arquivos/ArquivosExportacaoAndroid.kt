package com.systekna.zion.clientes.infrastructure.arquivos

import android.app.Application
import android.net.Uri
import com.systekna.zion.clientes.domain.ArquivosExportacao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Adaptador SAF (Storage Access Framework) para exportar/importar backups sem pedir permissão de armazenamento.
 * Aceita exclusivamente URIs content:// entregues pelos contratos CreateDocument / OpenDocument do Android.
 */
class ArquivosExportacaoAndroid(private val app: Application) : ArquivosExportacao {

    override suspend fun gravar(uri: String, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        if (!uri.startsWith("content://")) return@withContext false
        try {
            app.contentResolver.openOutputStream(Uri.parse(uri), "wt")?.use { out ->
                out.write(bytes)
                out.flush()
                true
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun lerTexto(uri: String, maxBytes: Int): String? = withContext(Dispatchers.IO) {
        if (!uri.startsWith("content://")) return@withContext null
        try {
            app.contentResolver.openInputStream(Uri.parse(uri))?.use { input ->
                val buffer = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val lidos = input.read(buffer)
                    if (lidos < 0) break
                    total += lidos
                    if (total > maxBytes) return@withContext null // proteção anti-DoS/OOM
                    out.write(buffer, 0, lidos)
                }
                String(out.toByteArray(), StandardCharsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }
}
