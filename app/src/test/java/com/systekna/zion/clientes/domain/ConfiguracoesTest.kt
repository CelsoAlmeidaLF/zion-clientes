package com.systekna.zion.clientes.domain

import com.systekna.zion.clientes.application.BloqueioGatePadrao
import com.systekna.zion.clientes.application.LerEstadoBloqueio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URI

/** Configurações 0.4.0: texto de versão, página de atualização, Sobre e o ponto de extensão do bloqueio (padrões seguros). */
class ConfiguracoesTest {
    private class RepoFalso(var estado: EstadoBloqueio = EstadoBloqueio.DESLIGADO) : BloqueioRepositorio {
        override fun ler() = estado
        override fun salvar(estado: EstadoBloqueio) { this.estado = estado }
    }

    // --- versão
    @Test fun texto_de_versao_mostra_nome_e_codigo() {
        assertEquals("Versão 0.4.0 (código 4)", VersaoApp("0.4.0", 4).texto())
        assertEquals("Versão 1.12.3 (código 120)", VersaoApp("1.12.3", 120L).texto())
    }

    @Test fun versao_do_build_e_0_4_2_codigo_6() {
        val gradle = File("build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 6"))
        assertTrue(gradle.contains("versionName = \"0.4.2\""))
    }

    // --- página de atualização
    @Test fun pagina_de_atualizacao_e_https_do_github_pages_do_zion_clientes() {
        val uri = URI(PaginaAtualizacao.URL)
        assertEquals("https", uri.scheme)
        assertEquals("celsoalmeidalf.github.io", uri.host)
        assertEquals("/zion-clientes/", uri.path)
        assertEquals("https://celsoalmeidalf.github.io/zion-clientes/", PaginaAtualizacao.URL)
    }

    @Test fun explicacao_da_atualizacao_e_a_frase_definida() {
        assertEquals("Se a versão da página for maior que a sua, baixe e instale por cima; seus clientes continuam.", PaginaAtualizacao.EXPLICACAO)
    }

    @Test fun navegador_abre_por_action_view_so_https_e_trata_falta_de_navegador() {
        val src = File("src/main/java/com/systekna/zion/clientes/infrastructure/sistema/SistemaAndroid.kt").readText()
        assertTrue(src.contains("Intent(Intent.ACTION_VIEW, Uri.parse(url))"))
        assertTrue(src.contains("startsWith(\"https://\")"))
        assertTrue("sem navegador não pode derrubar o app", src.contains("catch (_: ActivityNotFoundException)"))
    }

    @Test fun manifesto_continua_sem_internet() {
        val m = File("src/main/AndroidManifest.xml").readText().replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        assertFalse(m.contains("android.permission.INTERNET"))
    }

    // --- sobre
    @Test fun sobre_traz_apenas_descricao_basica_credito_e_privacidade() {
        assertEquals("ZION Clientes", SobreApp.NOME)
        assertTrue(SobreApp.DESCRICAO.isNotBlank())
        assertEquals("Feito pela Systekna para o ZION", SobreApp.CREDITO)
        for (t in listOf("só neste celular", "não tem internet", "não pede conta", "não rastreia", "contatos")) {
            assertTrue(t, SobreApp.PRIVACIDADE.contains(t))
        }
        val tela = File("src/main/java/com/systekna/zion/clientes/ui/configuracoes/ConfiguracoesScreen.kt").readText()
        assertTrue(tela.contains("SobreApp.DESCRICAO"))
        assertTrue(tela.contains("SobreApp.PRIVACIDADE"))
        assertFalse(tela.contains("Novidades da versão"))
        assertFalse(tela.contains("Licença da fonte"))
        assertFalse(tela.contains("Ver licença (OFL)"))
        assertFalse(tela.contains("O app fechou da última vez"))
    }

    @Test fun texto_da_licenca_embarcado_e_igual_ao_do_projeto_e_e_a_ofl() {
        val raw = File("src/main/res/raw/ofl_nunito_sans.txt").readText()
        assertEquals(File("OFL.txt").readText(), raw)
        assertTrue(raw.contains("SIL OPEN FONT LICENSE Version 1.1"))
    }

    // --- bloqueio: padrões seguros
    @Test fun estado_padrao_exige_configurar_pin_no_primeiro_uso() {
        val e = EstadoBloqueio()
        assertFalse(e.ativo); assertFalse(e.temPin); assertFalse(e.biometriaAtiva)
        assertFalse(e.pinConfiguradoInicialmente)
        assertTrue("primeiro uso deve exigir configuração inicial do PIN", e.precisaConfigurarPin)
        assertEquals(TempoBloqueio.PADRAO, e.tempoBloqueio)
        assertEquals(e, EstadoBloqueio.DESLIGADO)

        val comPin = EstadoBloqueio(ativo = true, temPin = true).normalizado()
        assertTrue(comPin.pinConfiguradoInicialmente)
        assertFalse(comPin.precisaConfigurarPin)

        val desligadoDepois = EstadoBloqueio(ativo = false, temPin = false, pinConfiguradoInicialmente = true).normalizado()
        assertFalse("após configurar e desligar conscientemente, não reabre onboarding", desligadoDepois.precisaConfigurarPin)
    }

    @Test fun bloqueio_ativo_sem_pin_e_normalizado_para_desligado() {
        val n = EstadoBloqueio(ativo = true, temPin = false, biometriaAtiva = true).normalizado()
        assertFalse(n.ativo); assertFalse(n.biometriaAtiva)
    }

    @Test fun biometria_sem_bloqueio_ativo_e_descartada_e_estado_valido_e_preservado() {
        assertFalse(EstadoBloqueio(ativo = false, temPin = true, biometriaAtiva = true).normalizado().biometriaAtiva)
        val ok = EstadoBloqueio(true, true, true, TempoBloqueio.APOS_1_MINUTO, pinConfiguradoInicialmente = true)
        assertEquals(ok, ok.normalizado())
    }

    @Test fun tempo_desconhecido_ou_nulo_cai_no_padrao_de_1_minuto() {
        assertEquals(TempoBloqueio.APOS_1_MINUTO, TempoBloqueio.PADRAO)
        assertEquals(TempoBloqueio.PADRAO, TempoBloqueio.deNome(null))
        assertEquals(TempoBloqueio.PADRAO, TempoBloqueio.deNome("lixo"))
        assertEquals(TempoBloqueio.PADRAO, TempoBloqueio.deNome("IMEDIATO")) // opção removida na 0.4.0
        assertEquals(TempoBloqueio.APOS_5_MINUTOS, TempoBloqueio.deNome("APOS_5_MINUTOS"))
        assertEquals(300L, TempoBloqueio.APOS_5_MINUTOS.segundos)
    }

    @Test fun portao_nasce_desbloqueado_e_nunca_bloqueia_com_o_bloqueio_desligado() {
        val gate = BloqueioGatePadrao(RepoFalso())
        assertFalse(gate.bloqueado.value)
        gate.aoParar(1_000); gate.aoIniciar(999_999)
        assertFalse(gate.bloqueado.value)
    }

    @Test fun portao_com_estado_corrompido_ativo_sem_pin_nao_prende_o_usuario() {
        val gate = BloqueioGatePadrao(RepoFalso(EstadoBloqueio(ativo = true, temPin = false)))
        gate.aoIniciar(0)
        assertFalse(gate.bloqueado.value)
    }

    @Test fun ler_estado_devolve_normalizado() {
        assertEquals(EstadoBloqueio.DESLIGADO, LerEstadoBloqueio(RepoFalso(EstadoBloqueio(ativo = true))).invoke())
    }

    @Test fun o_bloqueio_fica_fora_do_room_e_a_main_activity_chama_o_portao_no_onstart_e_no_onstop() {
        val db = File("src/main/java/com/systekna/zion/clientes/infrastructure/db").walkTopDown().filter { it.isFile }.joinToString("\n") { it.readText() }
        assertFalse(db.contains("Bloqueio") || db.contains("pin", ignoreCase = true))
        val main = File("src/main/java/com/systekna/zion/clientes/ui/MainActivity.kt").readText()
        assertTrue(Regex("""override fun onStart\(\)[^}]*bloqueioGate\.aoIniciar\(""").containsMatchIn(main))
        assertTrue(Regex("""override fun onStop\(\)[^}]*bloqueioGate\.aoParar\(""").containsMatchIn(main))
    }

    @Test fun icones_novos_sao_vetores_e_a_engrenagem_esta_na_barra_da_lista() {
        for (n in listOf("ic_settings", "ic_lock", "ic_info")) assertTrue(n, File("src/main/res/drawable/$n.xml").readText().contains("<vector"))
        val lista = File("src/main/java/com/systekna/zion/clientes/ui/lista/ListaScreen.kt").readText()
        assertTrue(lista.contains("ZIcon(R.drawable.ic_settings, \"Configurações\""))
    }
}
