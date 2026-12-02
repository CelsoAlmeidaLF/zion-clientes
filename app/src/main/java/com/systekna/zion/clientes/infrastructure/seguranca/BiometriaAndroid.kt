package com.systekna.zion.clientes.infrastructure.seguranca

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import com.systekna.zion.clientes.domain.Biometria
import com.systekna.zion.clientes.domain.DisponibilidadeBiometria
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Resultado de preparar o CryptoObject do BiometricPrompt. */
sealed interface PreparoBiometria {
    data class Pronto(val crypto: BiometricPrompt.CryptoObject) : PreparoBiometria
    /** Alguém cadastrou (ou removeu) uma biometria no aparelho: a chave foi invalidada. A biometria precisa ser religada com o PIN. */
    data object Invalidada : PreparoBiometria
    data object Falha : PreparoBiometria
}

/**
 * Biometria forte (classe 3) somente por impressão digital, com CryptoObject. O CryptoObject não protege dados
 * (o PIN é tranca de tela); ele existe para duas coisas: (1) o resultado "ok" vem do hardware, não de um booleano que
 * um hook poderia forçar; (2) a chave é invalidada quando alguém cadastra outra digital, fechando o ataque "quem sabe
 * a senha de tela do celular cadastra a própria digital e abre o app".
 *
 * Exige hardware de leitor de impressão digital ([PackageManager.FEATURE_FINGERPRINT]): aparelhos que só tenham
 * reconhecimento de rosto ficam somente com PIN. Só validável em aparelho.
 */
class BiometriaAndroid(private val context: Context) : Biometria {
    override fun disponibilidade(): DisponibilidadeBiometria {
        // Android 8.0/8.1 (API 26-27) precisaria de USE_FINGERPRINT, que removemos do manifesto: só PIN nessas versões.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return DisponibilidadeBiometria.SEM_SENSOR
        val pm = context.packageManager
        // Bloqueia aparelhos que possuem apenas sensor facial (sem leitor físico de impressão digital).
        val temDigital = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        val temRosto = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm.hasSystemFeature(PackageManager.FEATURE_FACE)
        if (temRosto && !temDigital) return DisponibilidadeBiometria.SEM_SENSOR
        return when (BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> DisponibilidadeBiometria.DISPONIVEL
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> DisponibilidadeBiometria.NAO_CADASTRADA
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> DisponibilidadeBiometria.SEM_SENSOR
            else -> DisponibilidadeBiometria.INDISPONIVEL
        }
    }

    override fun prepararChave(): Boolean = try {
        removerChave()
        val b = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            b.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG) // 0 = a cada uso
        } else {
            @Suppress("DEPRECATION") b.setUserAuthenticationValidityDurationSeconds(-1)
        }
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVEDOR).apply { init(b.build()) }.generateKey()
        true
    } catch (_: Exception) { false }

    override fun removerChave() { try { ks().deleteEntry(ALIAS) } catch (_: Exception) { } }

    /** Cipher já inicializado dentro do CryptoObject; a UI o entrega ao BiometricPrompt. */
    fun prepararCrypto(): PreparoBiometria = try {
        val chave = ks().getKey(ALIAS, null) as? SecretKey ?: return PreparoBiometria.Invalidada
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, chave) }
        PreparoBiometria.Pronto(BiometricPrompt.CryptoObject(cipher))
    } catch (_: KeyPermanentlyInvalidatedException) {
        PreparoBiometria.Invalidada
    } catch (_: Exception) {
        PreparoBiometria.Falha
    }

    private fun ks(): KeyStore = KeyStore.getInstance(PROVEDOR).apply { load(null) }

    companion object {
        const val ALIAS = "zion_clientes_biometria"
        private const val PROVEDOR = "AndroidKeyStore"
    }
}
