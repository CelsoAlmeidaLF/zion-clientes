package com.systekna.zion.clientes.infrastructure.whatsapp

import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.domain.AbridorWhatsApp
import com.systekna.zion.clientes.domain.AppWhatsApp
import com.systekna.zion.clientes.domain.PedidoImagem
import com.systekna.zion.clientes.domain.ResultadoAbertura
import java.io.File
import java.lang.ref.WeakReference

/**
 * Abre https://wa.me/... restrito ao WhatsApp (com.whatsapp) e/ou WhatsApp Business (com.whatsapp.w4b).
 * Com os dois instalados, o Android mostra o seletor. Não envia nada: só abre a conversa com o texto
 * preenchido. Usa a Activity visível quando há (o Voltar retorna ao app, essencial na fila); sem ela,
 * cai no contexto da aplicação com NEW_TASK. Visibilidade de pacotes (API 30+) vem do <queries> do manifest.
 */
class AbridorWhatsAppAndroid(private val app: Application, private val reportar: ReportarErro? = null) : AbridorWhatsApp {

    @Volatile private var atividade: WeakReference<Activity>? = null

    fun vincular(a: Activity) { atividade = WeakReference(a) }

    fun desvincular(a: Activity) { if (atividade?.get() === a) atividade = null }

    override fun instalados(): List<AppWhatsApp> = AppWhatsApp.entries.filter { instalado(it.pacote) }

    /**
     * ACTION_SEND com a imagem (URI do FileProvider próprio, só leitura), o texto como legenda e, direto no pacote
     * escolhido, o extra NÃO OFICIAL "jid" para abrir a conversa do cliente. Se o WhatsApp ignorar o jid, ele abre a
     * escolha de contato (a interface avisa). setPackage impede o seletor do sistema: por isso a escolha é do app.
     */
    override fun abrirComImagem(pedido: PedidoImagem): ResultadoAbertura {
        val ctx: Context = atividade?.get() ?: app
        return try {
            val pastaPermitida = File(app.cacheDir, "compartilhar").canonicalFile
            val arquivo = File(pedido.caminhoImagem).canonicalFile
            if (!arquivo.isFile || arquivo.parentFile != pastaPermitida) return ResultadoAbertura.FALHA
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.compartilhar", arquivo)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                if (pedido.texto.isNotEmpty()) putExtra(Intent.EXTRA_TEXT, pedido.texto)
                pedido.jid?.let { putExtra(EXTRA_JID, it) }
                setPackage(pedido.app.pacote)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (ctx === app) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            ResultadoAbertura.ABERTO
        } catch (e: ActivityNotFoundException) {
            ResultadoAbertura.SEM_WHATSAPP
        } catch (e: RuntimeException) {
            // IllegalArgumentException (arquivo fora do FileProvider), SecurityException etc.: nunca derruba o app.
            reportar?.tratado("Enviar pelo WhatsApp (com imagem)", "Não foi possível abrir o WhatsApp.", e, mostrar = false)
            ResultadoAbertura.FALHA
        }
    }

    override fun abrir(url: String): ResultadoAbertura {
        if (!url.startsWith("https://wa.me/")) return ResultadoAbertura.FALHA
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
            reportar?.tratado("Enviar pelo WhatsApp", "Não foi possível abrir o WhatsApp.", e, mostrar = false)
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
        val PACOTES = AppWhatsApp.entries.map { it.pacote }
        /** Extra não oficial: o WhatsApp pode ignorá-lo em versões futuras. */
        const val EXTRA_JID = "jid"
    }
}
