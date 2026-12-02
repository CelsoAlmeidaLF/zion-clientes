package com.systekna.zion.clientes.ui.diagnostico

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle

/**
 * Copiar e compartilhar o texto do diagnóstico. Só por toque da pessoa: o app não tem INTERNET, quem leva o texto
 * adiante é o app escolhido por ela. Devolvem false em vez de lançar (TransactionTooLargeException, sem app, etc.).
 */
object AcoesTexto {
    fun copiar(contexto: Context, texto: String, rotulo: String = "Registro de erros"): Boolean = try {
        val clip = ClipData.newPlainText(rotulo, texto)
        // Android 13+: esconde o texto na pré-visualização da área de transferência.
        if (Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        }
        (contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
        true
    } catch (_: Exception) {
        false
    }

    fun compartilhar(contexto: Context, texto: String, assunto: String = "ZION Clientes: registro de erros"): Boolean = try {
        val envio = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, assunto)
            putExtra(Intent.EXTRA_TEXT, texto)
        }
        contexto.startActivity(Intent.createChooser(envio, "Compartilhar registro"))
        true
    } catch (_: Exception) {
        false
    }
}
