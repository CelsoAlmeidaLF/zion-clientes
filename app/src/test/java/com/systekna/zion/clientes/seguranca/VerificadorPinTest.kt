package com.systekna.zion.clientes.seguranca

import com.systekna.zion.clientes.infrastructure.seguranca.ComparacaoSegura
import com.systekna.zion.clientes.infrastructure.seguranca.VerificadorPin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64

/** Verificador do PIN: hash com KDF e sal, selo do Keystore, comparação em tempo constante, PIN em claro nunca gravado. */
class VerificadorPinTest {
    private fun novo(p: PrefsMemoria = PrefsMemoria(), s: SeladorFalso = SeladorFalso(), iter: Int = 1_000) = Triple(VerificadorPin(p, s, iter), p, s)
    private fun pin(s: String) = s.toCharArray()

    @Test fun define_e_verifica_certo_e_errado() {
        val (v, _, _) = novo()
        assertTrue(v.definirPin(pin("482915")))
        assertTrue(v.verificarPin(pin("482915")))
        assertFalse(v.verificarPin(pin("482916")))
        assertFalse(v.verificarPin(pin("000000")))
    }

    @Test fun formato_invalido_nao_grava_nem_confere() {
        val (v, p, _) = novo()
        for (ruim in listOf("12345", "1234567", "12a456", "      ", "", "١٢٣٤٥٦")) {
            assertFalse(ruim, v.definirPin(pin(ruim)))
        }
        assertTrue(p.mapa.isEmpty())
        v.definirPin(pin("482915"))
        assertFalse(v.verificarPin(pin("48291")))
        assertFalse(v.verificarPin(pin("4829155")))
    }

    @Test fun o_pin_em_claro_nunca_e_gravado_e_o_hash_nao_e_o_pin() {
        val (v, p, _) = novo()
        v.definirPin(pin("482915"))
        val gravado = p.tudoComoTexto()
        assertFalse(gravado.contains("482915"))
        // nem em base64 do próprio PIN
        assertFalse(gravado.contains(Base64.getEncoder().encodeToString("482915".toByteArray())))
        assertEquals(setOf("modo", "iteracoes", "sal", "hash"), p.mapa.keys)
    }

    @Test fun sal_de_16_bytes_aleatorio_muda_o_hash_do_mesmo_pin() {
        val (v1, p1, _) = novo(); val (v2, p2, _) = novo()
        v1.definirPin(pin("482915")); v2.definirPin(pin("482915"))
        val sal1 = Base64.getDecoder().decode(p1.mapa["sal"] as String)
        assertEquals(16, sal1.size)
        assertNotEquals(p1.mapa["sal"], p2.mapa["sal"])
        assertNotEquals(p1.mapa["hash"], p2.mapa["hash"])
        // redefinir o mesmo PIN no mesmo verificador também troca o sal
        val antes = p1.mapa["sal"]; v1.definirPin(pin("482915"))
        assertNotEquals(antes, p1.mapa["sal"])
    }

    @Test fun kdf_padrao_e_pbkdf2_sha256_com_600_mil_iteracoes_e_hash_de_256_bits() {
        val p = PrefsMemoria()
        val v = VerificadorPin(p, SeladorFalso()) // iterações padrão
        assertTrue(v.definirPin(pin("482915")))
        assertEquals(600_000, p.mapa["iteracoes"])
        assertEquals(32, Base64.getDecoder().decode(p.mapa["hash"] as String).size)
        assertTrue(v.verificarPin(pin("482915")))
        assertFalse(v.verificarPin(pin("482914")))
        val src = File("src/main/java/com/systekna/zion/clientes/infrastructure/seguranca/VerificadorPin.kt").readText()
        assertTrue(src.contains("PBKDF2WithHmacSHA256"))
        assertTrue(src.contains("const val ITERACOES_PADRAO = 600_000"))
    }

    @Test fun com_keystore_o_hash_e_selado_e_difere_do_pbkdf2_puro() {
        val (v, p, s) = novo()
        v.definirPin(pin("482915"))
        assertEquals(VerificadorPin.MODO_KEYSTORE, p.mapa["modo"])
        assertTrue(s.chavePresente())
        val selado = p.mapa["hash"]
        val (v2, p2, _) = novo(s = SeladorFalso(keystoreOk = false))
        v2.definirPin(pin("482915"))
        assertEquals(VerificadorPin.MODO_SO_PBKDF2, p2.mapa["modo"])
        assertNotEquals(selado, p2.mapa["hash"])
    }

    @Test fun copiar_so_o_arquivo_de_preferencias_nao_basta_sem_a_chave_do_keystore() {
        val (v, p, _) = novo()
        v.definirPin(pin("482915"))
        // atacante com o arquivo copiado, mas outro aparelho (outra chave): o PIN certo não confere
        val outro = VerificadorPin(p, SeladorFalso().also { it.criarChave() }, 1_000)
        assertFalse(outro.verificarPin(pin("482915")))
    }

    @Test fun chave_do_keystore_perdida_falha_fechado_e_o_verificador_fica_inutilizavel() {
        val (v, _, s) = novo()
        v.definirPin(pin("482915"))
        assertTrue(v.verificadorUtilizavel())
        s.perderChave()
        assertFalse(v.verificarPin(pin("482915")))
        assertFalse(v.verificadorUtilizavel())
    }

    @Test fun sem_keystore_ao_definir_grava_so_pbkdf2_e_ainda_confere() {
        val (v, _, _) = novo(s = SeladorFalso(keystoreOk = false))
        assertTrue(v.definirPin(pin("482915")))
        assertTrue(v.verificadorUtilizavel())
        assertTrue(v.verificarPin(pin("482915")))
        assertFalse(v.verificarPin(pin("482916")))
    }

    @Test fun dados_adulterados_ou_corrompidos_nunca_aceitam() {
        val (v, p, _) = novo()
        v.definirPin(pin("482915"))
        val hash = p.mapa["hash"]; val iter = p.mapa["iteracoes"]
        p.mapa["hash"] = "AAAA"; assertFalse(v.verificarPin(pin("482915")))
        p.mapa["hash"] = "###não-base64###"; assertFalse(v.verificarPin(pin("482915")))
        p.mapa["hash"] = hash
        p.mapa["iteracoes"] = 1; assertFalse(v.verificarPin(pin("482915")))
        p.mapa["iteracoes"] = Int.MAX_VALUE; assertFalse(v.verificarPin(pin("482915")))
        p.mapa["iteracoes"] = iter
        p.mapa["modo"] = "outro"; assertFalse(v.verificarPin(pin("482915")))
        p.mapa["modo"] = VerificadorPin.MODO_KEYSTORE
        assertTrue(v.verificarPin(pin("482915")))
    }

    @Test fun remover_apaga_o_verificador_e_a_chave() {
        val (v, p, s) = novo()
        v.definirPin(pin("482915"))
        v.removerPin()
        assertTrue(p.mapa.isEmpty())
        assertFalse(s.chavePresente())
        assertFalse(v.verificarPin(pin("482915")))
        assertFalse(v.verificadorUtilizavel())
    }

    @Test fun sem_pin_definido_nada_confere() {
        val (v, _, _) = novo()
        assertFalse(v.verificarPin(pin("482915")))
        assertFalse(v.verificadorUtilizavel())
    }

    // --- comparação em tempo constante
    @Test fun comparacao_segura_e_correta_em_todos_os_casos() {
        val a = ByteArray(32) { it.toByte() }
        assertTrue(ComparacaoSegura.igual(a, a.copyOf()))
        for (i in a.indices) { // diferença em qualquer posição (primeiro, meio, último byte)
            val b = a.copyOf(); b[i] = (b[i].toInt() xor 1).toByte()
            assertFalse("posição $i", ComparacaoSegura.igual(a, b))
        }
        assertFalse(ComparacaoSegura.igual(a, a.copyOf(31)))
        assertFalse(ComparacaoSegura.igual(a.copyOf(31), a))
        assertFalse(ComparacaoSegura.igual(a, a + byteArrayOf(0))) // prefixo + zero não pode casar
        assertTrue(ComparacaoSegura.igual(ByteArray(0), ByteArray(0)))
        assertFalse(ComparacaoSegura.igual(ByteArray(0), byteArrayOf(0)))
    }

    @Test fun o_verificador_compara_o_hash_so_pela_comparacao_segura() {
        val src = File("src/main/java/com/systekna/zion/clientes/infrastructure/seguranca/VerificadorPin.kt").readText()
        assertTrue(src.contains("ComparacaoSegura.igual(comparavel, esperado)"))
        // nenhuma comparação "rápida" (que sai no primeiro byte diferente) sobre o hash
        assertFalse(src.contains("contentEquals")); assertFalse(src.contains("Arrays.equals")); assertFalse(Regex("""esperado\s*==""").containsMatchIn(src))
        // o laço de ComparacaoSegura não tem saída antecipada
        val corpo = src.substringAfter("object ComparacaoSegura").substringBefore("/**\n * Verificador")
        assertFalse(corpo.contains("return false")); assertFalse(corpo.contains("break"))
    }

    @Test fun pbkdf2_do_verificador_confere_com_o_javax_crypto_independente() {
        val (v, p, _) = novo(s = SeladorFalso(keystoreOk = false), iter = 2_000)
        v.definirPin(pin("482915"))
        val sal = Base64.getDecoder().decode(p.mapa["sal"] as String)
        val esperado = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(javax.crypto.spec.PBEKeySpec("482915".toCharArray(), sal, 2_000, 256)).encoded
        assertArrayEquals(esperado, Base64.getDecoder().decode(p.mapa["hash"] as String))
    }
}
