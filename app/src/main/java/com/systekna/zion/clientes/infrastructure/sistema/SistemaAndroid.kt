package com.systekna.zion.clientes.infrastructure.sistema

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.systekna.zion.clientes.domain.AbridorLink
import com.systekna.zion.clientes.domain.LeitorAparelho
import com.systekna.zion.clientes.domain.LeitorVersao
import com.systekna.zion.clientes.domain.VersaoApp

/**
 * Abre o link no navegador por ACTION_VIEW. É o navegador que acessa a internet; o app segue sem a permissão
 * INTERNET. Só aceita https (o app só abre links que ele mesmo define).
 */
class NavegadorAndroid(private val context: Context) : AbridorLink {
    override fun abrir(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false // sem navegador instalado: a tela avisa o usuário
        }
    }
}

/** Lê versionName e versionCode do próprio pacote. */
class LeitorVersaoAndroid(private val context: Context) : LeitorVersao {
    override fun ler(): VersaoApp {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return VersaoApp(info.versionName ?: "?", info.longVersionCode)
    }
}

/** Modelo do aparelho e versão do Android, para o cabeçalho do diagnóstico. Não identifica a pessoa. */
class AparelhoAndroid : LeitorAparelho {
    override fun modelo(): String {
        val fabricante = android.os.Build.MANUFACTURER.orEmpty().trim()
        val modelo = android.os.Build.MODEL.orEmpty().trim()
        return if (modelo.startsWith(fabricante, ignoreCase = true)) modelo else "$fabricante $modelo".trim()
    }

    override fun api(): Int = android.os.Build.VERSION.SDK_INT
}
