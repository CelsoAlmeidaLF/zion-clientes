package com.systekna.zion.clientes.infrastructure

import android.content.SharedPreferences
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.TempoBloqueio
import com.systekna.zion.clientes.infrastructure.seguranca.BloqueioPreferencias
import org.junit.Assert.assertEquals
import org.junit.Test

/** SharedPreferences em memória (a JVM de teste não tem o do Android). */
private class PrefsFalso : SharedPreferences {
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
        override fun putString(k: String, v: String?) = apply { novo[k] = v }
        override fun putStringSet(k: String, v: MutableSet<String>?) = apply { novo[k] = v }
        override fun putInt(k: String, v: Int) = apply { novo[k] = v }
        override fun putLong(k: String, v: Long) = apply { novo[k] = v }
        override fun putFloat(k: String, v: Float) = apply { novo[k] = v }
        override fun putBoolean(k: String, v: Boolean) = apply { novo[k] = v }
        override fun remove(k: String) = apply { novo[k] = null }
        override fun clear() = apply { mapa.clear() }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() { novo.forEach { (k, v) -> if (v == null) mapa.remove(k) else mapa[k] = v } }
    }
}

class BloqueioPreferenciasTest {
    @Test fun sem_nada_gravado_le_o_padrao_seguro() {
        assertEquals(EstadoBloqueio.DESLIGADO, BloqueioPreferencias(PrefsFalso()).ler())
    }

    @Test fun grava_e_le_de_volta() {
        val r = BloqueioPreferencias(PrefsFalso())
        val e = EstadoBloqueio(true, true, true, TempoBloqueio.APOS_15_MINUTOS, pinConfiguradoInicialmente = true)
        r.salvar(e)
        assertEquals(e, r.ler())
    }

    @Test fun preserva_pin_configurado_inicialmente_mesmo_apos_desligar() {
        val r = BloqueioPreferencias(PrefsFalso())
        val desligado = EstadoBloqueio(ativo = false, temPin = false, biometriaAtiva = false, pinConfiguradoInicialmente = true)
        r.salvar(desligado)
        val lido = r.ler()
        assertEquals(desligado, lido)
        assertEquals(false, lido.precisaConfigurarPin)
    }

    @Test fun valores_incoerentes_ou_tempo_invalido_voltam_ao_seguro() {
        val p = PrefsFalso().apply { mapa["bloqueio_ativo"] = true; mapa["biometria_ativa"] = true; mapa["tempo_bloqueio"] = "xyz" }
        assertEquals(EstadoBloqueio.DESLIGADO, BloqueioPreferencias(p).ler())
    }

    @Test fun salvar_incoerente_grava_normalizado() {
        val p = PrefsFalso()
        val r = BloqueioPreferencias(p)
        r.salvar(EstadoBloqueio(ativo = true, temPin = false, biometriaAtiva = true))
        assertEquals(false, p.mapa["bloqueio_ativo"]); assertEquals(false, p.mapa["biometria_ativa"])
    }
}
