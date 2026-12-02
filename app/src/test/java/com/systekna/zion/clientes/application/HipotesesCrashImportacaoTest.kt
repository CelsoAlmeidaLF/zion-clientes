package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.ContatoBruto
import com.systekna.zion.clientes.domain.ExportadorClientes
import com.systekna.zion.clientes.domain.FormatoExportacao
import com.systekna.zion.clientes.domain.LeitorBackupClientes
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.Telefone
import com.systekna.zion.clientes.domain.TelefoneContato
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * Hipóteses de queda na importação/exportação de contatos (0.5.1), cobertas com dados hostis. Estes testes já passavam
 * antes da correção (hipótese descartada no domínio): ficam como guarda para o que NÃO era a causa.
 */
class HipotesesCrashImportacaoTest {
    private val t0 = Instant.parse("2026-12-02T10:00:00Z")

    @Test fun aniversario_em_formato_inesperado_nunca_lanca() {
        val estranhos = listOf("", " ", "--", "--02-30", "1985-02-30", "0000-00-00", "1985-13-01", "99999-01-01", "1985-1-1", "--2-3", "abc",
            "1985-10-20T00:00:00Z", "19851020", "--1020", "-1-10-20", "2026-02-29", "1900-01-01", "1899-12-31", "٢٠٢٦-١٢-٠٢", "1985/10/20", "\u0000", "9".repeat(5000))
        for (s in estranhos) Aniversario.parse(s) // não pode lançar
        assertNull(Aniversario.parse("--02-30")); assertNull(Aniversario.parse("1985-02-30")); assertNull(Aniversario.parse("2026-02-29"))
        assertNull(Aniversario.parse("1985-13-01")); assertNull(Aniversario.parse("abc")); assertNull(Aniversario.parse(null))
        assertEquals(Aniversario(29, 2), Aniversario.parse("--02-29")) // sem ano, 29/02 vale
        assertEquals(Aniversario(20, 10, 1985), Aniversario.parse("1985-10-20T00:00:00Z"))
    }

    @Test fun contato_sem_nome_sem_telefone_ou_com_telefone_estranho_nao_lanca() = runBlocking<Unit> {
        val repo = RepoFalso()
        val fonte = FonteFalsa(listOf(
            ContatoBruto("", listOf(TelefoneContato("(11) 91234-5678", true))),               // sem nome: usa o celular formatado
            ContatoBruto("   ", listOf(TelefoneContato("11 3333-4444", false))),             // só espaços
            ContatoBruto("Sem fone", emptyList()),
            ContatoBruto("Só símbolos", listOf(TelefoneContato("+", true), TelefoneContato("---", false))),
            ContatoBruto("Texto", listOf(TelefoneContato("ramal 12", false))),               // 2 dígitos: entra como número curto, sem lançar
            ContatoBruto("Enorme", listOf(TelefoneContato("9".repeat(500), true))),
            ContatoBruto("Aniv ruim", listOf(TelefoneContato("21 98888-7777", true)), "--02-30"),
            ContatoBruto("N".repeat(10_000), listOf(TelefoneContato("31 97777-1111", true))),
        ))
        val r = ImportarContatos(fonte, repo) { t0 }()
        assertEquals(2, r.semTelefone)
        assertEquals(6, r.importados)
        assertTrue(repo.dados.value.any { it.nome == "(11) 91234-5678" })
        assertNull(repo.dados.value.first { it.nome == "Aniv ruim" }.aniversario)
    }

    @Test fun celular_repetido_em_formatos_diferentes_nunca_chega_ao_banco_duas_vezes() = runBlocking<Unit> {
        // O índice do Room é UNIQUE em chave_celular: se a chave do lote divergisse da gravada, seria SQLiteConstraintException.
        val repo = RepoFalso()
        repo.inserir(Cliente.novo("Ana", "1191234-5678".filter { it.isDigit() }, agora = t0))
        val fonte = FonteFalsa(listOf(
            ContatoBruto("A", listOf(TelefoneContato("+55 (11) 91234-5678", true))),
            ContatoBruto("B", listOf(TelefoneContato("11 91234 5678", true))),
            ContatoBruto("C", listOf(TelefoneContato("(21) 8888-7777", true))),   // 10 dígitos: ganha o 9º dígito na chave
            ContatoBruto("D", listOf(TelefoneContato("21 98888-7777", true))),
            ContatoBruto("E", listOf(TelefoneContato("0055 21 98888-7777", true))),
        ))
        val r = ImportarContatos(fonte, repo) { t0 }()
        assertEquals(1, r.importados); assertEquals(4, r.jaExistiam)
        val chaves = repo.dados.value.map { it.chaveCelular }
        assertEquals(chaves.size, chaves.toSet().size)
    }

    @Test fun chave_gravada_e_sempre_a_chave_calculada_pelo_dominio() {
        for (n in listOf("11912345678", "1133334444", "5511912345678", "00551133334444", "123", "9".repeat(40), "")) {
            assertEquals(Telefone.chave(n), Cliente.novo("x", n).chaveCelular)
        }
    }

    @Test fun importar_milhares_de_contatos_termina_sem_estourar() = runBlocking<Unit> {
        val repo = RepoFalso()
        val contatos = (1..3_000).map { ContatoBruto("C$it", listOf(TelefoneContato("11 9${(10_000_000 + it)}", true))) }
        val r = ImportarContatos(FonteFalsa(contatos), repo) { t0 }()
        assertEquals(3_000, r.importados)
    }

    @Test fun backup_malformado_nunca_lanca_e_nao_importa_lixo() {
        val lixo = listOf("{", "[", "{\"clientes\":", "[{\"nome\":", "\"\\u12", "[1,2,3]", "{\"clientes\":[null,1,\"x\",{}]}", "\u0000\u0001\u0002",
            "nome;celular\n\"aberta;11912345678", "nome;celular", ";;;;\n;;;;", "[[[[[[[[[[[[[[[[[[[[[[[[[[[[[[[[1]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]", "{\"a\":" + "{\"a\":".repeat(100))
        for (s in lixo) LeitorBackupClientes.ler(s)
        assertTrue(LeitorBackupClientes.ler("[1,2,3]").isEmpty())
    }

    @Test fun exportar_com_dados_hostis_gera_arquivo_nos_tres_formatos() {
        val clientes = listOf(
            Cliente.novo("=HYPERLINK(\"x\")", "11912345678", agora = t0), Cliente.novo("Ana \"A\"; B\n C", "1133334444", agora = t0),
            Cliente.novo("N".repeat(5_000), "9".repeat(300), agora = t0), Cliente.novo("\u0000\u0001 emoji 😀 \uD83D", "11", agora = t0),
        )
        for (f in FormatoExportacao.entries) assertTrue(ExportadorClientes.exportar(clientes, f, t0, LocalDate.of(2026, 12, 2)).bytes.isNotEmpty())
        assertTrue(ExportadorClientes.exportar(emptyList(), FormatoExportacao.XLSX, t0, LocalDate.of(2026, 12, 2)).bytes.isNotEmpty())
    }
}
