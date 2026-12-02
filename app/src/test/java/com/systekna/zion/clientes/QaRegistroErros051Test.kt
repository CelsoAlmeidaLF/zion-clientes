package com.systekna.zion.clientes

import com.systekna.zion.clientes.application.ConsultarDiagnostico
import com.systekna.zion.clientes.application.ExcluirCliente
import com.systekna.zion.clientes.application.ExcluirClientes
import com.systekna.zion.clientes.application.ListarClientes
import com.systekna.zion.clientes.application.ListarModelos
import com.systekna.zion.clientes.application.ModeloRepoFalso
import com.systekna.zion.clientes.application.RegistroEmMemoria
import com.systekna.zion.clientes.application.RepoFalso
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.application.SQLiteConstraintException
import com.systekna.zion.clientes.application.protegido
import com.systekna.zion.clientes.application.protegidoSimples
import com.systekna.zion.clientes.domain.BloqueioRepositorio
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.FiltroPrivacidade
import com.systekna.zion.clientes.domain.FormatoRegistro
import com.systekna.zion.clientes.domain.LeitorAparelho
import com.systekna.zion.clientes.domain.LeitorVersao
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.Pilha
import com.systekna.zion.clientes.domain.RegistroErro
import com.systekna.zion.clientes.domain.RegistroErros
import com.systekna.zion.clientes.domain.VersaoApp
import com.systekna.zion.clientes.infrastructure.diagnostico.RegistroErrosArquivo
import com.systekna.zion.clientes.ui.aniversariantes.AniversariantesViewModel
import com.systekna.zion.clientes.ui.diagnostico.ErrosViewModel
import com.systekna.zion.clientes.ui.lista.ListaViewModel
import com.systekna.zion.clientes.ui.modelos.ModelosViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/*
 * QA (Thiago) 0.5.1: ataque de privacidade, rotacao, arquivos corrompidos, concorrencia, cancelamento, queda pendente,
 * "so no toque" e isolamento do registro. Testes marcados @Ignore("BUG-...") DESCREVEM O CORRETO e FALHAM hoje; foram
 * rodados sem o @Ignore e a falha esta documentada no relatorio. Nao afrouxar: tirar o @Ignore quando o fix chegar.
 */

private fun cabecalhoNeutro() = ConsultarDiagnostico(
    RegistroEmMemoria(),
    object : LeitorVersao { override fun ler() = VersaoApp("0.5.1", 8) },
    object : LeitorAparelho { override fun modelo() = "Pixel 7"; override fun api() = 35 },
    object : BloqueioRepositorio { override fun ler() = EstadoBloqueio(); override fun salvar(estado: EstadoBloqueio) {} },
)

private val SEGREDOS = listOf("Maria", "Silva", "Souza", "91234", "98765", "12345678", "5678", "4321", "123456", "Feliz natal", "maria@", "1990", "oi tudo bem")

private fun vazou(texto: String, vararg extra: String): List<String> =
    (SEGREDOS + extra).filter { texto.contains(it, ignoreCase = true) }

class QaPrivacidadeAtaqueTest {
    private val registro = RegistroEmMemoria()
    private val reportar = ReportarErro(registro, "0.5.1", 8, relogio = { Instant.ofEpochMilli(1_000_000) })

    /** Passa o erro pelo caminho real e devolve TUDO o que sairia do app: registro, dialogo, copiar um, copiar tudo. */
    private fun tudoQueSai(erro: Throwable): String {
        val visivel = reportar.tratado("Importar contatos", "Não foi possível importar.", erro)
        val r = registro.itens.first()
        val c = ConsultarDiagnostico(registro, object : LeitorVersao { override fun ler() = VersaoApp("0.5.1", 8) },
            object : LeitorAparelho { override fun modelo() = "Pixel 7"; override fun api() = 35 },
            object : BloqueioRepositorio { override fun ler() = EstadoBloqueio(); override fun salvar(estado: EstadoBloqueio) {} })
        return listOf(visivel.frase, visivel.mensagem, visivel.detalhes, FormatoRegistro.serializar(r), c.textoUm(r), c.textoTudo()).joinToString("\n")
    }

    @Test fun telefone_em_varios_formatos_com_separadores_comuns_nao_vaza() {
        val formatos = listOf(
            "11912345678", "11 91234 5678", "11 91234-5678", "(11) 91234-5678", "(11)91234-5678", "+55 (11) 91234-5678",
            "+5511912345678", "55 11 9 1234 5678", "11.91234.5678", "11/91234/5678", "0 11 91234 5678", "+55-11-91234-5678",
        )
        for (f in formatos) {
            val s = tudoQueSai(IllegalStateException("contato $f invalido"))
            assertFalse("vazou '$f': ${vazou(s)}", s.contains("91234") || s.contains("5678"))
        }
    }

    @Test fun telefone_em_cadeia_de_causas_e_suppressed_nao_vaza() {
        val causa = IllegalArgumentException("celular (11) 91234-5678 de Maria Silva")
        val erro = RuntimeException("falha", causa)
        erro.addSuppressed(IOException("nome=Maria Silva celular=11987654321"))
        causa.addSuppressed(IllegalStateException("texto=Feliz natal Maria"))
        val s = tudoQueSai(erro)
        assertEquals(emptyList<String>(), vazou(s))
        assertFalse(s.contains("987654321"))
    }

    @Test fun suppressed_e_causas_nunca_entram_na_pilha_nem_na_mensagem() {
        val erro = RuntimeException("ok", IllegalStateException("causa Maria 11912345678"))
        erro.addSuppressed(IOException("suprimida Maria Silva"))
        val p = Pilha.texto(erro)
        assertFalse(p.contains("Maria")); assertFalse(p.contains("suprimida")); assertFalse(p.contains("causa Maria"))
        assertFalse(Pilha.texto(erro).contains("Suppressed"))
    }

    @Test fun pilha_nunca_leva_mensagens_nem_em_causas_profundas_e_com_classe_anonima() {
        val fundo = (1..10).fold(IllegalStateException("fundo Maria 11912345678") as Throwable) { c, i -> RuntimeException("n$i Maria 1199999000$i", c) }
        val p = Pilha.texto(fundo)
        assertEquals(emptyList<String>(), vazou(p)); assertFalse(p.contains("n1 "))
        val anonima = object : RuntimeException("Maria Silva 11912345678") {}
        assertFalse(Pilha.texto(anonima).contains("Maria"))
    }

    @Test fun toString_real_de_Cliente_sem_aniversario_nao_vaza_nome_nem_telefone() {
        val c = Cliente.novo("Maria Silva", "11912345678", null, id = "id-1")
        val s = tudoQueSai(IllegalStateException("cliente invalido: $c"))
        assertFalse(s, s.contains("Maria")); assertFalse(s, s.contains("Silva")); assertFalse(s, s.contains("9123"))
    }

    @Test fun toString_real_de_Cliente_com_aniversario_nao_vaza_mes_nem_ano() {
        val c = Cliente.novo("Maria Silva", "11912345678", com.systekna.zion.clientes.domain.Aniversario(15, 3, 1990), id = "id-1")
        val s = tudoQueSai(IllegalStateException("cliente invalido: $c"))
        assertFalse(s, s.contains("1990")); assertFalse(s, s.contains("mes=3"))
    }

    @Test fun aniversario_em_formatos_com_8_digitos_ou_campo_nao_vaza() {
        for (a in listOf("15/03/1990", "1990-03-15", "19900315", "aniversario=--03-15", "birthday: 1990-03-15", "start_date=1990-03-15")) {
            val s = tudoQueSai(IllegalStateException("data $a"))
            assertFalse("vazou $a -> $s", s.contains("1990") || s.contains("03-15") || s.contains("15/03"))
        }
    }

    @Test fun texto_de_mensagem_pin_email_e_aspas_nao_vazam() {
        val s = tudoQueSai(IllegalStateException("""corpo=Feliz natal Maria, texto=oi tudo bem; pin=123456; email maria@x.com.br; 'Maria Souza'; "Maria Silva""""))
        assertEquals(emptyList<String>(), vazou(s))
    }

    @Test fun ContentValues_e_valores_do_SQLite_nao_vazam_em_causa_encadeada() {
        val sql = SQLiteConstraintException("UNIQUE constraint failed: clientes.chave_celular (code 2067 SQLITE_CONSTRAINT_UNIQUE) values (Maria Silva, 11912345678)")
        val s = tudoQueSai(RuntimeException("Error inserting ContentValues{nome=Maria Silva, celular=11912345678}", sql))
        assertEquals(emptyList<String>(), vazou(s))
        val s2 = tudoQueSai(sql)
        assertEquals(emptyList<String>(), vazou(s2)); assertTrue(s2.contains("UNIQUE constraint failed: clientes.chave_celular"))
    }

    @Test fun mensagem_gigante_e_com_caracteres_estranhos_nao_derruba_o_filtro() {
        val lixo = "\u0000😀" + "9".repeat(50_000) + "(".repeat(10_000) + "'".repeat(3)
        val r = FiltroPrivacidade.mensagem(lixo, "x.E")
        assertTrue(r.length <= FiltroPrivacidade.MAX_MENSAGEM + 1)
        val t0 = System.nanoTime()
        FiltroPrivacidade.mensagem("1 ".repeat(30_000) + "a=" + "b ".repeat(30_000), "x.E")
        assertTrue("filtro lento demais (regex?): ${(System.nanoTime() - t0) / 1_000_000} ms", (System.nanoTime() - t0) / 1_000_000 < 3_000)
    }

    // ---- Falhas achadas (documentadas no relatorio; falham hoje) ----

    @Test fun telefone_separado_por_virgula_ou_underscore_nao_vaza() {
        for (f in listOf("11, 91234, 5678", "11_91234_5678", "11 · 91234 · 5678", "11;91234;5678", "11:91234:5678", "11​91234​5678")) {
            val s = FiltroPrivacidade.mensagem("contato $f invalido", "java.lang.IllegalStateException")
            assertFalse("vazou '$f' -> '$s'", s.contains("91234") || s.contains("5678"))
        }
    }

    @Test fun campos_compostos_titulo_e_senha_perdem_o_valor() {
        for (m in listOf("primeiro_nome=Maria Silva", "nome_cliente: Maria Silva", "titulo=Feliz natal Maria", "senha=123456", "password: 654321")) {
            val s = FiltroPrivacidade.mensagem("falha $m", "java.lang.IllegalStateException")
            assertFalse("vazou '$m' -> '$s'", s.contains("Maria") || s.contains("Feliz") || s.contains("123456") || s.contains("654321"))
        }
    }

    @Test fun toString_real_de_ModeloMensagem_nao_vaza_titulo_nem_corpo() {
        val m = ModeloMensagem.novo("Feliz natal Maria", "oi tudo bem Maria", id = "m1")
        val s = FiltroPrivacidade.mensagem("modelo invalido: $m", "java.lang.IllegalStateException")
        assertFalse(s, s.contains("Feliz natal")); assertFalse(s, s.contains("oi tudo bem"))
    }
}

class QaRotacaoECorrupcaoTest {
    @get:Rule val pasta = TemporaryFolder()
    private val dir get() = File(pasta.root, "diagnostico")
    private var ms = 1_000L
    private fun registro(n: Int, stack: String = "p", tratado: Boolean = true) =
        RegistroErro("2026-12-02T10:00:00Z", "0.5.1", 8, "Fluxo $n", "x.Erro", "m$n", stack, tratado)
    private fun padrao() = RegistroErrosArquivo(dir, relogioMs = { ms++ }) // 200 registros / 1 MB reais

    @Test fun exatamente_200_ficam_e_o_201_derruba_so_o_mais_antigo() {
        val r = padrao()
        (1..200).forEach { r.registrar(registro(it)) }
        assertEquals(200, r.listar().size); assertEquals("Fluxo 1", r.listar().last().origem)
        r.registrar(registro(201))
        assertEquals(200, r.listar().size); assertEquals("Fluxo 2", r.listar().last().origem); assertEquals("Fluxo 201", r.listar().first().origem)
    }

    @Test fun limite_real_de_1_MB_com_pilhas_grandes_e_o_mais_recente_sempre_fica() {
        val r = padrao()
        val pilha60 = (1..60).joinToString("\n") { "    at com.systekna.zion.clientes.Classe$it.metodo(Arquivo.kt:$it)" } // ~4 KB
        (1..400).forEach { r.registrar(registro(it, stack = pilha60.repeat(3))) }
        val bytes = dir.listFiles()!!.filter { it.name.endsWith(".err") }.sumOf { it.length() }
        assertTrue("ocupa $bytes", bytes <= 1_000_000)
        assertEquals("Fluxo 400", r.listar().first().origem)
        assertTrue(r.listar().size < 200)
    }

    @Test fun lista_enorme_de_registros_cabe_no_texto_para_copiar_e_compartilhar() {
        val r = padrao()
        val pilha = "x".repeat(8_000)
        (1..150).forEach { r.registrar(registro(it, stack = pilha)) }
        val c = cabecalhoNeutro()
        val texto = com.systekna.zion.clientes.domain.TextoDiagnostico.tudo(c.situacao().cabecalho(), r.listar())
        assertTrue("texto ${texto.length}", texto.length <= com.systekna.zion.clientes.domain.TextoDiagnostico.LIMITE + 2_000)
        assertTrue(texto.contains("ficaram de fora"))
    }

    @Test fun arquivo_truncado_em_qualquer_ponto_nunca_lanca_e_nunca_devolve_lixo() {
        val completo = FormatoRegistro.serializar(registro(1, stack = "linha1\nlinha2\nlinha3"))
        for (corte in 0..completo.length) {
            val lido = FormatoRegistro.ler(completo.substring(0, corte)) // não pode lançar
            if (lido != null) assertEquals("Fluxo 1", lido.origem)
        }
    }

    @Test fun arquivos_ruins_diversos_sao_ignorados_e_os_bons_continuam_aparecendo() {
        val r = padrao()
        r.registrar(registro(1)); r.registrar(registro(2))
        dir.mkdirs()
        File(dir, "0000000000500-0000.err").writeBytes(ByteArray(0))
        File(dir, "0000000000501-0000.err").writeBytes(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x80.toByte(), 0xC3.toByte()))
        File(dir, "0000000000502-0000.err").writeText("quando=a\nversao=b\ncodigo=1\norigem=o\ntipo=t\ntratado=tr") // cortado no meio do booleano
        File(dir, "0000000000503-0000.err").writeText("=\n=\n\n\u0000\u0000")
        File(dir, "0000000000504-0000.err").writeBytes(ByteArray(2_000_000) { 'a'.code.toByte() }) // arquivo gigante sem chaves
        File(dir, "0000000000505-0000.err").mkdirs() // diretório com nome de registro
        assertEquals(listOf("Fluxo 2", "Fluxo 1"), r.listar().map { it.origem })
        r.registrar(registro(3)) // e a rotação também sobrevive a lixo
        assertEquals("Fluxo 3", r.listar().first().origem)
    }

    @Test fun arquivo_ilegivel_por_permissao_nao_derruba() {
        val r = padrao()
        r.registrar(registro(1)); r.registrar(registro(2))
        val alvo = dir.listFiles()!!.first { it.name.endsWith(".err") }
        if (!alvo.setReadable(false)) return // rodando como root: não dá para simular
        try { assertTrue(r.listar().size in 1..2) } finally { alvo.setReadable(true) }
    }

    @Test fun marcador_de_queda_corrompido_ou_diretorio_nao_derruba() {
        val r = padrao()
        dir.mkdirs(); File(dir, "queda-pendente").mkdirs()
        assertFalse(r.quedaPendente())
        r.marcarQuedaVista(); r.apagarTudo(); r.registrar(registro(1, tratado = false))
        assertEquals(1, r.listar().size)
    }

    @Test fun apagar_tudo_com_200_itens_e_depois_usar_de_novo() {
        val r = padrao()
        (1..200).forEach { r.registrar(registro(it, tratado = it != 200)) }
        assertTrue(r.quedaPendente())
        r.apagarTudo()
        assertTrue(r.listar().isEmpty()); assertFalse(r.quedaPendente())
        assertTrue("sobrou arquivo de dados", dir.listFiles().orEmpty().none { it.name.endsWith(".err") || it.name == "queda-pendente" })
        r.apagarTudo() // idempotente, inclusive sem diretório
        File(pasta.root, "outro").let { RegistroErrosArquivo(it).apagarTudo() }
        r.registrar(registro(1)); assertEquals(1, r.listar().size)
    }

    @Test fun apagar_tudo_pela_tela_limpa_a_lista_e_o_disco() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            val r = padrao(); (1..5).forEach { r.registrar(registro(it)) }
            val c = ConsultarDiagnostico(r, object : LeitorVersao { override fun ler() = VersaoApp("0.5.1", 8) },
                object : LeitorAparelho { override fun modelo() = "m"; override fun api() = 1 },
                object : BloqueioRepositorio { override fun ler() = EstadoBloqueio(); override fun salvar(estado: EstadoBloqueio) {} })
            val vm = ErrosViewModel(c, null, false, UnconfinedTestDispatcher())
            assertEquals(5, vm.ui.value.registros.size)
            vm.pedirApagar(); vm.apagarTudo()
            assertTrue(vm.ui.value.registros.isEmpty()); assertTrue(r.listar().isEmpty())
        } finally { Dispatchers.resetMain() }
    }

    @Test fun apagar_tudo_que_nao_apagou_nao_pode_esvaziar_a_tela() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            val teimoso = RegistroEmMemoria().also { it.registrar(registro(1)) }
            val naoApaga = object : RegistroErros by teimoso { override fun apagarTudo() { /* delete() falhou em silencio */ } }
            val c = ConsultarDiagnostico(naoApaga, object : LeitorVersao { override fun ler() = VersaoApp("0.5.1", 8) },
                object : LeitorAparelho { override fun modelo() = "m"; override fun api() = 1 },
                object : BloqueioRepositorio { override fun ler() = EstadoBloqueio(); override fun salvar(estado: EstadoBloqueio) {} })
            val vm = ErrosViewModel(c, null, false, UnconfinedTestDispatcher())
            vm.pedirApagar(); vm.apagarTudo()
            assertEquals("a tela deve refletir o que ainda está gravado", 1, vm.ui.value.registros.size)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun queda_pendente_sobrevive_a_reinicio_e_o_aviso_aparece_uma_vez_so() {
        val a = padrao()
        a.registrar(registro(1, tratado = false))
        val depoisDoReinicio = RegistroErrosArquivo(dir) // novo processo, mesmo diretório
        assertTrue("primeira abertura mostra o aviso", depoisDoReinicio.quedaPendente())
        depoisDoReinicio.marcarQuedaVista() // "Agora não", "Ver registro" ou abrir a tela
        assertFalse(depoisDoReinicio.quedaPendente()); assertFalse(RegistroErrosArquivo(dir).quedaPendente())
        depoisDoReinicio.registrar(registro(2, tratado = true))
        assertFalse("erro tratado não reacende o aviso", RegistroErrosArquivo(dir).quedaPendente())
        depoisDoReinicio.registrar(registro(3, tratado = false))
        assertTrue("nova queda acende de novo", RegistroErrosArquivo(dir).quedaPendente())
    }
}

class QaConcorrenciaECancelamentoTest {
    @get:Rule val pasta = TemporaryFolder()

    @Test fun dois_erros_simultaneos_em_threads_diferentes_sao_gravados_sem_perda_nem_excecao() {
        val registro = RegistroErrosArquivo(File(pasta.root, "d"))
        val reportar = ReportarErro(registro, "0.5.1", 8)
        val pool = Executors.newFixedThreadPool(8)
        val largada = CountDownLatch(1); val falhas = AtomicInteger()
        val n = 8; val porThread = 12
        repeat(n) { t ->
            pool.execute {
                largada.await()
                repeat(porThread) { i ->
                    try {
                        // tipos diferentes por thread e por iteração: o dedupe de 3 s não pode engolir erros distintos
                        val e = if ((t + i) % 2 == 0) IllegalStateException("t$t i$i 11912345678") else IOException("t$t i$i")
                        reportar.tratado("Fluxo $t", "f", e)
                        reportar.queda("Thread-$t", e)
                    } catch (e: Throwable) { falhas.incrementAndGet() }
                }
            }
        }
        largada.countDown(); pool.shutdown(); assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
        assertEquals(0, falhas.get())
        val lista = registro.listar()
        assertTrue("quedas nunca são deduplicadas: ${lista.count { !it.tratado }}", lista.count { !it.tratado } == n * porThread)
        // tratados iguais (mesmo tipo e mesmo ponto do código) em 3 s viram um só, por projeto; nunca some tipo diferente em sequência
        assertTrue("só ${lista.size}", lista.size in (n * porThread)..(2 * n * porThread))
        assertTrue(lista.any { it.tratado } && lista.map { it.tipo }.toSet().size == 2)
        assertTrue(lista.none { it.mensagem.contains("9123") })
        assertTrue(registro.quedaPendente())
    }

    @Test fun dois_erros_quase_juntos_mostram_o_dialogo_do_ultimo_e_guardam_os_dois() {
        val reg = RegistroEmMemoria(); val rep = ReportarErro(reg, "0.5.1", 8)
        rep.tratado("A", "frase A", IllegalStateException("a"))
        rep.tratado("B", "frase B", IOException("b"))
        assertEquals("frase B", rep.visivel.value?.frase)
        assertEquals(listOf("B", "A"), reg.itens.map { it.origem })
        rep.dispensar(); assertNull(rep.visivel.value); assertEquals(2, reg.itens.size)
    }

    @Test fun cancelamento_passa_adiante_em_todas_as_variantes_sem_registrar_nem_chamar_aoFalhar() = runBlocking<Unit> {
        val reg = RegistroEmMemoria(); val rep = ReportarErro(reg, "0.5.1", 8)
        var chamou = false
        // 1) CancellationException lançada pelo próprio bloco
        try { rep.protegido("X", "f", { chamou = true }) { throw CancellationException("c") }; org.junit.Assert.fail() } catch (_: CancellationException) {}
        // 2) TimeoutCancellationException (subclasse): withTimeout estourando dentro do bloco
        try { rep.protegido("X", "f", { chamou = true }) { withTimeout(10) { delay(5_000) } }; org.junit.Assert.fail() } catch (_: CancellationException) {}
        // 3) job cancelado de fora enquanto o bloco suspende
        val job = launch(start = CoroutineStart.UNDISPATCHED) { rep.protegido("X", "f", { chamou = true }) { delay(60_000) } }
        job.cancelAndJoin(); assertTrue(job.isCancelled)
        // 4) versão sem suspensão
        try { rep.protegidoSimples("X", "f", { chamou = true }) { throw CancellationException("s") }; org.junit.Assert.fail() } catch (_: CancellationException) {}
        // 5) async cancelado
        val d = async { rep.protegido("X", "f", { chamou = true }) { delay(60_000) } }
        d.cancel(); try { d.await(); org.junit.Assert.fail() } catch (_: CancellationException) {}
        assertFalse(chamou); assertTrue("cancelar não é erro: ${reg.itens}", reg.itens.isEmpty()); assertNull(rep.visivel.value)
    }

    @Test fun erro_que_nao_e_cancelamento_embrulhado_por_cancelamento_ainda_e_registrado() = runBlocking<Unit> {
        val reg = RegistroEmMemoria(); val rep = ReportarErro(reg, "0.5.1", 8)
        val r = rep.protegido("X", "f") { throw IllegalStateException("real", CancellationException("causa")) }
        assertNull(r); assertEquals(1, reg.itens.size)
    }

    @Test fun registro_que_lanca_em_todas_as_operacoes_nao_propaga_nem_na_queda() {
        val ruim = object : RegistroErros {
            override fun registrar(erro: RegistroErro) = throw OutOfMemoryError()
            override fun listar() = throw IOException(); override fun apagarTudo() = throw IOException()
            override fun quedaPendente() = throw IOException(); override fun marcarQuedaVista() = throw IOException()
        }
        val rep = ReportarErro(ruim, "0.5.1", 8)
        rep.queda("main", IllegalStateException("x")); rep.tratado("o", "f", IllegalStateException("y"))
        assertNotNull(rep.visivel.value)
    }

    @Test fun excecao_cuja_mensagem_lanca_ainda_e_registrada_com_tipo() {
        val venenosa = object : RuntimeException() {
            override val message: String get() = throw IllegalStateException("getMessage explodiu")
        }
        val reg = RegistroEmMemoria(); val rep = ReportarErro(reg, "0.5.1", 8)
        rep.tratado("o", "f", venenosa); rep.queda("main", venenosa)
        assertEquals(2, reg.itens.size)
        assertTrue(reg.itens.all { it.tipo.contains("RuntimeException") || it.tipo.contains("QaConcorrencia") })
    }

    @Test fun excecao_cuja_pilha_lanca_nao_derruba_o_reporter_mesmo_sem_registro() {
        // Contrived (ninguém sobrescreve getStackTrace assim), mas queda e tratado nunca podem propagar.
        val venenosa = object : RuntimeException("x") {
            override fun getStackTrace(): Array<StackTraceElement> = throw IllegalStateException("pilha explodiu")
        }
        val reg = RegistroEmMemoria(); val rep = ReportarErro(reg, "0.5.1", 8)
        rep.tratado("o", "f", venenosa); rep.queda("main", venenosa)
        assertNotNull(rep.visivel.value)
        assertEquals("gera registro mínimo, não nenhum", 2, reg.itens.size)
        assertTrue(reg.itens.all { it.stack.contains("pilha indisponível") && it.tipo.isNotEmpty() })
    }
}

/** Erro com o app trancado e o "so no toque": conferidos no codigo-fonte (Compose nao roda na JVM). */
class QaTrancadoToqueEIsolamentoTest {
    private val raiz = File("src/main/java/com/systekna/zion/clientes")
    private val main = File(raiz, "ui/MainActivity.kt").readText()
    private fun fonte(p: String) = File(raiz, p).readText()

    @Test fun dialogo_e_aviso_de_queda_so_sao_compostos_destrancados_e_o_erro_fica_pendente_no_StateFlow() {
        val i = main.indexOf("if (!configurandoInicial && !trancado)")
        assertTrue(i > 0)
        assertTrue("DialogoErro depois do gate", main.indexOf("DialogoErro(", i) > i)
        assertTrue("aviso de queda depois do gate", main.indexOf("avisoQueda", i) > i)
        assertTrue("nenhuma leitura do StateFlow antes do gate", main.indexOf("reportarErro.visivel") > i)
        // erro enquanto trancado: o StateFlow guarda o valor até alguém dispensar (aparece depois de destrancar)
        val rep = ReportarErro(RegistroEmMemoria(), "0.5.1", 8)
        rep.tratado("Exportar clientes", "f", IllegalStateException("x"))
        assertNotNull(rep.visivel.value)
        assertNotNull("continua pendente", rep.visivel.value)
        rep.dispensar(); assertNull(rep.visivel.value)
    }

    @Test fun aviso_de_queda_marca_como_visto_em_todas_as_saidas() {
        val i = main.indexOf("var avisoQueda")
        val bloco = main.substring(i, main.indexOf("Agora não", i) + 300)
        // descartar e "Agora não" marcam visto na hora; "Ver registro" delega à tela de erros (ErrosViewModel.carregar marca)
        assertEquals(2, Regex("marcarQuedaVista\\(\\)").findAll(bloco).count())
        assertTrue(fonte("ui/diagnostico/ErrosViewModel.kt").contains("consultar.marcarQuedaVista()"))
    }

    @Test fun compartilhar_e_copiar_so_ocorrem_dentro_de_toques() {
        val aplicacao = raiz.walkTopDown().filter { it.extension == "kt" }.toList()
        // 1) só AcoesTexto cria Intent.ACTION_SEND / chooser
        // (o WhatsApp também usa ACTION_SEND/chooser, mas isso é o fluxo de envio; no módulo de diagnóstico só AcoesTexto)
        val comSend = aplicacao.filter { "ui/diagnostico" in it.path && (it.readText().contains("ACTION_SEND") || it.readText().contains("createChooser") || it.readText().contains("startActivity")) }.map { it.name }
        assertEquals(listOf("AcoesTexto.kt"), comSend)
        assertFalse("nada fora de ui/diagnostico aciona AcoesTexto", aplicacao.any { "ui/diagnostico" !in it.path && it.readText().contains("AcoesTexto") })
        // 2) quem chama AcoesTexto.* só o faz dentro de onClick/lambdas de toque (funções locais chamadas só por onClick)
        val telas = listOf("ui/diagnostico/ErrosScreen.kt", "ui/diagnostico/DialogoErro.kt").map(::fonte)
        for (t in telas) {
            assertFalse("LaunchedEffect/init chamando compartilhar", Regex("LaunchedEffect[^}]*AcoesTexto").containsMatchIn(t))
            assertFalse(Regex("init\\s*\\{[^}]*AcoesTexto").containsMatchIn(t))
        }
        val erros = telas[0]
        // cada chamada de copiar( / compartilhar( está em onClick = { ... } ou em acao de AcaoBarra { ... } / Botao*(..., onX)
        val usos = Regex("""(copiar|compartilhar)\(vm\.texto(Um|Tudo)\(""").findAll(erros).toList()
        assertEquals(6, usos.size)
        for (u in usos) {
            val linha = erros.lineSequence().first { it.contains(u.value) }
            assertTrue("fora de um toque: $linha", linha.contains("AcaoBarra(") || linha.contains("onCopiar = {") || linha.contains("onCompartilhar") || linha.contains("Detalhe(detalhe, onCopiar"))
        }
        // nenhum caso de uso/ViewModel/infra conhece AcoesTexto
        assertTrue(aplicacao.filter { it.name != "AcoesTexto.kt" && "ui/diagnostico" !in it.path && it.readText().contains("AcoesTexto") }.isEmpty())
    }

    @Test fun app_sem_internet_e_com_FileProvider_so_no_cache_nunca_no_filesDir() {
        val manifesto = File("src/main/AndroidManifest.xml").readText().replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        assertFalse(manifesto.contains("android.permission.INTERNET"))
        val paths = File("src/main/res/xml/compartilhar_paths.xml").readText().replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        assertFalse("FileProvider não pode expor filesDir (onde mora o registro)", Regex("<files-path|<root-path|<external").containsMatchIn(paths))
    }

    @Test fun registro_fora_do_backup_da_exportacao_e_da_nuvem() {
        val sistema = listOf("ExportarClientes.kt", "ExportacaoClientes.kt").flatMap { n -> raiz.walkTopDown().filter { it.name == n }.toList() }
        assertEquals(2, sistema.size)
        for (f in sistema) for (t in listOf("filesDir", "diagnostico", "RegistroErro", "ReportarErro", "FormatoRegistro")) assertFalse("${f.name} contém $t", f.readText().contains(t))
        val ex = fonte("infrastructure/arquivos/ArquivosExportacaoAndroid.kt")
        assertFalse(ex.contains("filesDir")); assertFalse(ex.contains("diagnostico"))
        // nenhum outro módulo (Room, preferências) importa o registro
        for (f in raiz.walkTopDown().filter { it.extension == "kt" && ("/db/" in it.path || "BloqueioPreferencias" in it.name) }) {
            assertFalse(f.name, f.readText().contains("RegistroErro"))
        }
        val regras = File("src/main/res/xml/data_extraction_rules.xml").readText()
        for (secao in listOf("cloud-backup", "device-transfer")) {
            val bloco = regras.substringAfter("<$secao>").substringBefore("</$secao>")
            assertTrue("$secao exclui files", bloco.contains("""<exclude domain="file" path="." />"""))
        }
        val manifesto = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifesto.contains("""android:allowBackup="false""""))
    }

    @Test fun conteudo_do_registro_nao_aparece_no_backup_json_nem_csv_de_clientes() = runBlocking<Unit> {
        val registro = RegistroEmMemoria(); val rep = ReportarErro(registro, "0.5.1", 8)
        rep.tratado("Backup local", "f", IllegalStateException("SENTINELA-ERRO-XYZ"))
        val repo = RepoFalso().also { it.dados.value = listOf(Cliente.novo("Ana", "11912345678", id = "a")) }
        for (formato in com.systekna.zion.clientes.domain.FormatoExportacao.values()) {
            val arq = com.systekna.zion.clientes.application.ExportarClientes(repo)(formato)
            assertFalse(String(arq.bytes, Charsets.ISO_8859_1).contains("SENTINELA"))
            assertFalse(String(arq.bytes, Charsets.ISO_8859_1).contains("IllegalStateException"))
        }
    }
}

/** Item 3: erro de leitura do Room nos coletores stateIn derruba o app (sem catch). Prova do problema. */
@OptIn(ExperimentalCoroutinesApi::class)
class QaFlowsDoRoomSemCatchTest {
    private val quedas = mutableListOf<Throwable>()
    private var antigo: Thread.UncaughtExceptionHandler? = null
    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()); antigo = Thread.getDefaultUncaughtExceptionHandler(); Thread.setDefaultUncaughtExceptionHandler { _, e -> quedas += e } }
    @After fun tearDown() { Thread.setDefaultUncaughtExceptionHandler(antigo); Dispatchers.resetMain() }

    private class RepoLeituraQuebrada : ClienteRepository by RepoFalso() {
        override fun observarTodos(): Flow<List<Cliente>> = flow { throw IllegalStateException("SQLiteDiskIOException: disk I/O error") }
    }
    private class ModelosLeituraQuebrada : com.systekna.zion.clientes.domain.ModeloRepository by ModeloRepoFalso() {
        override fun observarTodos(): Flow<List<ModeloMensagem>> = flow { throw IllegalStateException("SQLiteDiskIOException: disk I/O error") }
    }

    private fun assinar(f: kotlinx.coroutines.flow.StateFlow<*>) = CoroutineScopeAssinante.assinar(f)

    @Test fun lista_com_leitura_do_banco_quebrada_nao_pode_fechar_o_app() {
        val vm = ListaViewModel(ListarClientes(RepoLeituraQuebrada()), ExcluirCliente(RepoFalso()), ExcluirClientes(RepoFalso()), ReportarErro(RegistroEmMemoria(), "0.5.1", 8))
        val job = assinar(vm.clientes); val job2 = assinar(vm.aniversariantesHoje)
        job.cancel(); job2.cancel()
        assertTrue("o app teria fechado: $quedas", quedas.isEmpty())
    }

    @Test fun modelos_com_leitura_do_banco_quebrada_nao_pode_fechar_o_app() {
        val repo = ModelosLeituraQuebrada()
        val vm = ModelosViewModel(ListarModelos(repo), com.systekna.zion.clientes.application.SalvarModelo(repo), com.systekna.zion.clientes.application.ExcluirModelo(repo), null, ReportarErro(RegistroEmMemoria(), "0.5.1", 8))
        assinar(vm.modelos).cancel()
        assertTrue("o app teria fechado: $quedas", quedas.isEmpty())
    }

    @Test fun aniversariantes_com_leitura_do_banco_quebrada_nao_pode_fechar_o_app() {
        val vm = AniversariantesViewModel(ListarClientes(RepoLeituraQuebrada()))
        assinar(vm.lista).cancel()
        assertTrue("o app teria fechado: $quedas", quedas.isEmpty())
    }

    /** Depois do fix: a exceção do Flow vai para o registro (tratada), a tela entra em estado de erro e o app não cai. */
    @Test fun leitura_quebrada_vai_para_o_registro_e_para_o_estado_de_erro_da_tela() {
        val registro = RegistroEmMemoria()
        val vm = ListaViewModel(ListarClientes(RepoLeituraQuebrada()), ExcluirCliente(RepoFalso()), ExcluirClientes(RepoFalso()), ReportarErro(registro, "0.5.1", 8))
        val job = assinar(vm.clientes)
        assertTrue("a tela precisa saber que a leitura falhou", vm.erroLeitura.value)
        assertNull("sem fingir lista vazia", vm.clientes.value)
        assertTrue(registro.itens.any { it.tratado && it.tipo.contains("IllegalStateException") && it.origem == "Ler clientes" })
        assertTrue("o app teria fechado: $quedas", quedas.isEmpty())
        job.cancel()
    }

    @Test fun tentar_de_novo_le_outra_vez_e_limpa_o_erro() {
        var quebrado = true
        val repo = object : ClienteRepository by RepoFalso() {
            override fun observarTodos(): Flow<List<Cliente>> =
                if (quebrado) flow { throw IllegalStateException("SQLiteDiskIOException") } else flow { emit(emptyList()) }
        }
        val vm = ListaViewModel(ListarClientes(repo), ExcluirCliente(RepoFalso()), ExcluirClientes(RepoFalso()), ReportarErro(RegistroEmMemoria(), "0.5.1", 8))
        val job = assinar(vm.clientes)
        assertTrue(vm.erroLeitura.value)
        quebrado = false; vm.tentarDeNovo()
        assertFalse(vm.erroLeitura.value); assertEquals(emptyList<Cliente>(), vm.clientes.value)
        job.cancel()
    }

    @Test fun modelos_e_aniversariantes_tambem_entram_em_estado_de_erro() {
        val repo = ModelosLeituraQuebrada()
        val m = ModelosViewModel(ListarModelos(repo), com.systekna.zion.clientes.application.SalvarModelo(repo), com.systekna.zion.clientes.application.ExcluirModelo(repo), null, ReportarErro(RegistroEmMemoria(), "0.5.1", 8))
        val a = AniversariantesViewModel(ListarClientes(RepoLeituraQuebrada()), reportar = ReportarErro(RegistroEmMemoria(), "0.5.1", 8))
        assinar(m.modelos).cancel(); assinar(a.lista).cancel()
        assertTrue(m.erroLeitura.value); assertTrue(a.erroLeitura.value)
        assertTrue(quedas.isEmpty())
    }
}

/** Assina um StateFlow (como a tela faz) no dispatcher Main de teste. */
private object CoroutineScopeAssinante {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun assinar(f: kotlinx.coroutines.flow.StateFlow<*>): kotlinx.coroutines.Job =
        kotlinx.coroutines.CoroutineScope(Dispatchers.Main + kotlinx.coroutines.SupervisorJob()).launch { f.collect { } }
}
