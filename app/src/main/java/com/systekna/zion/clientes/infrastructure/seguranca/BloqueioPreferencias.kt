package com.systekna.zion.clientes.infrastructure.seguranca

import android.content.Context
import android.content.SharedPreferences
import com.systekna.zion.clientes.domain.BloqueioRepositorio
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.TempoBloqueio

/**
 * Estado do bloqueio em SharedPreferences próprio ("zion-clientes-seguranca"): fora do Room, fora de qualquer
 * exportação e fora de backup (allowBackup=false e data_extraction_rules excluem tudo). Valor ausente ou
 * inválido cai no padrão seguro de [EstadoBloqueio.DESLIGADO]. O PIN em si NÃO é guardado aqui (Pedro, parte 2).
 */
class BloqueioPreferencias(private val prefs: SharedPreferences) : BloqueioRepositorio {
    constructor(context: Context) : this(context.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE))

    override fun ler(): EstadoBloqueio = EstadoBloqueio(
        ativo = prefs.getBoolean(ATIVO, false),
        temPin = prefs.getBoolean(TEM_PIN, false),
        biometriaAtiva = prefs.getBoolean(BIOMETRIA, false),
        tempoBloqueio = TempoBloqueio.deNome(prefs.getString(TEMPO, null)),
        pinConfiguradoInicialmente = prefs.getBoolean(PIN_CONFIGURADO, false),
    ).normalizado()

    override fun salvar(estado: EstadoBloqueio) {
        val e = estado.normalizado()
        prefs.edit()
            .putBoolean(ATIVO, e.ativo).putBoolean(TEM_PIN, e.temPin).putBoolean(BIOMETRIA, e.biometriaAtiva)
            .putString(TEMPO, e.tempoBloqueio.name)
            .putBoolean(PIN_CONFIGURADO, e.pinConfiguradoInicialmente)
            .apply()
    }

    companion object {
        const val ARQUIVO = "zion-clientes-seguranca"
        private const val ATIVO = "bloqueio_ativo"
        private const val TEM_PIN = "tem_pin"
        private const val BIOMETRIA = "biometria_ativa"
        private const val TEMPO = "tempo_bloqueio"
        private const val PIN_CONFIGURADO = "pin_configurado"
    }
}
