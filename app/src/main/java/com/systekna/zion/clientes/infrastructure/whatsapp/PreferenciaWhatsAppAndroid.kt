package com.systekna.zion.clientes.infrastructure.whatsapp

import android.app.Application
import android.content.Context
import com.systekna.zion.clientes.domain.AppWhatsApp
import com.systekna.zion.clientes.domain.PreferenciaWhatsApp

/** Guarda só qual WhatsApp usar no envio com imagem (SharedPreferences local, fora de qualquer backup). */
class PreferenciaWhatsAppAndroid(app: Application) : PreferenciaWhatsApp {
    private val prefs = app.getSharedPreferences("zion-clientes-prefs", Context.MODE_PRIVATE)

    override var preferido: AppWhatsApp?
        get() = prefs.getString(CHAVE, null)?.let { nome -> AppWhatsApp.entries.firstOrNull { it.name == nome } }
        set(v) { prefs.edit().apply { if (v == null) remove(CHAVE) else putString(CHAVE, v.name) }.apply() }

    private companion object { const val CHAVE = "whatsapp_preferido" }
}
