package com.systekna.zion.clientes.domain

import com.systekna.zion.clientes.application.BloqueioGatePadrao
import com.systekna.zion.clientes.application.LerEstadoBloqueio
import com.systekna.zion.clientes.application.ServicoPinNaoImplementado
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

    @Test fun versao_do_build_e_0_4_0_codigo_4_e_bate_com_as_novidades() {
        val gradle = File("build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 4"))
        assertTrue(gradle.contains("versionName = \"0.4.0\""))
        assertEquals("0.4.0", SobreApp.VERSAO_NOVIDADES)
        assertTrue(gradle.contains("versionName = \"${SobreApp.VERSAO_NOVIDADES}\""))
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
    @Test fun sobre_traz_privacidade_credito_e_novidades() {
        assertEquals("Feito pela Systekna para o ZION", SobreApp.CREDITO)
        for (t in listOf("só neste celular", "não tem internet", "não pede conta", "não rastreia", "contatos")) {
            assertTrue(t, SobreApp.PRIVACIDADE.contains(t))
        }
        assertTrue(SobreApp.NOVIDADES.isNotEmpty() && SobreApp.NOVIDADES.all { it.isNotBlank() })
        assertTrue(SobreApp.FONTE.contains("Nunito Sans") && SobreApp.FONTE.contains("Open Font License"))
    }

    @Test fun texto_da_licenca_embarcado_e_igual_ao_do_projeto_e_e_a_ofl() {
        val raw = File("src/main/res/raw/ofl_nunito_sans.txt").readText()
        assertEquals(File("OFL.txt").readText(), raw)
        assertTrue(raw.contains("SIL OPEN FONT LICENSE Version 1.1"))
    }

    // --- bloqueio: padrões seguros
    @Test fun estado_padrao_e_tudo_desligado() {
        val e = EstadoBloqueio()
        assertFalse(e.ativo); assertFalse(e.temPin); assertFalse(e.biometriaAtiva)
        assertEquals(TempoBloqueio.IMEDIATO, e.tempoBloqueio)
        assertEquals(e, EstadoBloqueio.DESLIGADO)
    }

    @Test fun bloqueio_ativo_sem_pin_e_normalizado_para_desligado() {
        val n = EstadoBloqueio(ativo = true, temPin = false, biometriaAtiva = true).normalizado()
        assertFalse(n.ativo); assertFalse(n.biometriaAtiva)
    }

    @Test fun biometria_sem_bloqueio_ativo_e_descartada_e_estado_valido_e_preservado() {
        assertFalse(EstadoBloqueio(ativo = false, temPin = true, biometriaAtiva = true).normalizado().biometriaAtiva)
        val ok = EstadoBloqueio(true, true, true, TempoBloqueio.APOS_1_MINUTO)
        assertEquals(ok, ok.normalizado())
    }

    @Test fun tempo_desconhecido_ou_nulo_cai_em_imediato() {
        assertEquals(TempoBloqueio.IMEDIATO, TempoBloqueio.deNome(null))
        assertEquals(TempoBloqueio.IMEDIATO, TempoBloqueio.deNome("lixo"))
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

    @Test fun servico_de_pin_reservado_nao_grava_nem_confere_nada() {
        val s = ServicoPinNaoImplementado()
        assertFalse(s.definirPin("1234".toCharArray()))
        assertFalse(s.verificarPin("1234".toCharArray()))
        assertFalse(s.biometriaDisponivel())
        s.removerPin() // não pode lançar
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
