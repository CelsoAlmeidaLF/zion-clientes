package com.systekna.zion.clientes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AniversarioTest {
    @Test fun parse_com_ano() {
        assertEquals(Aniversario(12, 5, 1990), Aniversario.parse("1990-05-12"))
    }

    @Test fun parse_sem_ano_formato_contacts() {
        assertEquals(Aniversario(12, 5, null), Aniversario.parse("--05-12"))
        assertEquals(Aniversario(12, 5, null), Aniversario.parse("--0512"))
    }

    @Test fun ano_placeholder_antigo_vira_sem_ano() {
        assertEquals(Aniversario(12, 5, null), Aniversario.parse("1604-05-12"))
    }

    @Test fun parse_com_hora_e_compacto() {
        assertEquals(Aniversario(1, 2, 2000), Aniversario.parse("2000-02-01T00:00:00Z"))
        assertEquals(Aniversario(1, 2, 2000), Aniversario.parse("20000201"))
    }

    @Test fun invalidos_retornam_nulo() {
        assertNull(Aniversario.parse(null))
        assertNull(Aniversario.parse(""))
        assertNull(Aniversario.parse("abc"))
        assertNull(Aniversario.parse("2001-02-29"))
        assertNull(Aniversario.parse("--13-01"))
    }

    @Test fun serializa_em_iso_e_formata_para_exibicao() {
        assertEquals("1990-05-12", Aniversario(12, 5, 1990).serializar())
        assertEquals("--05-12", Aniversario(12, 5).serializar())
        assertEquals("12/05/1990", Aniversario(12, 5, 1990).formatar())
        assertEquals("12/05", Aniversario(12, 5).formatar())
        assertEquals("--02-29", Aniversario(29, 2).serializar())
    }

    @Test fun ida_e_volta_da_serializacao() {
        val a = Aniversario(29, 2)
        assertEquals(a, Aniversario.parse(a.serializar()))
    }
}
