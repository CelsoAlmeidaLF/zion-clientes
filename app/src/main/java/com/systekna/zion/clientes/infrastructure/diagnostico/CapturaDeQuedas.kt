package com.systekna.zion.clientes.infrastructure.diagnostico

import com.systekna.zion.clientes.application.ReportarErro

/**
 * Registra a queda (exceção não tratada) e DEPOIS entrega ao handler anterior, então o app fecha e o sistema reage
 * exatamente como antes. Gravar nunca pode piorar a falha original.
 */
object CapturaDeQuedas {
    fun instalar(reportar: ReportarErro) {
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, erro ->
            try { reportar.queda(thread.name, erro) } catch (_: Throwable) { }
            anterior?.uncaughtException(thread, erro)
        }
    }
}
