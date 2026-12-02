package com.systekna.zion.clientes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder
import java.time.LocalDate

/** Casos de borda do QA (Thiago) para o link wa.me e a renderização de variáveis. */
class QaBordaWhatsAppTest {
    private fun decod(url: String) = URLDecoder.decode(url.substringAfter("?text="), "UTF-8")

    @Test fun acentos_e_cedilha_em_utf8_percent() {
        assertEquals("https://wa.me/5511912345678?text=A%C3%A7%C3%A3o%20%C3%A9%20%C3%B3timo", WhatsAppLink.url("11912345678", "Ação é ótimo"))
    }

    @Test fun quebra_de_linha_vira_0A_e_crlf_vira_0D0A() {
        assertEquals("a%0Ab", WhatsAppLink.codificar("a\nb"))
        assertEquals("a%0D%0Ab", WhatsAppLink.codificar("a\r\nb"))
    }

    @Test fun reservados_e_comercial_mais_cerquilha_nao_quebram_o_link() {
        val t = "Fulano & Cia + 50% #promo ?x=1 /a"
        val url = WhatsAppLink.url("11912345678", t)!!
        val query = url.substringAfter("?text=")
        assertFalse(query.contains('&')); assertFalse(query.contains('#')); assertFalse(query.contains('+')); assertFalse(query.contains(' '))
        assertEquals(1, url.count { it == '?' })  // só o "?" estrutural
        assertEquals(t, decod(url))
    }

    @Test fun emoji_vindo_do_contato_faz_ida_e_volta_com_par_substituto() {
        val nome = "Ana 😀 Souza 👩‍👧"
        val url = WhatsAppLink.url("11912345678", Mensagem.renderizar("Oi {nome}!", nome, null))!!
        assertTrue(url.contains("%F0%9F%98%80"))   // U+1F600 em 4 bytes UTF-8
        assertEquals("Oi $nome!", decod(url))
    }

    @Test fun surrogate_solto_nao_derruba_o_app() {
        val url = WhatsAppLink.url("11912345678", "Oi \uD83D fim")
        assertTrue(url != null && url.startsWith("https://wa.me/5511912345678?text=Oi%20"))
    }

    @Test fun celular_de_10_digitos_e_aceito_com_55() {
        assertEquals("https://wa.me/551133334444", WhatsAppLink.url("(11) 3333-4444", ""))
        assertEquals("551187654321", WhatsAppLink.numeroInternacional("1187654321"))
    }

    @Test fun celular_ja_com_55_ou_mais_ou_zero_a_esquerda_nao_duplica_55() {
        assertEquals("5511912345678", WhatsAppLink.numeroInternacional("+55 11 91234-5678"))
        assertEquals("5511912345678", WhatsAppLink.numeroInternacional("0055 11 91234-5678"))
    }

    @Test fun celular_invalido_devolve_null() {
        listOf("", "123", "119123456789012", "abc", "+55").forEach { assertNull(it, WhatsAppLink.url(it, "Oi")) }
    }

    @Test fun texto_vazio_gera_link_so_da_conversa() {
        assertEquals("https://wa.me/5511912345678", WhatsAppLink.url("11912345678", ""))
    }

    @Test fun texto_longo_do_limite_do_modelo_gera_url_valida() {
        val t = "ção ".repeat(250) // 1000 caracteres
        val url = WhatsAppLink.url("11912345678", t)!!
        assertEquals(t, decod(url))
    }

    // --- variáveis ---
    @Test fun variavel_desconhecida_e_maiuscula_ficam_como_escritas() {
        assertEquals("Oi {cidade} {Nome} {{x}} { nome }", Mensagem.renderizar("Oi {cidade} {Nome} {{x}} { nome }", "Ana", null))
    }

    @Test fun chaves_duplas_em_volta_de_variavel_conhecida_so_troca_o_miolo() {
        assertEquals("{Ana}", Mensagem.renderizar("{{nome}}", "Ana", null))
    }

    @Test fun nome_com_chaves_cifrao_e_barra_nao_e_reexpandido_nem_quebra_regex() {
        assertEquals("Oi \$1 \\ {aniversario} {nome}", Mensagem.renderizar("Oi {nome}", "\$1 \\ {aniversario} {nome}", Aniversario(1, 1)))
    }

    @Test fun nome_em_branco_ou_com_espacos_multiplos_e_tab() {
        assertEquals("Oi ,|", Mensagem.renderizar("Oi {primeiro_nome},|", "   ", null))
        assertEquals("Maria|Maria  Souza", Mensagem.renderizar("{primeiro_nome}|{nome}", "\t Maria  Souza \n", null))
        assertEquals("Maria", Mensagem.renderizar("{primeiro_nome}", "  Maria \t Souza", null))
    }

    @Test fun aniversario_29_02_aparece_como_29_02_e_sem_aniversario_vira_vazio() {
        assertEquals("29/02", Mensagem.renderizar("{aniversario}", "A", Aniversario(29, 2)))
        assertEquals("05/03", Mensagem.renderizar("{aniversario}", "A", Aniversario(5, 3, 1990)))
        assertEquals("", Mensagem.renderizar("{aniversario}", "A", null))
    }

    @Test fun ultima_mensagem_formata_e_ignora_lixo() {
        val hoje = LocalDate.of(2026, 12, 2)
        assertEquals("02/12", UltimaMensagem.formatar("2026-12-02", hoje))
        assertEquals("31/12/2025", UltimaMensagem.formatar("2025-12-31", hoje))
        assertNull(UltimaMensagem.formatar("lixo", hoje)); assertNull(UltimaMensagem.formatar(null, hoje)); assertNull(UltimaMensagem.formatar("", hoje))
    }
}
