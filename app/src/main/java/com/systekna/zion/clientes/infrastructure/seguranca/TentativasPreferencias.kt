package com.systekna.zion.clientes.infrastructure.seguranca

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import com.systekna.zion.clientes.domain.RelogioSeguranca
import com.systekna.zion.clientes.domain.TentativasPin
import com.systekna.zion.clientes.domain.TentativasRepositorio

/**
 * Tentativas erradas do PIN em SharedPreferences próprio. Grava com commit() (síncrono): a tentativa precisa estar em
 * disco antes de o PIN ser conferido, mesmo se o processo morrer no meio. Valores fora da faixa viram o neutro.
 */
class TentativasPreferencias(private val prefs: SharedPreferences) : TentativasRepositorio {
    constructor(context: Context) : this(context.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE))

    override fun ler() = TentativasPin(
        falhas = prefs.getInt(FALHAS, 0).coerceIn(0, 1_000_000),
        esperaMs = prefs.getLong(ESPERA, 0),
        desdeMs = prefs.getLong(DESDE, 0),
        idBoot = prefs.getLong(BOOT, 0),
    )

    override fun salvar(t: TentativasPin) {
        prefs.edit().putInt(FALHAS, t.falhas).putLong(ESPERA, t.esperaMs).putLong(DESDE, t.desdeMs).putLong(BOOT, t.idBoot).commit()
    }

    override fun limpar() { prefs.edit().clear().commit() }

    companion object {
        const val ARQUIVO = "zion-clientes-tentativas"
        private const val FALHAS = "falhas"
        private const val ESPERA = "espera_ms"
        private const val DESDE = "desde_ms"
        private const val BOOT = "id_boot"
    }
}

/** Relógio monotônico do sistema + contador de boots (Settings.Global.BOOT_COUNT, sem permissão). */
class RelogioAndroid(private val context: Context) : RelogioSeguranca {
    override fun agoraMs(): Long = SystemClock.elapsedRealtime()
    override fun idBoot(): Long = try {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1).toLong()
    } catch (_: Exception) { -1L }
}
