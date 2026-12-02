package com.systekna.zion.clientes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class MensagemTest {
    private val aniv = Aniversario(dia = 5, mes = 3)

    @Test fun substitui_as_tres_variaveis() {
        val r = Mensagem.renderizar("Oi {primeiro_nome}! {nome}, seu dia: {aniversario}.", "Maria da Silva", aniv)
        assertEquals("Oi Maria! Maria da Silva, seu dia: 05/03.", r)
    }

    @Test fun aniversario_com_ano_mostra_so_dia_e_mes() {
        assertEquals("05/03", Mensagem.renderizar("{aniversario}", "A", Aniversario(5, 3, 1990)))
    }

    @Test fun nome_vazio_vira_texto_vazio() {
        assertEquals("Oi ! ()", Mensagem.renderizar("Oi {primeiro_nome}! ({nome})", "   ", null))
    }

    @Test fun sem_aniversario_a_variavel_some() {
        assertEquals("Dia: .", Mensagem.renderizar("Dia: {aniversario}.", "Ana", null))
    }

    @Test fun variavel_desconhecida_fica_como_esta() {
        assertEquals("Oi Ana, {cidade} e {NOME} {nome", Mensagem.renderizar("Oi {primeiro_nome}, {cidade} e {NOME} {nome", "Ana Lima", null))
    }

    @Test fun primeiro_nome_ignora_espacos_extras() {
        assertEquals("Joao", Mensagem.renderizar("{primeiro_nome}", "  Joao   Pedro ", null))
    }

    @Test fun valor_inserido_nao_e_reexpandido() {
        assertEquals("{primeiro_nome}", Mensagem.renderizar("{nome}", "{primeiro_nome}", null))
    }

    @Test fun repete_variavel_e_preserva_quebras_de_linha() {
        assertEquals("Ana\nAna", Mensagem.renderizar("{nome}\n{nome}", "Ana", null))
    }

    @Test fun ultima_mensagem_formata_dia_mes_e_ano_quando_diferente() {
        val hoje = LocalDate.of(2026, 12, 3)
        assertEquals("02/12", UltimaMensagem.formatar("2026-12-02", hoje))
        assertEquals("02/12/2025", UltimaMensagem.formatar("2025-12-02", hoje))
        assertNull(UltimaMensagem.formatar(null, hoje))
        assertNull(UltimaMensagem.formatar("lixo", hoje))
    }
}

class WhatsAppLinkTest {
    @Test fun acrescenta_55_em_celular_de_11_digitos() {
        assertEquals("5511912345678", WhatsAppLink.numeroInternacional("11912345678"))
    }

    @Test fun acrescenta_55_em_numero_de_10_digitos_e_ignora_mascara() {
        assertEquals("551133334444", WhatsAppLink.numeroInternacional("(11) 3333-4444"))
    }

    @Test fun nao_duplica_55_quando_ja_vem_com_ddi() {
        assertEquals("5511912345678", WhatsAppLink.numeroInternacional("+55 11 91234-5678"))
    }

    @Test fun numero_invalido_retorna_null() {
        assertNull(WhatsAppLink.numeroInternacional(""))
        assertNull(WhatsAppLink.numeroInternacional("12345"))
        assertNull(WhatsAppLink.url("123", "oi"))
    }

    @Test fun onze_digitos_sem_nono_digito_e_invalido() {
        assertNull(WhatsAppLink.numeroInternacional("11812345678"))
        assertNull(WhatsAppLink.url("11812345678", "oi"))
    }

    @Test fun url_simples() {
        assertEquals("https://wa.me/5511912345678?text=Ol%C3%A1%20Maria", WhatsAppLink.url("11912345678", "Olá Maria"))
    }

    @Test fun encoding_de_acentos_quebra_de_linha_e_reservados() {
        assertEquals("a%20%26%20b", WhatsAppLink.codificar("a & b"))
        assertEquals("1%2B1%3D2", WhatsAppLink.codificar("1+1=2"))
        assertEquals("%23promo", WhatsAppLink.codificar("#promo"))
        assertEquals("linha1%0Alinha2", WhatsAppLink.codificar("linha1\nlinha2"))
        assertEquals("%C3%A7%C3%A3o%20%C3%A9", WhatsAppLink.codificar("ção é"))
        assertEquals("100%25", WhatsAppLink.codificar("100%"))
    }

    @Test fun nunca_usa_mais_como_espaco() {
        val url = WhatsAppLink.url("11912345678", "a b+c")!!
        assertEquals("https://wa.me/5511912345678?text=a%20b%2Bc", url)
    }

    @Test fun texto_vazio_gera_link_so_da_conversa() {
        assertEquals("https://wa.me/5511912345678", WhatsAppLink.url("11912345678", ""))
    }
}
