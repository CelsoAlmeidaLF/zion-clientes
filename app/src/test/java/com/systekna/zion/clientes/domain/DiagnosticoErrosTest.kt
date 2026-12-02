package com.systekna.zion.clientes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** Privacidade do registro de erros (0.5.1): o que NUNCA pode entrar numa mensagem, pilha ou texto compartilhado. */
class FiltroPrivacidadeTest {
    private fun f(msg: String?, tipo: String = "java.lang.RuntimeException") = FiltroPrivacidade.mensagem(msg, tipo)

    @Test fun mascara_sequencias_de_8_ou_mais_digitos_em_qualquer_formato() {
        for (tel in listOf("11912345678", "(11) 91234-5678", "+55 11 91234-5678", "5511912345678", "1234-5678", "1985-10-20", "19851020", "(21) 3333-4444")) {
            val r = f("falhou com $tel no cadastro")
            assertFalse("vazou: $tel -> $r", r.any { it.isDigit() })
            assertTrue(r, r.contains("[número]"))
        }
    }

    @Test fun deixa_numeros_curtos_que_ajudam_a_depurar() {
        assertEquals("Index 3 out of bounds for length 3", f("Index 3 out of bounds for length 3"))
        assertEquals("code 2067", f("code 2067"))
    }

    @Test fun mensagem_com_ContentValues_e_omitida_inteira() {
        assertEquals("[conteúdo omitido]", f("Error inserting ContentValues{nome=Maria, celular=11912345678}"))
        assertEquals("[conteúdo omitido]", f("contentvalues: x"))
    }

    @Test fun valores_de_SQLiteConstraintException_nao_passam() {
        val bruta = "UNIQUE constraint failed: clientes.chave_celular (code 2067 SQLITE_CONSTRAINT_UNIQUE)"
        assertEquals("UNIQUE constraint failed: clientes.chave_celular", f(bruta, "android.database.sqlite.SQLiteConstraintException"))
        // com a lista de valores que o SQLite às vezes anexa
        val comValores = "UNIQUE constraint failed: clientes.chave_celular, values (Maria Silva, 11999998888)"
        val r = f(comValores, "android.database.sqlite.SQLiteConstraintException")
        assertFalse(r, r.contains("Maria"))
        assertFalse(r, r.contains("9999"))
        assertTrue(r.startsWith("UNIQUE constraint failed"))
    }

    @Test fun campos_nomeados_perdem_o_valor_inclusive_com_espacos() {
        val r = f("falha em nome=Maria da Silva, celular=11912345678, texto=Oi tudo bem; pin=123456")
        for (segredo in listOf("Maria", "Silva", "Oi tudo", "123456", "9123")) assertFalse("$segredo em: $r", r.contains(segredo))
        assertTrue(r, r.contains("nome=[omitido]"))
    }

    @Test fun textos_entre_aspas_email_e_json_viram_marcadores() {
        assertEquals("cliente '…' invalido", f("cliente 'Maria Souza' invalido"))
        assertEquals("a [email] b", f("a maria@x.com b"))
        val json = f("""{"nome":"Maria","celular":"11912345678"}""")
        assertFalse(json, json.contains("Maria") || json.contains("9123"))
    }

    @Test fun normaliza_espacos_limita_tamanho_e_aceita_nulo() {
        assertEquals("", f(null)); assertEquals("", f("   "))
        assertEquals("a b c", f("a \n  b\t c"))
        val longa = f("x".repeat(500))
        assertEquals(FiltroPrivacidade.MAX_MENSAGEM + 1, longa.length)
        assertTrue(longa.endsWith("…"))
    }

    @Test fun pilha_so_tem_nomes_de_codigo_nunca_a_mensagem_da_excecao() {
        val causa = IllegalStateException("causa com 11912345678")
        val erro = RuntimeException("Maria 11999998888", causa)
        val texto = Pilha.texto(erro)
        assertTrue(texto.startsWith("java.lang.RuntimeException"))
        assertTrue(texto.contains("Caused by: java.lang.IllegalStateException"))
        assertFalse(texto.contains("Maria")); assertFalse(texto.contains("9999")); assertFalse(texto.contains("9123"))
    }

    @Test fun pilha_circular_e_enorme_nao_trava() {
        val a = RuntimeException("a"); val b = RuntimeException("b", a); a.initCause(b)
        assertTrue(Pilha.texto(a).isNotEmpty())
        val fundo = (1..20).fold(RuntimeException("0") as Throwable) { c, i -> RuntimeException("$i", c) }
        assertTrue(Pilha.texto(fundo).contains("causas omitidas"))
    }
}

class RegistroErroFormatoTest {
    private fun reg(msg: String = "m", tratado: Boolean = true) = RegistroErro(
        "2026-12-02T17:35:07.123Z", "0.5.1", 8, "Importar contatos", "java.lang.IllegalStateException", msg, "java.lang.IllegalStateException\n    at a.B.c(B.kt:1)", tratado,
    )

    @Test fun serializa_e_le_de_volta_com_quebras_e_barras() {
        val r = reg(msg = "linha1\\linha2")
        assertEquals(r, FormatoRegistro.ler(FormatoRegistro.serializar(r)))
    }

    @Test fun texto_corrompido_ou_incompleto_devolve_null_sem_lancar() {
        assertNull(FormatoRegistro.ler("lixo"))
        assertNull(FormatoRegistro.ler("quando=1\nversao=2"))
        assertNull(FormatoRegistro.ler(FormatoRegistro.serializar(reg()).replace("codigo=8", "codigo=abc")))
        assertNull(FormatoRegistro.ler(FormatoRegistro.serializar(reg()).replace("tratado=true", "tratado=talvez")))
    }

    @Test fun situacao_e_texto_dizem_tratado_ou_fechou_o_app() {
        assertEquals("Tratado", reg(tratado = true).situacao)
        assertEquals("Fechou o app", reg(tratado = false).situacao)
        val t = reg(tratado = false).texto()
        for (campo in listOf("Quando:", "Versão: 0.5.1 (código 8)", "Onde: Importar contatos", "fechou o app", "Tipo: java.lang.IllegalStateException", "Mensagem:", "Pilha:")) {
            assertTrue("falta '$campo'", t.contains(campo))
        }
    }

    @Test fun data_e_hora_no_fuso_do_aparelho_ou_o_texto_cru_se_ilegivel() {
        assertEquals("02/12/2026 14:35:07", reg().quandoLocal(ZoneId.of("America/Sao_Paulo")))
        assertEquals("ontem", reg().copy(quando = "ontem").quandoLocal())
    }

    @Test fun erro_visivel_mostra_o_tipo_sem_pacote() {
        assertEquals("SQLiteConstraintException", ErroVisivel("f", "android.database.sqlite.SQLiteConstraintException", "m", "d").tipoCurto)
    }
}

class TextoDiagnosticoTest {
    private val cab = TextoDiagnostico.cabecalho("0.5.1", 8, "Samsung SM-A135M", 34, pinLigado = true, biometriaLigada = false)
    private fun reg(i: Int) = RegistroErro("2026-12-02T10:00:0${i % 10}Z", "0.5.1", 8, "Fluxo $i", "x.Erro$i", "m$i", "pilha".repeat(100), true)

    @Test fun cabecalho_traz_versao_aparelho_api_pin_e_biometria() {
        assertTrue(cab.contains("ZION Clientes 0.5.1 (código 8)"))
        assertTrue(cab.contains("Samsung SM-A135M, Android API 34"))
        assertTrue(cab.contains("PIN: ligado, biometria: desligada"))
    }

    @Test fun tudo_respeita_o_limite_e_avisa_quantos_ficaram_de_fora() {
        val registros = (1..50).map(::reg)
        val texto = TextoDiagnostico.tudo(cab, registros, limite = 3_000)
        assertTrue(texto.length < 3_500)
        assertTrue(texto.contains("registros mais antigos ficaram de fora"))
        assertTrue("o mais recente (1º da lista) sempre entra", texto.contains("Fluxo 1\n"))
    }

    @Test fun tudo_com_um_registro_gigante_ainda_inclui_ao_menos_um() {
        val texto = TextoDiagnostico.tudo(cab, listOf(reg(1)), limite = 10)
        assertTrue(texto.contains("Fluxo 1"))
    }

    @Test fun limite_padrao_cabe_na_transacao_do_android() {
        assertTrue(TextoDiagnostico.LIMITE <= 100_000)
    }
}
