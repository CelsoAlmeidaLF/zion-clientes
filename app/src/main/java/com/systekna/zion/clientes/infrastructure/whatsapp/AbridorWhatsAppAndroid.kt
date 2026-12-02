package com.systekna.zion.clientes.infrastructure.whatsapp

import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.systekna.zion.clientes.domain.AbridorWhatsApp
import com.systekna.zion.clientes.domain.ResultadoAbertura
import java.lang.ref.WeakReference

/**
 * Abre https://wa.me/... restrito ao WhatsApp (com.whatsapp) e/ou WhatsApp Business (com.whatsapp.w4b).
 * Com os dois instalados, o Android mostra o seletor. Não envia nada: só abre a conversa com o texto
 * preenchido. Usa a Activity visível quando há (o Voltar retorna ao app, essencial na fila); sem ela,
 * cai no contexto da aplicação com NEW_TASK. Visibilidade de pacotes (API 30+) vem do <queries> do manifest.
 */
class AbridorWhatsAppAndroid(private val app: Application) : AbridorWhatsApp {

    @Volatile private var atividade: WeakReference<Activity>? = null

    fun vincular(a: Activity) { atividade = WeakReference(a) }

    fun desvincular(a: Activity) { if (atividade?.get() === a) atividade = null }

    override fun abrir(url: String): ResultadoAbertura {
        val instalados = PACOTES.filter { instalado(it) }
        if (instalados.isEmpty()) return ResultadoAbertura.SEM_WHATSAPP
        val intents = instalados.map { Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(it) }
        val alvo = if (intents.size == 1) intents[0] else
            Intent.createChooser(intents[0], "Abrir com").putExtra(Intent.EXTRA_INITIAL_INTENTS, intents.drop(1).toTypedArray())
        val ctx: Context = atividade?.get() ?: app.also { alvo.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return try {
            ctx.startActivity(alvo)
            ResultadoAbertura.ABERTO
        } catch (e: ActivityNotFoundException) {
            ResultadoAbertura.SEM_WHATSAPP
        } catch (e: RuntimeException) {
            // SecurityException, TransactionTooLargeException (texto enorme) etc.: nunca derruba o app.
            ResultadoAbertura.FALHA
        }
    }

    @Suppress("DEPRECATION")
    private fun instalado(pacote: String): Boolean = try {
        app.packageManager.getPackageInfo(pacote, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        val PACOTES = listOf("com.whatsapp", "com.whatsapp.w4b")
    }
}
