package com.systekna.zion.clientes.infrastructure.seguranca

import android.app.ActivityManager
import android.content.Context
import com.systekna.zion.clientes.domain.ApagadorDeDados

/**
 * "Apagar tudo e recomeçar": pede ao sistema o mesmo que Configurações do Android > Apps > Armazenamento > Limpar
 * dados. O Android apaga o banco, os arquivos, o cache, as preferências e as chaves do Keystore do app e encerra o
 * processo; o app reabre como recém-instalado. Não há como o app ler nada nesse caminho. Só validável em aparelho.
 */
class ApagadorAndroid(private val context: Context) : ApagadorDeDados {
    override fun apagarTudo(): Boolean = try {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData()
    } catch (_: Exception) { false }
}
