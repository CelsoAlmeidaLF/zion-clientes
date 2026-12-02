package com.systekna.zion.clientes.ui.seguranca

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.systekna.zion.clientes.infrastructure.seguranca.BiometriaAndroid
import com.systekna.zion.clientes.infrastructure.seguranca.PreparoBiometria

sealed interface ResultadoBiometria {
    data object Ok : ResultadoBiometria
    /** Tocou em "Usar PIN" ou cancelou: sem mensagem de erro. */
    data object Cancelado : ResultadoBiometria
    /** A biometria do aparelho mudou: a chave foi invalidada. */
    data object Invalidada : ResultadoBiometria
    data class Erro(val mensagem: String) : ResultadoBiometria
}

/**
 * BiometricPrompt da AndroidX, só BIOMETRIC_STRONG (classe 3) e com CryptoObject. O PIN é sempre a alternativa
 * ("Usar PIN"). O sucesso só vale com o CryptoObject devolvido pelo hardware e com a operação de cifra concluída.
 */
fun pedirBiometria(
    activity: FragmentActivity, bio: BiometriaAndroid, titulo: String, subtitulo: String?, aoResultado: (ResultadoBiometria) -> Unit,
) {
    val crypto = when (val p = bio.prepararCrypto()) {
        is PreparoBiometria.Pronto -> p.crypto
        PreparoBiometria.Invalidada -> return aoResultado(ResultadoBiometria.Invalidada)
        PreparoBiometria.Falha -> return aoResultado(ResultadoBiometria.Erro("Não foi possível iniciar a biometria. Use o PIN."))
    }
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(titulo)
        .apply { if (subtitulo != null) setSubtitle(subtitulo) }
        .setNegativeButtonText("Usar PIN")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .setConfirmationRequired(false)
        .build()
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            val cifra = result.cryptoObject?.cipher
            val ok = cifra != null && runCatching { cifra.doFinal(ByteArray(1)) }.isSuccess
            aoResultado(if (ok) ResultadoBiometria.Ok else ResultadoBiometria.Erro("A biometria não foi confirmada pelo aparelho. Use o PIN."))
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            aoResultado(
                when (errorCode) {
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_CANCELED -> ResultadoBiometria.Cancelado
                    BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT ->
                        ResultadoBiometria.Erro("Biometria bloqueada por muitas tentativas. Use o PIN.")
                    else -> ResultadoBiometria.Erro("Biometria indisponível agora. Use o PIN.")
                },
            )
        }
        // onAuthenticationFailed (digital não reconhecida): o próprio prompt deixa tentar de novo.
    })
    try {
        prompt.authenticate(info, crypto)
    } catch (_: Throwable) {
        aoResultado(ResultadoBiometria.Erro("Biometria indisponível agora. Use o PIN."))
    }
}
