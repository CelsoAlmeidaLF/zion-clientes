package com.systekna.zion.clientes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelefoneTest {
    @Test fun normaliza_removendo_mascara_e_codigo_do_pais() {
        assertEquals("11912345678", Telefone.normalizar("(11) 91234-5678"))
        assertEquals("11912345678", Telefone.normalizar("+55 11 91234-5678"))
        assertEquals("11912345678", Telefone.normalizar("0055 (11) 91234 5678"))
    }

    @Test fun chave_iguala_formas_equivalentes() {
        assertEquals(Telefone.chave("(11) 91234-5678"), Telefone.chave("+5511912345678"))
        assertEquals("11912345678", Telefone.chave("00 55 11 91234 5678"))
    }

    @Test fun chave_adiciona_nono_digito_em_celular_de_10_digitos() {
        assertEquals("11987654321", Telefone.chave("(11) 8765-4321"))
        assertEquals(Telefone.chave("(11) 98765-4321"), Telefone.chave("(11) 8765-4321"))
    }

    @Test fun fixo_de_10_digitos_nao_ganha_nono_digito() {
        assertEquals("1132345678", Telefone.chave("(11) 3234-5678"))
    }

    @Test fun valida_celular_e_fixo_brasileiros() {
        assertTrue(Telefone.valido("(11) 91234-5678"))
        assertTrue(Telefone.valido("(11) 3234-5678"))
        assertTrue(Telefone.valido("+55 21 99999-0000"))
    }

    @Test fun rejeita_numeros_invalidos() {
        assertFalse(Telefone.valido(""))
        assertFalse(Telefone.valido("12345"))
        assertFalse(Telefone.valido("(11) 81234-5678")) // 11 dígitos sem nono dígito 9
        assertFalse(Telefone.valido("(01) 91234-5678")) // DDD inválido
    }

    @Test fun formata_mascara_completa_e_parcial() {
        assertEquals("(11) 91234-5678", Telefone.formatar("11912345678"))
        assertEquals("(11) 3234-5678", Telefone.formatar("1132345678"))
        assertEquals("(11) 9", Telefone.formatar("119"))
        assertEquals("(1", Telefone.formatar("1"))
        assertEquals("", Telefone.formatar(""))
    }
}
