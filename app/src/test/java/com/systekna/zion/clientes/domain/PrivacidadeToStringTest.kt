package com.systekna.zion.clientes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Defesa em camadas do registro de erros (0.5.1): toString seguro nas classes de domínio + filtro reforçado. */
class PrivacidadeToStringTest {
    private val segredos = listOf("Maria", "Silva", "9123", "5678", "1990", "mes=3", "Feliz", "tudo bem", "123456")

    private fun semSegredo(s: String) = segredos.none { s.contains(it) }

    @Test fun toString_de_Cliente_Aniversario_e_ModeloMensagem_nao_traz_dado_pessoal() {
        val a = Aniversario(15, 3, 1990)
        val c = Cliente.novo("Maria Silva", "11912345678", a, id = "id-1")
        val m = ModeloMensagem.novo("Feliz natal Maria", "oi tudo bem Maria", id = "m1")
        for (s in listOf(a.toString(), c.toString(), m.toString())) assertTrue(s, semSegredo(s))
        assertTrue(c.toString().contains("id-1")); assertTrue(m.toString().contains("m1"))
    }

    @Test fun toString_de_contato_exportacao_fila_e_pedido_nao_traz_dado_pessoal() {
        val itens = listOf(
            DadosContato("Maria Silva", "+55 (11) 91234-5678", "1990-03-15"),
            RegistroBackupCliente("Maria Silva", "11912345678", "1990-03-15", "2026-01-01"),
            ContatoBruto("Maria Silva", listOf(TelefoneContato("11912345678", true)), "1990-03-15"),
            TelefoneContato("11912345678", true),
            FilaEnvio(listOf("a", "b"), "Feliz natal Maria, 123456"),
            PedidoImagem("Feliz natal Maria", "/x/y.jpg", "5511912345678@s.whatsapp.net", AppWhatsApp.WHATSAPP),
        )
        for (i in itens) assertTrue(i.toString(), semSegredo(i.toString()) && !i.toString().contains("5511"))
    }

    @Test fun data_class_continua_com_equals_e_copy() {
        val a = Cliente.novo("Maria", "11912345678", Aniversario(1, 2), id = "x")
        assertEquals(a, a.copy()); assertEquals(Aniversario(1, 2), Aniversario(1, 2))
    }

    @Test fun mesmo_com_toString_antigo_o_filtro_pega_aniversario_com_virgula_interna() {
        val s = FiltroPrivacidade.mensagem("cliente invalido: Cliente(id=x, nome=Maria Silva, celular=11912345678, aniversario=Aniversario(dia=15, mes=3, ano=1990), criadoEm=2026)", "java.lang.IllegalStateException")
        assertFalse(s, s.contains("1990") || s.contains("mes=3") || s.contains("Maria"))
    }

    @Test fun separadores_de_ate_3_caracteres_entre_digitos_sao_mascarados() {
        for (f in listOf("11, 91234, 5678", "11_91234_5678", "11 - 91234 - 5678", "11;;91234;;5678", "11.91234.5678", "11 / 91234 / 5678")) {
            val s = FiltroPrivacidade.mensagem("contato $f invalido", "x.E")
            assertFalse("$f -> $s", s.any { it.isDigit() })
        }
    }

    @Test fun numeros_curtos_e_listas_pequenas_continuam_legiveis() {
        assertEquals("Index 3 out of bounds for length 3", FiltroPrivacidade.mensagem("Index 3 out of bounds for length 3"))
        assertEquals("linha 12, coluna 7", FiltroPrivacidade.mensagem("linha 12, coluna 7"))
    }

    @Test fun campos_com_prefixo_sufixo_underscore_e_chaves_novas() {
        val casos = listOf(
            "primeiro_nome=Maria Silva", "nome_cliente: Maria Silva", "nomeCliente=Maria Silva", "titulo_modelo=Feliz natal", "texto_mensagem=oi tudo bem",
            "email=maria@x.com", "e-mail: maria silva", "senha=123456", "senha_atual=123456", "password: 654321", "user_password=654321",
            "pin=123456", "pin_novo=123456", "novo_pin: 123456", "title=Feliz natal Maria", "message=oi tudo bem",
        )
        for (m in casos) {
            val s = FiltroPrivacidade.mensagem("falha $m", "java.lang.IllegalStateException")
            assertTrue("vazou '$m' -> '$s'", semSegredo(s) && !s.contains("654321") && !s.contains("maria") && !s.contains("natal") && (s.contains("[omitido]") || s.contains("[email]")))
        }
    }

    @Test fun pin_nao_pega_palavras_que_apenas_contem_pin() {
        assertEquals("shipping=ok mapping: 3", FiltroPrivacidade.mensagem("shipping=ok mapping: 3"))
    }

    @Test fun objeto_aninhado_com_virgulas_some_inteiro() {
        val s = FiltroPrivacidade.mensagem("falha aniversario=Aniversario(dia=15, mes=3, ano=1990) depois", "x.E")
        assertEquals("falha aniversario=[omitido] depois", s)
    }

    @Test fun excecao_de_io_e_seguranca_perde_caminho_e_uri() {
        val s = FiltroPrivacidade.mensagem("open failed: /data/user/0/com.systekna.zion.clientes/files/Maria Silva.jpg", "java.io.FileNotFoundException")
        assertFalse(s, s.contains("data/user") || s.contains("Maria/"))
        val u = FiltroPrivacidade.mensagem("Permission denied for content://com.android.providers/maria_silva_backup.json", "java.lang.SecurityException")
        assertFalse(u, u.contains("maria") || u.contains("content://")); assertTrue(u, u.contains("[caminho]"))
    }

    @Test fun entrada_enorme_e_cortada_sem_estourar_pilha_do_regex() {
        val r = FiltroPrivacidade.mensagem("9, ".repeat(100_000), "x.E")
        assertTrue(r.length <= FiltroPrivacidade.MAX_MENSAGEM + 1)
    }
}
