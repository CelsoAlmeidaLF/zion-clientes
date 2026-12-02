package com.systekna.zion.clientes.seguranca

import android.content.SharedPreferences
import com.systekna.zion.clientes.domain.ApagadorDeDados
import com.systekna.zion.clientes.domain.Biometria
import com.systekna.zion.clientes.domain.BloqueioRepositorio
import com.systekna.zion.clientes.domain.DisponibilidadeBiometria
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.RelogioSeguranca
import com.systekna.zion.clientes.domain.Selador
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** SharedPreferences em memória (a JVM de teste não tem o do Android). */
class PrefsMemoria : SharedPreferences {
    val mapa = mutableMapOf<String, Any?>()
    override fun getAll(): MutableMap<String, *> = mapa
    override fun getString(k: String, d: String?) = mapa[k] as? String ?: d
    override fun getStringSet(k: String, d: MutableSet<String>?) = d
    override fun getInt(k: String, d: Int) = mapa[k] as? Int ?: d
    override fun getLong(k: String, d: Long) = mapa[k] as? Long ?: d
    override fun getFloat(k: String, d: Float) = mapa[k] as? Float ?: d
    override fun getBoolean(k: String, d: Boolean) = mapa[k] as? Boolean ?: d
    override fun contains(k: String) = mapa.containsKey(k)
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        val novo = mutableMapOf<String, Any?>()
        var limpar = false
        override fun putString(k: String, v: String?) = apply { novo[k] = v }
        override fun putStringSet(k: String, v: MutableSet<String>?) = apply { novo[k] = v }
        override fun putInt(k: String, v: Int) = apply { novo[k] = v }
        override fun putLong(k: String, v: Long) = apply { novo[k] = v }
        override fun putFloat(k: String, v: Float) = apply { novo[k] = v }
        override fun putBoolean(k: String, v: Boolean) = apply { novo[k] = v }
        override fun remove(k: String) = apply { novo[k] = null }
        override fun clear() = apply { limpar = true }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() {
            if (limpar) mapa.clear()
            novo.forEach { (k, v) -> if (v == null) mapa.remove(k) else mapa[k] = v }
        }
    }

    /** Tudo o que está gravado, como texto (para procurar o PIN em claro). */
    fun tudoComoTexto(): String = mapa.entries.joinToString("\n") { "${it.key}=${it.value}" }
}

class RepoBloqueioFalso(var estado: EstadoBloqueio = EstadoBloqueio.DESLIGADO) : BloqueioRepositorio {
    override fun ler() = estado
    override fun salvar(estado: EstadoBloqueio) { this.estado = estado.normalizado() }
}

class RelogioFalso(var agora: Long = 1_000_000, var boot: Long = 1) : RelogioSeguranca {
    override fun agoraMs() = agora
    override fun idBoot() = boot
    fun avancar(ms: Long) { agora += ms }
}

/** Keystore de mentira: HMAC-SHA-256 com uma chave só em memória; dá para "perder" a chave ou indisponibilizar o Keystore. */
class SeladorFalso(var keystoreOk: Boolean = true) : Selador {
    private var chave: ByteArray? = null
    var criadas = 0
    override fun criarChave(): Boolean {
        if (!keystoreOk) return false
        criadas++
        chave = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        return true
    }
    override fun selar(dados: ByteArray): ByteArray? {
        val k = chave ?: return null
        return Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(k, "HmacSHA256")) }.doFinal(dados)
    }
    override fun chavePresente() = chave != null
    override fun remover() { chave = null }
    fun perderChave() { chave = null }
}

class BiometriaFalsa(var disp: DisponibilidadeBiometria = DisponibilidadeBiometria.DISPONIVEL) : Biometria {
    var chave = false
    override fun disponibilidade() = disp
    override fun prepararChave(): Boolean { chave = true; return true }
    override fun removerChave() { chave = false }
}

class ApagadorFalso(var aceita: Boolean = true) : ApagadorDeDados {
    var chamadas = 0
    override fun apagarTudo(): Boolean { chamadas++; return aceita }
}
