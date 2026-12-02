package com.systekna.zion.clientes.seguranca

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guardas de regressão lendo o código-fonte (a UI Compose e o Android Keystore não rodam na JVM dos testes):
 * FLAG_SECURE, biometria forte com CryptoObject, campo do PIN, ícones, PIN fora do estado salvo, sem log, sem emoji.
 */
class SegurancaFonteTest {
    private val base = "src/main/java/com/systekna/zion/clientes"
    private fun ler(caminho: String) = File("$base/$caminho").readText()
    private val uiSeg = File("$base/ui/seguranca").walkTopDown().filter { it.isFile }.toList()
    private val todosSeg = uiSeg + File("$base/infrastructure/seguranca").walkTopDown().filter { it.isFile } + File("$base/application/Bloqueio.kt") + File("$base/domain/Seguranca.kt")

    @Test fun flag_secure_so_com_o_pin_ligado_observando_o_portao() {
        val main = ler("ui/MainActivity.kt")
        assertTrue(main.contains("FLAG_SECURE"))
        assertTrue(main.contains("bloqueioGate.bloqueioAtivo.collect"))
        assertTrue(main.contains("if (ativo) window.setFlags"))
        assertTrue(main.contains("else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)"))
    }

    @Test fun o_app_so_e_composto_destrancado_e_apos_configurar_pin_e_a_fila_fica_fora_do_condicional() {
        val main = ler("ui/MainActivity.kt")
        assertTrue(main.contains("configurandoInicial -> TelaConfigurarPinInicial(bloqueioVm, this@MainActivity, c.biometria)"))
        assertTrue(main.contains("trancado -> TelaDesbloqueio(bloqueioVm, this@MainActivity, c.biometria)"))
        assertTrue(main.contains("else -> NavHost("))
        // a fila (ViewModel da Activity) é criada ANTES do condicional: trancar não a descarta
        assertTrue(main.indexOf("val envio = viewModel<EnvioViewModel>") < main.indexOf("configurandoInicial -> TelaConfigurarPinInicial"))
        assertTrue(main.contains("class MainActivity : FragmentActivity()"))
        assertTrue(main.contains("if (!isChangingConfigurations) container.bloqueioGate.aoParar(SystemClock.elapsedRealtime())"))
    }

    @Test fun biometria_so_forte_com_cryptoobject_pin_como_alternativa_e_chave_invalidada_por_novo_cadastro() {
        val prompt = ler("ui/seguranca/BiometriaPrompt.kt")
        assertTrue(prompt.contains("setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)"))
        assertFalse("sem BIOMETRIC_WEAK nem credencial do aparelho", prompt.contains("BIOMETRIC_WEAK") || prompt.contains("DEVICE_CREDENTIAL"))
        assertTrue(prompt.contains("setNegativeButtonText(\"Usar PIN\")"))
        assertTrue(prompt.contains("prompt.authenticate(info, crypto)"))
        assertTrue("sucesso sem CryptoObject não vale", prompt.contains("result.cryptoObject?.cipher") && prompt.contains("cifra != null"))
        val bio = ler("infrastructure/seguranca/BiometriaAndroid.kt")
        assertTrue(bio.contains("setInvalidatedByBiometricEnrollment(true)") && bio.contains("setUserAuthenticationRequired(true)"))
        assertTrue(bio.contains("BiometricManager.Authenticators.BIOMETRIC_STRONG"))
        assertTrue("exige sensor físico de impressão digital", bio.contains("PackageManager.FEATURE_FINGERPRINT"))
    }

    @Test fun pin_sempre_configurado_pelo_teclado_do_proprio_app_e_somente_digital_sem_rosto() {
        val teclado = ler("ui/seguranca/TecladoPin.kt")
        val tela = ler("ui/seguranca/TelaDesbloqueio.kt")
        val inicial = ler("ui/seguranca/TelaConfigurarPinInicial.kt")
        val bloco = ler("ui/seguranca/BlocoBloqueio.kt")
        assertTrue(teclado.contains("R.drawable.ic_fingerprint") && teclado.contains("R.drawable.ic_delete"))
        assertTrue(teclado.contains("R.drawable.ic_eye_off") && teclado.contains("R.drawable.ic_eye"))
        assertTrue(tela.contains("TecladoPin("))
        assertTrue(inicial.contains("TecladoPin("))
        assertTrue(bloco.contains("TecladoPin("))
        assertFalse("Configurações não deve usar teclado do sistema (CampoPin) para configurar/trocar/desligar PIN", bloco.contains("CampoPin("))
        assertFalse("sem menção a digital ou rosto na tela de bloqueio", tela.contains("digital ou rosto", ignoreCase = true))
        assertFalse("sem menção a digital ou rosto em Configurações", bloco.contains("digital ou rosto", ignoreCase = true))
        assertFalse("sem menção a digital ou rosto na configuração inicial", inicial.contains("digital ou rosto", ignoreCase = true))
        for (n in listOf("ic_fingerprint", "ic_delete")) {
            val x = File("src/main/res/drawable/$n.xml").readText()
            assertTrue(n, x.contains("<vector") && x.contains("strokeWidth=\"2\"") && x.contains("strokeLineCap=\"round\""))
        }
    }

    @Test fun keystore_hmac_nao_exportavel_e_sem_exigir_autenticacao() {
        val k = ler("infrastructure/seguranca/SeladorKeystore.kt")
        assertTrue(k.contains("KEY_ALGORITHM_HMAC_SHA256") && k.contains("AndroidKeyStore"))
        assertFalse("a chave do PIN não pode ser invalidada por troca de digital ou de tela de bloqueio", k.contains("setUserAuthenticationRequired(true)"))
    }

    @Test fun campo_do_pin_numerico_oculto_por_padrao_com_olho_vetorial_de_48dp() {
        val c = ler("ui/seguranca/CampoPin.kt")
        assertTrue(c.contains("KeyboardType.NumberPassword"))
        assertTrue(c.contains("PasswordVisualTransformation()"))
        assertTrue(c.contains("var visivel by remember { mutableStateOf(false) }"))
        assertTrue(c.contains("R.drawable.ic_eye_off") && c.contains("R.drawable.ic_eye"))
        assertTrue(c.contains("Modifier.size(Dimens.TouchMin)"))
        assertTrue(c.contains("Mostrar o PIN") && c.contains("Ocultar o PIN"))
        for (n in listOf("ic_eye", "ic_eye_off")) {
            val x = File("src/main/res/drawable/$n.xml").readText()
            assertTrue(n, x.contains("<vector") && x.contains("strokeWidth=\"2\"") && x.contains("strokeLineCap=\"round\""))
        }
    }

    @Test fun o_pin_digitado_nunca_vai_para_o_estado_salvo_nem_para_log() {
        for (f in uiSeg) assertFalse("${f.name} usa rememberSaveable", f.readText().contains("rememberSaveable"))
        for (f in todosSeg) {
            val t = f.readText()
            assertFalse("${f.name} usa Log.", Regex("""\bLog\.[dviwe]\(""").containsMatchIn(t))
            assertFalse("${f.name} imprime", t.contains("println(") || t.contains("printStackTrace"))
        }
    }

    @Test fun sem_emoji_nos_arquivos_novos() {
        val emoji = Regex("[\\x{1F300}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B50}\\x{2B06}-\\x{2B07}\\x{FE0F}]")
        for (f in todosSeg) assertFalse("${f.name} tem emoji", emoji.containsMatchIn(f.readText()))
    }

    @Test fun biometria_manifest_pede_so_use_biometric() {
        val m = File("src/main/AndroidManifest.xml").readText().replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        assertTrue(m.contains("android.permission.USE_BIOMETRIC"))
        assertFalse(m.contains("android.permission.INTERNET"))
        // a biblioteca traz USE_FINGERPRINT por merge: o manifesto precisa removê-la
        assertTrue(m.contains("""<uses-permission android:name="android.permission.USE_FINGERPRINT" tools:node="remove" />"""))
        assertTrue(ler("infrastructure/seguranca/BiometriaAndroid.kt").contains("Build.VERSION.SDK_INT < Build.VERSION_CODES.P"))
    }

    @Test fun configuracao_de_pin_e_direta_sem_textos_explicativos_longos() {
        val bloco = ler("ui/seguranca/BlocoBloqueio.kt")
        val inicial = ler("ui/seguranca/TelaConfigurarPinInicial.kt")
        val tela = ler("ui/seguranca/TelaDesbloqueio.kt")
        assertFalse("sem diálogo explicativo antes de ligar o PIN", bloco.contains("ExplicacaoPinDialog"))
        assertFalse("sem textão de tranca de tela em Configurações", bloco.contains("Ele não cifra os dados"))
        assertFalse("sem etapa de aviso longo no primeiro uso", inicial.contains("Ele não cifra os dados"))
        assertTrue("oferece ativar biometria digital no primeiro uso", inicial.contains("Ativar biometria?") && inicial.contains("Usar impressão digital"))
        assertTrue("Esqueci o PIN continua na tela de desbloqueio", tela.contains("Esqueci o PIN"))
    }

    @Test fun esqueci_o_pin_exige_ciencia_e_digitar_apagar_e_o_pin_fica_fora_do_room() {
        val t = ler("ui/seguranca/TelaDesbloqueio.kt")
        assertTrue(t.contains("ciente && texto.trim().equals(\"APAGAR\", ignoreCase = true)"))
        assertTrue(ler("infrastructure/seguranca/ApagadorAndroid.kt").contains("clearApplicationUserData()"))
        assertEquals(0, File("$base/infrastructure/db").walkTopDown().filter { it.isFile && it.readText().contains("hash", ignoreCase = true) && it.readText().contains("pin", ignoreCase = true) }.count())
    }

    @Test fun tela_de_desbloqueio_consome_toques_e_o_voltar_nao_navega_por_baixo() {
        val t = ler("ui/seguranca/TelaDesbloqueio.kt")
        assertTrue(t.contains("detectTapGestures"))
        assertTrue(t.contains("BackHandler { activity.moveTaskToBack(true) }"))
    }
}
