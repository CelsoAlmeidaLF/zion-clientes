package com.systekna.zion.clientes.infrastructure.seguranca

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import com.systekna.zion.clientes.domain.Selador
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Chave HMAC-SHA-256 no Android Keystore (não exportável; no TEE ou StrongBox quando o aparelho tem). Usada só para
 * selar o hash do PIN. Não exige autenticação do usuário: a chave não pode ser invalidada por troca de tela de bloqueio
 * ou de digital (isso derrubaria o PIN sem o usuário errar nada). Perdeu a chave: só "Esqueci o PIN".
 * Só validável em aparelho (o Keystore não existe na JVM dos testes).
 */
class SeladorKeystore(private val alias: String = ALIAS) : Selador {
    override fun criarChave(): Boolean {
        for (strongBox in listOf(true, false)) {
            try {
                val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .apply { if (strongBox) setIsStrongBoxBacked(true) }
                    .build()
                KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, PROVEDOR).apply { init(spec) }.generateKey()
                return true
            } catch (_: StrongBoxUnavailableException) {
                continue
            } catch (_: Exception) {
                if (!strongBox) return false
            }
        }
        return false
    }

    override fun selar(dados: ByteArray): ByteArray? = try {
        val chave = ks().getKey(alias, null) as? SecretKey
        if (chave == null) null else Mac.getInstance("HmacSHA256").apply { init(chave) }.doFinal(dados)
    } catch (_: Exception) { null }

    override fun chavePresente(): Boolean = try { ks().containsAlias(alias) } catch (_: Exception) { false }

    override fun remover() { try { ks().deleteEntry(alias) } catch (_: Exception) { } }

    private fun ks(): KeyStore = KeyStore.getInstance(PROVEDOR).apply { load(null) }

    companion object {
        const val ALIAS = "zion_clientes_pin_hmac"
        private const val PROVEDOR = "AndroidKeyStore"
    }
}
