package com.systekna.zion.clientes.seguranca

import com.systekna.zion.clientes.application.BloqueioGatePadrao
import com.systekna.zion.clientes.application.GerenciarBloqueio
import com.systekna.zion.clientes.application.ResultadoDefinir
import com.systekna.zion.clientes.application.ResultadoPin
import com.systekna.zion.clientes.domain.EsperaPin
import com.systekna.zion.clientes.domain.PoliticaPin
import com.systekna.zion.clientes.domain.TempoBloqueio
import com.systekna.zion.clientes.domain.TentativasPin
import com.systekna.zion.clientes.infrastructure.seguranca.BloqueioPreferencias
import com.systekna.zion.clientes.infrastructure.seguranca.TentativasPreferencias
import com.systekna.zion.clientes.infrastructure.seguranca.VerificadorPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** QA (Thiago), 0.4.0: lacunas da suíte de entrega do bloqueio (fronteiras, persistência entre instâncias, recusas). */
class QaPinBloqueioTest {
    private class Mundo {
        val prefsPin = PrefsMemoria(); val prefsEstado = PrefsMemoria(); val prefsTent = PrefsMemoria()
        val repo = BloqueioPreferencias(prefsEstado)
        val selador = SeladorFalso(); val relogio = RelogioFalso(); val bio = BiometriaFalsa(); val apagador = ApagadorFalso()
        val gate = BloqueioGatePadrao(repo)
        /** Nova instância sobre as MESMAS preferências: simula o processo morrer e nascer de novo. */
        fun gerenciar() = GerenciarBloqueio(
            repo, VerificadorPin(prefsPin, selador, 1_000), TentativasPreferencias(prefsTent), relogio, gate, bio, apagador,
        )
        val g = gerenciar()
    }
    private fun c(s: String) = s.toCharArray()
    private fun Mundo.comPin(pin: String = "482915"): Mundo { assertEquals(ResultadoDefinir.Ok, g.ativar(c(pin), c(pin))); return this }

    @Test fun um_acerto_zera_o_contador_e_4_erros_depois_dele_nao_impoem_espera() {
        val m = Mundo().comPin()
        repeat(4) { m.g.conferirPin(c("111222")) }
        assertEquals(ResultadoPin.Ok, m.g.conferirPin(c("482915")))
        assertEquals(0, m.prefsTent.mapa.size)      // nada sobrou gravado
        repeat(4) { assertTrue(m.g.conferirPin(c("111222")) is ResultadoPin.Errado) }
        assertEquals(0L, m.g.esperaRestanteMs())
    }

    @Test fun fronteira_exata_da_espera_de_30s_e_a_escalada_continua_depois_de_ela_acabar() {
        val m = Mundo().comPin()
        repeat(5) { m.g.conferirPin(c("111222")) }
        m.relogio.avancar(29_999); assertEquals(1L, m.g.esperaRestanteMs())
        assertTrue(m.g.conferirPin(c("482915")) is ResultadoPin.Espera)         // 1 ms antes: nem o certo vale
        m.relogio.avancar(1); assertEquals(0L, m.g.esperaRestanteMs())
        val r = m.g.conferirPin(c("111222")) as ResultadoPin.Errado             // 6a falha: 60 s, nao volta aos 30 s
        assertEquals(60_000L, r.esperaMs)
    }

    @Test fun espera_e_a_escalada_sobrevivem_a_morte_do_processo() {
        val m = Mundo().comPin()
        repeat(5) { m.g.conferirPin(c("111222")) }; m.relogio.avancar(30_000)
        m.g.conferirPin(c("111222"))                                            // 6a falha: 60 s
        val novo = m.gerenciar()                                                // processo novo, mesmas prefs
        assertEquals(60_000L, novo.esperaRestanteMs())
        m.relogio.avancar(20_000); assertEquals(40_000L, novo.esperaRestanteMs())
        m.relogio.avancar(40_000)
        val r = novo.conferirPin(c("111222")) as ResultadoPin.Errado
        assertEquals("a contagem de falhas atravessa o processo: 7a falha = 5 min", 5 * 60_000L, r.esperaMs)
    }

    @Test fun reboot_recomeca_a_espera_inteira_e_ela_volta_a_contar_depois_do_boot() {
        val m = Mundo().comPin()
        repeat(5) { m.g.conferirPin(c("111222")) }                              // espera de 30 s
        m.relogio.boot = 2; m.relogio.agora = 5                                 // reboot
        assertEquals(30_000L, m.g.esperaRestanteMs())
        m.relogio.avancar(10_000)
        // QA-Z04-01: o certo era 20_000 (reancorar a espera no novo boot). Hoje fica 30_000 para sempre.
        assertEquals("a espera tem que voltar a andar depois do reboot", 20_000L, m.g.esperaRestanteMs())
    }

    @Test fun reboot_com_espera_pendente_nao_prende_o_usuario_fora_do_pin_para_sempre() {
        val m = Mundo().comPin()
        repeat(5) { m.g.conferirPin(c("111222")) }
        m.relogio.boot = 2; m.relogio.agora = 5
        m.relogio.avancar(24 * 3_600_000L)                                      // um dia depois
        assertEquals("PIN certo, um dia depois do reboot, ainda em espera", ResultadoPin.Ok, m.g.conferirPin(c("482915")))
    }

    @Test fun desligar_e_trocar_com_o_pin_certo_durante_a_espera_sao_recusados_e_nada_muda() {
        val m = Mundo().comPin()
        m.g.prepararBiometria(); m.g.confirmarBiometria()
        repeat(5) { m.g.conferirPin(c("111222")) }
        assertTrue(m.g.desativar(c("482915")) is ResultadoPin.Espera)
        val t = m.g.trocarPin(c("482915"), c("739104"), c("739104"))
        assertTrue(t is ResultadoDefinir.AtualRecusado && t.motivo is ResultadoPin.Espera)
        val e = m.g.estado(); assertTrue(e.ativo && e.temPin && e.biometriaAtiva)
        m.relogio.avancar(30_000)
        assertEquals(ResultadoPin.Ok, m.g.desativar(c("482915")))               // depois da espera, o certo vale
        assertFalse(m.g.estado().ativo)
    }

    @Test fun trocar_nao_aceita_pin_novo_igual_ao_facil_nem_diferente_da_confirmacao_e_o_antigo_segue_valendo() {
        val m = Mundo().comPin()
        assertEquals(ResultadoDefinir.Invalido(PoliticaPin.Problema.FACIL), m.g.trocarPin(c("482915"), c("123456"), c("123456")))
        assertEquals(ResultadoDefinir.Diferentes, m.g.trocarPin(c("482915"), c("739104"), c("739105")))
        assertEquals(ResultadoPin.Ok, m.g.conferirPin(c("482915")))
    }

    @Test fun ativar_com_pin_facil_ou_tamanho_errado_nao_liga_nem_grava_nada() {
        for (ruim in listOf("000000", "123456", "121212", "12345", "1234567", "abcdef")) {
            val m = Mundo()
            val r = m.g.ativar(c(ruim), c(ruim))
            assertTrue(ruim, r is ResultadoDefinir.Invalido)
            assertFalse(m.g.estado().ativo); assertTrue(m.prefsPin.mapa.isEmpty())
        }
    }

    @Test fun pin_em_claro_nunca_aparece_nas_preferencias_nem_depois_de_trocar_errar_e_desligar() {
        val m = Mundo().comPin("482915")
        m.g.conferirPin(c("999000")); m.g.trocarPin(c("482915"), c("739104"), c("739104")); m.g.desativar(c("739104"))
        val tudo = m.prefsPin.tudoComoTexto() + m.prefsEstado.tudoComoTexto() + m.prefsTent.tudoComoTexto()
        for (p in listOf("482915", "999000", "739104")) assertFalse(p, tudo.contains(p))
    }

    @Test fun esqueci_o_pin_com_o_sistema_recusando_continua_trancado_e_sem_porta_dos_fundos() {
        val m = Mundo().comPin()
        m.gate.aoParar(0); m.gate.aoIniciar(10_000_000); assertTrue(m.gate.bloqueado.value)
        m.apagador.aceita = false
        assertFalse(m.g.apagarTudo())
        assertTrue("estado segue ligado: nada destranca", m.g.estado().ativo && m.g.estado().temPin)
        assertEquals(ResultadoPin.Ilegivel, m.g.desbloquearComPin(c("482915")))
        assertTrue(m.gate.bloqueado.value)
    }

    @Test fun tempo_vence_na_fronteira_exata_para_cada_opcao_e_nunca_nao_vence() {
        for (t in TempoBloqueio.entries.filter { it.segundos != null }) {
            val ms = t.segundos!! * 1000
            assertFalse(t.name, t.venceu(ms - 1)); assertTrue(t.name, t.venceu(ms)); assertTrue(t.name, t.venceu(-1))
        }
        assertFalse(TempoBloqueio.NUNCA.venceu(Long.MAX_VALUE)); assertEquals(TempoBloqueio.APOS_1_MINUTO, TempoBloqueio.deNome("lixo"))
        assertEquals(TempoBloqueio.APOS_1_MINUTO, TempoBloqueio.deNome(null))
    }

    @Test fun mudar_o_tempo_vale_na_proxima_volta_e_o_relogio_de_parede_nao_entra() {
        val m = Mundo().comPin()
        m.g.definirTempo(TempoBloqueio.APOS_30_MINUTOS)
        m.gate.aoParar(0); m.gate.aoIniciar(29 * 60_000L); assertFalse(m.gate.bloqueado.value)
        m.gate.aoParar(29 * 60_000L); m.gate.aoIniciar(60 * 60_000L); assertTrue(m.gate.bloqueado.value)
    }

    @Test fun politica_pin_arrasto_de_todos_os_pins_nao_trava_e_recusa_os_obvios() {
        var aceitos = 0
        for (n in 0..999_999) if (PoliticaPin.validar("%06d".format(n).toCharArray()) == null) aceitos++
        assertTrue("recusou pouco demais: $aceitos aceitos", aceitos in 990_000..999_900)
        // padroes que a politica (igual a da Agenda) deixa passar: sao ponto de atencao, nao especificacao
        for (obvio in listOf("000000", "111111", "012345", "543210", "696969")) assertEquals(obvio, PoliticaPin.Problema.FACIL, PoliticaPin.validar(obvio.toCharArray()))
        assertNull(PoliticaPin.validar("112233".toCharArray()))
    }

    @Test fun tentativas_corrompidas_no_disco_nunca_viram_espera_maior_que_o_teto() {
        val t = TentativasPin(falhas = 99, esperaMs = Long.MAX_VALUE, desdeMs = 0, idBoot = 1)
        assertEquals(EsperaPin.TETO_MS, EsperaPin.restanteMs(t, 0, 1))
        assertEquals(0L, EsperaPin.restanteMs(TentativasPin(5, -5, 0, 1), 0, 1))
    }
}

/** QA (Thiago), revalidacao do commit 5cb47f9: tentar burlar a espera pela reancoragem. */
class QaReancoragemTest {
    private class M {
        val pp = PrefsMemoria(); val pe = PrefsMemoria(); val pt = PrefsMemoria()
        val repo = BloqueioPreferencias(pe); val sel = SeladorFalso(); val rel = RelogioFalso(); val gate = BloqueioGatePadrao(repo)
        fun g() = GerenciarBloqueio(repo, VerificadorPin(pp, sel, 1_000), TentativasPreferencias(pt), rel, gate, BiometriaFalsa(), ApagadorFalso())
        val g0 = g().also { it.ativar("482915".toCharArray(), "482915".toCharArray()) }
        fun errar(n: Int, g: GerenciarBloqueio = g0) = repeat(n) { g.conferirPin("111222".toCharArray()) }
        fun reboot(uptime: Long) { rel.boot += 1; rel.agora = uptime }
    }
    private fun c(s: String) = s.toCharArray()

    @Test fun varios_reboots_com_a_tela_lendo_a_espera_nunca_a_encurtam() {
        val m = M(); m.errar(5)
        var anterior = 30_000L
        repeat(10) {
            m.rel.avancar(10_000); m.reboot(5_000)               // reinicia a cada 10 s, tela de bloqueio le ao abrir
            val r = m.g().esperaRestanteMs()
            assertTrue("reboot encurtou: $r", r >= anterior || r == 30_000L)
            assertEquals(30_000L, r)
        }
    }

    @Test fun reboot_e_leitura_repetida_no_mesmo_boot_contam_normalmente_sem_reancorar_de_novo() {
        val m = M(); m.errar(5); m.reboot(1_000)
        val g = m.g(); assertEquals(30_000L, g.esperaRestanteMs())
        m.rel.avancar(12_000); assertEquals(18_000L, g.esperaRestanteMs()); assertEquals(18_000L, m.g().esperaRestanteMs())
    }

    @Test fun mexer_na_data_nao_muda_nada_pois_so_o_monotonico_e_o_boot_contam() {
        val m = M(); m.errar(5); m.rel.avancar(10_000)
        assertEquals(20_000L, m.g().esperaRestanteMs())            // relogio de parede nem existe na conta
    }

    @Test fun apos_reboot_a_escalada_de_falhas_continua_e_nao_volta_aos_30s() {
        val m = M(); m.errar(5); m.reboot(1_000)
        val g = m.g(); g.esperaRestanteMs(); m.rel.avancar(30_000)
        val r = g.conferirPin(c("111222")) as ResultadoPin.Errado
        assertEquals(60_000L, r.esperaMs)
    }

    @Test fun reboot_com_espera_ja_vencida_antes_nao_da_brecha_de_tentativas_extras() {
        val m = M(); m.errar(5); m.rel.avancar(40_000); m.reboot(1_000)
        val g = m.g(); g.esperaRestanteMs()
        m.rel.avancar(30_000)
        assertTrue((g.conferirPin(c("111222")) as ResultadoPin.Errado).esperaMs == 60_000L)   // falhas ficaram em 5
    }

    @Test fun id_de_boot_indisponivel_menos_1_nao_quebra_e_relogio_para_tras_reancora() {
        val m = M(); m.rel.boot = -1; m.errar(5)
        m.rel.agora = 3                                           // reboot nao detectado (boot -1 igual), relogio voltou
        val r = m.g().esperaRestanteMs()
        assertTrue(r in 1..30_000)
    }

    @Test fun limite_conhecido_conferir_sem_leitura_previa_desconta_o_tempo_de_boot_nunca_alem_do_teto() {
        val m = M(); m.errar(5); m.reboot(25_000)
        val r = m.g().conferirPin(c("482915"))                    // 1a leitura do boot e uma conferencia (nao ocorre na UI)
        assertTrue("restam 5 s no maximo: $r", r is ResultadoPin.Espera && r.restanteMs == 5_000L)
        val m2 = M(); m2.errar(5); m2.reboot(24 * 3_600_000L)
        assertEquals(ResultadoPin.Ok, m2.g().conferirPin(c("482915")))   // uptime longo zera: so se a tela nao leu antes
    }

    @Test fun espera_gravada_so_uma_vez_apos_reboot_e_pin_nunca_vai_ao_disco() {
        val m = M(); m.errar(5); m.reboot(1_000)
        m.g().esperaRestanteMs()
        val tudo = m.pp.tudoComoTexto() + m.pe.tudoComoTexto() + m.pt.tudoComoTexto()
        assertFalse(tudo.contains("482915")); assertFalse(tudo.contains("111222"))
    }
}
