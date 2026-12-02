package com.systekna.zion.clientes.seguranca

import com.systekna.zion.clientes.application.BloqueioGatePadrao
import com.systekna.zion.clientes.application.GerenciarBloqueio
import com.systekna.zion.clientes.application.ResultadoDefinir
import com.systekna.zion.clientes.application.ResultadoPin
import com.systekna.zion.clientes.domain.DisponibilidadeBiometria
import com.systekna.zion.clientes.domain.EsperaPin
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.FilaEnvio
import com.systekna.zion.clientes.domain.PoliticaPin
import com.systekna.zion.clientes.domain.ServicoPin
import com.systekna.zion.clientes.domain.TempoBloqueio
import com.systekna.zion.clientes.domain.TentativasPin
import com.systekna.zion.clientes.infrastructure.seguranca.BloqueioPreferencias
import com.systekna.zion.clientes.infrastructure.seguranca.TentativasPreferencias
import com.systekna.zion.clientes.infrastructure.seguranca.VerificadorPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Política do PIN, espera crescente, portão (tempo em segundo plano) e regras de GerenciarBloqueio. */
class BloqueioPinTest {
    private class Mundo(estadoInicial: EstadoBloqueio = EstadoBloqueio.DESLIGADO) {
        val prefsPin = PrefsMemoria(); val prefsEstado = PrefsMemoria(); val prefsTent = PrefsMemoria()
        val repo = BloqueioPreferencias(prefsEstado).also { if (estadoInicial != EstadoBloqueio.DESLIGADO) it.salvar(estadoInicial) }
        val selador = SeladorFalso()
        val relogio = RelogioFalso()
        val bio = BiometriaFalsa()
        val apagador = ApagadorFalso()
        val servico = VerificadorPin(prefsPin, selador, 1_000)
        val gate = BloqueioGatePadrao(repo)
        val tentativas = TentativasPreferencias(prefsTent)
        fun gerenciar(servico: ServicoPin = this.servico, t: TentativasPreferencias = tentativas) =
            GerenciarBloqueio(repo, servico, t, relogio, gate, bio, apagador)
        val g = gerenciar()
        fun tudoGravado() = prefsPin.tudoComoTexto() + prefsEstado.tudoComoTexto() + prefsTent.tudoComoTexto()
    }
    private fun c(s: String) = s.toCharArray()
    private fun Mundo.comPin(pin: String = "482915"): Mundo { assertEquals(ResultadoDefinir.Ok, g.ativar(c(pin), c(pin))); return this }

    // --- política do PIN
    @Test fun pin_valido_tem_6_digitos_e_nao_e_facil() {
        assertNull(PoliticaPin.validar(c("482915")))
        assertNull(PoliticaPin.validar(c("135790")))
        for (ruim in listOf("12345", "1234567", "", "12345a", "12 456", "١٢٣٤٥٦")) assertEquals(ruim, PoliticaPin.Problema.TAMANHO, PoliticaPin.validar(c(ruim)))
        for (facil in listOf("000000", "111111", "999999", "123456", "234567", "654321", "987654", "121212", "123123", "454545", "789789")) {
            assertEquals(facil, PoliticaPin.Problema.FACIL, PoliticaPin.validar(c(facil)))
        }
    }

    // --- espera crescente (domínio puro)
    @Test fun espera_comeca_na_quinta_falha_e_cresce_ate_o_teto_de_30_minutos() {
        assertEquals(listOf(0L, 0, 0, 0), (1..4).map { EsperaPin.aposFalha(it) })
        assertEquals(30_000L, EsperaPin.aposFalha(5))
        assertEquals(60_000L, EsperaPin.aposFalha(6))
        assertEquals(300_000L, EsperaPin.aposFalha(7))
        assertEquals(900_000L, EsperaPin.aposFalha(8))
        assertEquals(1_800_000L, EsperaPin.aposFalha(9))
        assertEquals(1_800_000L, EsperaPin.aposFalha(10_000))
    }

    @Test fun restante_conta_pelo_relogio_monotonico_e_o_reinicio_nao_encurta_a_espera() {
        val t = TentativasPin(falhas = 5, esperaMs = 30_000, desdeMs = 100_000, idBoot = 7)
        assertEquals(30_000L, EsperaPin.restanteMs(t, 100_000, 7))
        assertEquals(10_000L, EsperaPin.restanteMs(t, 120_000, 7))
        assertEquals(0L, EsperaPin.restanteMs(t, 130_000, 7))
        assertEquals(0L, EsperaPin.restanteMs(t, 999_999_999, 7))
        assertEquals("reboot: espera inteira", 30_000L, EsperaPin.restanteMs(t, 120_000, 8))
        assertEquals("relógio para trás: espera inteira", 30_000L, EsperaPin.restanteMs(t, 50_000, 7))
        assertEquals(0L, EsperaPin.restanteMs(TentativasPin(), 5, 1))
        assertEquals("valor adulterado é limitado ao teto", 1_800_000L, EsperaPin.restanteMs(TentativasPin(9, Long.MAX_VALUE, 0, 1), 0, 2))
    }

    // --- conferir PIN
    @Test fun quatro_erros_nao_impoem_espera_e_a_quinta_impoe_30_segundos() {
        val m = Mundo().comPin()
        repeat(4) { i ->
            val r = m.g.conferirPin(c("111222")) as ResultadoPin.Errado
            assertEquals(0L, r.esperaMs); assertEquals(4 - i, r.tentativasAteEspera)
        }
        val quinta = m.g.conferirPin(c("111222")) as ResultadoPin.Errado
        assertEquals(30_000L, quinta.esperaMs)
        assertEquals(0, quinta.tentativasAteEspera)
        assertEquals(30_000L, m.g.esperaRestanteMs())
    }

    @Test fun durante_a_espera_nem_o_pin_certo_e_aceito_e_depois_dela_volta_a_valer() {
        val m = Mundo().comPin()
        repeat(5) { m.g.conferirPin(c("111222")) }
        assertEquals(ResultadoPin.Espera(30_000), m.g.conferirPin(c("482915")))
        m.relogio.avancar(29_999)
        assertTrue(m.g.conferirPin(c("482915")) is ResultadoPin.Espera)
        m.relogio.avancar(1)
        assertEquals(ResultadoPin.Ok, m.g.conferirPin(c("482915")))
        assertEquals(TentativasPin(), m.tentativas.ler()) // só um acerto zera
        assertEquals(0L, m.g.esperaRestanteMs())
    }

    @Test fun espera_escala_30s_1_5_15_e_teto_de_30_min_na_conferencia_real() {
        val m = Mundo().comPin()
        repeat(4) { m.g.conferirPin(c("111222")) }
        val esperas = (5..11).map {
            val r = m.g.conferirPin(c("111222")) as ResultadoPin.Errado
            m.relogio.avancar(EsperaPin.TETO_MS) // deixa a espera passar para poder errar de novo
            r.esperaMs
        }
        assertEquals(listOf(30_000L, 60_000, 300_000, 900_000, 1_800_000, 1_800_000, 1_800_000), esperas)
    }

    @Test fun a_espera_e_o_contador_sobrevivem_a_fechar_o_app() {
        val m = Mundo().comPin()
        repeat(5) { m.g.conferirPin(c("111222")) }
        // processo novo: tudo reconstruído sobre as MESMAS preferências
        val novo = GerenciarBloqueio(
            BloqueioPreferencias(m.prefsEstado), VerificadorPin(m.prefsPin, m.selador, 1_000), TentativasPreferencias(m.prefsTent),
            m.relogio, BloqueioGatePadrao(BloqueioPreferencias(m.prefsEstado)), m.bio, m.apagador,
        )
        assertEquals(5, TentativasPreferencias(m.prefsTent).ler().falhas)
        assertTrue(novo.conferirPin(c("482915")) is ResultadoPin.Espera)
    }

    @Test fun a_tentativa_e_gravada_antes_de_conferir_mesmo_se_o_processo_morrer_no_meio() {
        val m = Mundo().comPin()
        val quebra = object : ServicoPin by m.servico {
            override fun verificarPin(pin: CharArray): Boolean = throw IllegalStateException("processo morto")
        }
        val g = m.gerenciar(quebra)
        runCatching { g.conferirPin(c("482915")) }
        assertEquals("a falha já estava em disco", 1, m.tentativas.ler().falhas)
    }

    @Test fun reiniciar_o_aparelho_recomeca_a_espera_inteira() {
        val m = Mundo().comPin()
        repeat(5) { m.g.conferirPin(c("111222")) }
        m.relogio.boot = 2; m.relogio.agora = 10 // novo boot, relógio monotônico recomeçou
        assertEquals(30_000L, m.g.esperaRestanteMs())
        assertTrue(m.g.conferirPin(c("482915")) is ResultadoPin.Espera)
    }

    @Test fun nunca_apaga_dados_por_erro_de_pin() {
        val m = Mundo().comPin()
        repeat(60) { m.relogio.avancar(EsperaPin.TETO_MS); m.g.conferirPin(c("111222")) }
        assertEquals(0, m.apagador.chamadas)
        assertTrue(m.g.estado().ativo && m.g.estado().temPin)
        m.relogio.avancar(EsperaPin.TETO_MS)
        assertEquals(ResultadoPin.Ok, m.g.conferirPin(c("482915")))
    }

    @Test fun o_pin_digitado_e_zerado_depois_da_conferencia_e_nunca_gravado_em_claro() {
        val m = Mundo()
        val novo = c("482915"); val conf = c("482915")
        assertEquals(ResultadoDefinir.Ok, m.g.ativar(novo, conf))
        assertTrue(novo.all { it == '\u0000' } && conf.all { it == '\u0000' })
        val d = c("482915"); m.g.conferirPin(d); assertTrue(d.all { it == '\u0000' })
        val e = c("999000"); m.g.conferirPin(e); assertTrue(e.all { it == '\u0000' })
        for (pin in listOf("482915", "999000")) assertFalse(pin, m.tudoGravado().contains(pin))
    }

    @Test fun verificador_ilegivel_nao_conta_tentativa_e_manda_para_o_esqueci_o_pin() {
        val m = Mundo().comPin()
        m.selador.perderChave()
        assertEquals(ResultadoPin.Ilegivel, m.g.conferirPin(c("482915")))
        assertEquals(0, m.tentativas.ler().falhas)
    }

    // --- ativar / trocar / desativar
    @Test fun ativar_valida_o_pin_e_a_confirmacao() {
        val m = Mundo()
        assertEquals(ResultadoDefinir.Invalido(PoliticaPin.Problema.FACIL), m.g.ativar(c("123456"), c("123456")))
        assertEquals(ResultadoDefinir.Invalido(PoliticaPin.Problema.TAMANHO), m.g.ativar(c("1234"), c("1234")))
        assertEquals(ResultadoDefinir.Diferentes, m.g.ativar(c("482915"), c("482916")))
        assertEquals(EstadoBloqueio.DESLIGADO, m.g.estado())
        assertEquals(ResultadoDefinir.Ok, m.g.ativar(c("482915"), c("482915")))
        val e = m.g.estado()
        assertTrue(e.ativo && e.temPin); assertFalse(e.biometriaAtiva)
    }

    @Test fun ativar_na_sessao_aberta_nao_tranca_o_app_na_hora() {
        val m = Mundo().comPin()
        assertFalse(m.gate.bloqueado.value); assertTrue(m.gate.bloqueioAtivo.value)
    }

    @Test fun ativar_de_novo_com_pin_existente_e_recusado_usar_trocar() {
        val m = Mundo().comPin()
        assertEquals(ResultadoDefinir.Falhou, m.g.ativar(c("135790"), c("135790")))
        assertEquals(ResultadoPin.Ok, m.g.conferirPin(c("482915")))
    }

    @Test fun trocar_pede_o_pin_atual_e_com_o_atual_errado_nada_muda() {
        val m = Mundo().comPin()
        val r = m.g.trocarPin(c("000111"), c("135790"), c("135790"))
        assertTrue(r is ResultadoDefinir.AtualRecusado)
        assertEquals(ResultadoPin.Ok, m.g.conferirPin(c("482915")))
        assertTrue(m.g.conferirPin(c("135790")) is ResultadoPin.Errado)
    }

    @Test fun trocar_com_o_atual_certo_vale_o_novo_e_invalida_o_antigo_e_mantem_a_biometria() {
        val m = Mundo().comPin()
        assertTrue(m.g.prepararBiometria()); m.g.confirmarBiometria()
        assertEquals(ResultadoDefinir.Ok, m.g.trocarPin(c("482915"), c("135790"), c("135790")))
        assertEquals(ResultadoPin.Ok, m.g.conferirPin(c("135790")))
        assertTrue(m.g.conferirPin(c("482915")) is ResultadoPin.Errado)
        assertTrue(m.g.estado().biometriaAtiva)
    }

    @Test fun trocar_com_novo_invalido_nao_gasta_tentativa_do_pin_atual() {
        val m = Mundo().comPin()
        assertEquals(ResultadoDefinir.Invalido(PoliticaPin.Problema.FACIL), m.g.trocarPin(c("482915"), c("111111"), c("111111")))
        assertEquals(ResultadoDefinir.Diferentes, m.g.trocarPin(c("482915"), c("135790"), c("135791")))
        assertEquals(0, m.tentativas.ler().falhas)
        assertEquals(ResultadoPin.Ok, m.g.conferirPin(c("482915")))
    }

    @Test fun trocar_com_o_atual_errado_5_vezes_entra_em_espera_igual_ao_desbloqueio() {
        val m = Mundo().comPin()
        repeat(5) { m.g.trocarPin(c("000111"), c("135790"), c("135790")) }
        assertEquals(30_000L, m.g.esperaRestanteMs())
        assertEquals(ResultadoDefinir.AtualRecusado(ResultadoPin.Espera(30_000)), m.g.trocarPin(c("482915"), c("135790"), c("135790")))
    }

    @Test fun desligar_pede_o_pin_atual_e_so_com_ele_apaga_verificador_e_biometria() {
        val m = Mundo().comPin()
        m.g.prepararBiometria(); m.g.confirmarBiometria()
        assertTrue(m.g.desativar(c("000111")) is ResultadoPin.Errado)
        assertTrue(m.g.estado().ativo); assertTrue(m.prefsPin.mapa.isNotEmpty())
        assertEquals(ResultadoPin.Ok, m.g.desativar(c("482915")))
        val e = m.g.estado()
        assertFalse(e.ativo); assertFalse(e.temPin); assertFalse(e.biometriaAtiva)
        assertTrue(m.prefsPin.mapa.isEmpty()); assertFalse(m.selador.chavePresente()); assertFalse(m.bio.chave)
        assertFalse(m.gate.bloqueado.value); assertFalse(m.gate.bloqueioAtivo.value)
    }

    @Test fun desligar_mantem_o_tempo_escolhido_e_nao_toca_nos_clientes() {
        val m = Mundo().comPin()
        m.g.definirTempo(TempoBloqueio.APOS_15_MINUTOS)
        m.g.desativar(c("482915"))
        assertEquals(TempoBloqueio.APOS_15_MINUTOS, m.g.estado().tempoBloqueio)
        assertEquals(0, m.apagador.chamadas)
    }

    // --- biometria
    @Test fun biometria_so_liga_com_o_pin_ligado_e_biometria_forte_disponivel() {
        val m = Mundo()
        assertFalse("sem PIN", m.g.prepararBiometria())
        m.comPin()
        m.bio.disp = DisponibilidadeBiometria.NAO_CADASTRADA; assertFalse(m.g.prepararBiometria())
        m.bio.disp = DisponibilidadeBiometria.SEM_SENSOR; assertFalse(m.g.prepararBiometria())
        m.bio.disp = DisponibilidadeBiometria.INDISPONIVEL; assertFalse(m.g.prepararBiometria())
        m.bio.disp = DisponibilidadeBiometria.DISPONIVEL; assertTrue(m.g.prepararBiometria())
        assertFalse("só vale depois de confirmar", m.g.estado().biometriaAtiva)
        m.g.confirmarBiometria(); assertTrue(m.g.estado().biometriaAtiva)
    }

    @Test fun biometria_desbloqueia_so_se_ligada_e_zera_as_tentativas_e_o_pin_segue_valendo() {
        val m = Mundo().comPin()
        m.gate.aoParar(0); m.gate.aoIniciar(10_000_000)
        assertTrue(m.gate.bloqueado.value)
        assertFalse("biometria desligada não destranca", m.g.desbloquearComBiometria())
        assertTrue(m.gate.bloqueado.value)
        m.g.prepararBiometria(); m.g.confirmarBiometria()
        repeat(3) { m.g.conferirPin(c("111222")) }
        assertTrue(m.g.desbloquearComBiometria())
        assertFalse(m.gate.bloqueado.value); assertEquals(0, m.tentativas.ler().falhas)
        // PIN continua sendo alternativa
        m.gate.aoParar(0); m.gate.aoIniciar(10_000_000)
        assertEquals(ResultadoPin.Ok, m.g.desbloquearComPin(c("482915")))
        assertFalse(m.gate.bloqueado.value)
    }

    @Test fun biometria_invalidada_pode_ser_desligada_sem_pin_e_apaga_a_chave() {
        val m = Mundo().comPin()
        m.g.prepararBiometria(); m.g.confirmarBiometria()
        m.g.desativarBiometria()
        assertFalse(m.g.estado().biometriaAtiva); assertFalse(m.bio.chave)
        assertTrue(m.g.estado().ativo)
    }

    @Test fun esqueci_o_pin_apaga_pin_biometria_e_pede_ao_sistema_para_apagar_os_dados() {
        val m = Mundo().comPin()
        m.g.prepararBiometria()
        assertTrue(m.g.apagarTudo())
        assertEquals(1, m.apagador.chamadas)
        assertTrue(m.prefsPin.mapa.isEmpty()); assertFalse(m.bio.chave); assertFalse(m.selador.chavePresente())
        m.apagador.aceita = false
        assertFalse("sistema recusou: a UI explica o caminho manual", m.g.apagarTudo())
    }

    // --- tempo e estado
    @Test fun trocar_o_tempo_persiste_e_cada_opcao_tem_o_limite_certo() {
        val m = Mundo().comPin()
        for (t in TempoBloqueio.entries) { m.g.definirTempo(t); assertEquals(t, BloqueioPreferencias(m.prefsEstado).ler().tempoBloqueio) }
        assertEquals(listOf<Long?>(60, 300, 900, 1800, null), TempoBloqueio.entries.map { it.segundos })
    }

    @Test fun invariantes_do_estado_valem_em_toda_a_sequencia_de_operacoes() {
        val m = Mundo()
        fun confere() { val e = m.repo.ler(); assertEquals(e.normalizado(), e); if (e.ativo) assertTrue(e.temPin); if (e.biometriaAtiva) assertTrue(e.ativo) }
        confere(); m.g.ativar(c("482915"), c("482915")); confere()
        m.g.prepararBiometria(); m.g.confirmarBiometria(); confere()
        m.g.trocarPin(c("482915"), c("135790"), c("135790")); confere()
        m.g.desativar(c("135790")); confere()
        m.g.confirmarBiometria(); confere() // sem PIN: não pode ligar
        assertFalse(m.g.estado().biometriaAtiva)
    }

    // --- portão
    @Test fun com_pin_ligado_o_app_nasce_trancado_a_frio() {
        val m = Mundo(EstadoBloqueio(true, true, false, TempoBloqueio.NUNCA))
        assertTrue(m.gate.bloqueado.value)
        m.gate.aoIniciar(5) // primeira abertura, sem saída anterior: continua trancado
        assertTrue(m.gate.bloqueado.value)
    }

    @Test fun sem_pin_o_app_nunca_tranca() {
        val m = Mundo()
        assertFalse(m.gate.bloqueado.value)
        m.gate.aoParar(0); m.gate.aoIniciar(99_999_999)
        assertFalse(m.gate.bloqueado.value)
    }

    @Test fun tranca_so_quando_o_tempo_em_segundo_plano_chega_ao_limite_pelo_relogio_monotonico() {
        for ((tempo, limiteMs) in listOf(TempoBloqueio.APOS_1_MINUTO to 60_000L, TempoBloqueio.APOS_5_MINUTOS to 300_000L, TempoBloqueio.APOS_15_MINUTOS to 900_000L, TempoBloqueio.APOS_30_MINUTOS to 1_800_000L)) {
            val m = Mundo().comPin(); m.g.definirTempo(tempo)
            m.gate.aoParar(1_000); m.gate.aoIniciar(1_000 + limiteMs - 1)
            assertFalse("$tempo logo antes", m.gate.bloqueado.value)
            m.gate.aoParar(5_000); m.gate.aoIniciar(5_000 + limiteMs)
            assertTrue("$tempo no limite", m.gate.bloqueado.value)
        }
    }

    @Test fun nunca_so_tranca_a_frio() {
        val m = Mundo().comPin(); m.g.definirTempo(TempoBloqueio.NUNCA)
        m.gate.aoParar(0); m.gate.aoIniciar(Long.MAX_VALUE / 2)
        assertFalse(m.gate.bloqueado.value)
    }

    @Test fun relogio_que_anda_para_tras_tranca_por_seguranca() {
        val m = Mundo().comPin()
        m.gate.aoParar(10_000_000); m.gate.aoIniciar(5)
        assertTrue(m.gate.bloqueado.value)
    }

    @Test fun girar_a_tela_nao_conta_como_sair_e_um_aoparar_repetido_mantem_o_instante_mais_antigo() {
        val m = Mundo().comPin()
        m.gate.aoIniciar(500) // recriação por troca de configuração: sem aoParar antes
        assertFalse(m.gate.bloqueado.value)
        m.gate.aoParar(1_000); m.gate.aoParar(100_000); m.gate.aoIniciar(61_000)
        assertTrue("conta desde o primeiro aoParar", m.gate.bloqueado.value)
    }

    @Test fun depois_de_desbloquear_o_relogio_recomeca_so_no_proximo_segundo_plano() {
        val m = Mundo().comPin()
        m.gate.aoParar(0); m.gate.aoIniciar(100_000); assertTrue(m.gate.bloqueado.value)
        m.g.desbloquearComPin(c("482915")); assertFalse(m.gate.bloqueado.value)
        m.gate.aoIniciar(100_001) // onStart sem saída: nada
        assertFalse(m.gate.bloqueado.value)
    }

    @Test fun estado_corrompido_ativo_sem_pin_nao_prende_o_usuario() {
        val g = BloqueioGatePadrao(RepoBloqueioFalso(EstadoBloqueio(ativo = true, temPin = false)))
        assertFalse(g.bloqueado.value)
    }

    // --- fila de envio x portão
    @Test fun voltar_do_whatsapp_dentro_do_tempo_nunca_tranca_no_meio_da_fila() {
        val m = Mundo().comPin() // padrão: 1 minuto
        var fila: FilaEnvio = FilaEnvio.criar((1..15).map { "c$it" }, "Oi")!!
        var agora = 0L
        while (!fila.encerrada) {
            fila = fila.abrirAtual()
            m.gate.aoParar(agora)           // o app vai para o WhatsApp
            agora += 45_000                  // 45 s no WhatsApp
            m.gate.aoIniciar(agora)          // volta
            assertFalse("trancou no envio ${fila.posicao}", m.gate.bloqueado.value)
            fila = fila.avancar()
        }
        assertTrue("a fila inteira (11 min) correu sem pedir o PIN", agora > 600_000 && !m.gate.bloqueado.value)
    }

    @Test fun se_trancar_no_meio_a_fila_continua_do_mesmo_ponto_depois_do_desbloqueio() {
        val m = Mundo().comPin()
        var fila = FilaEnvio.criar((1..5).map { "c$it" }, "Oi")!!.abrirAtual().avancar().abrirAtual()
        val antes = fila
        m.gate.aoParar(0); m.gate.aoIniciar(120_000) // ficou 2 min no WhatsApp: tranca
        assertTrue(m.gate.bloqueado.value)
        assertEquals("o portão não toca na fila", antes, fila)
        m.g.desbloquearComPin(c("482915"))
        assertEquals("c2", fila.atualId); fila = fila.avancar(); assertEquals("c3", fila.atualId)
        assertNotNull(fila)
    }

    @Test fun reboot_reancora_uma_vez_persistido_e_nao_regrava_a_cada_leitura() {
        val m = Mundo().comPin()
        repeat(5) { m.g.conferirPin(c("111222")) }
        m.relogio.boot = 2; m.relogio.agora = 5
        assertEquals(30_000L, m.g.esperaRestanteMs())
        assertEquals(TentativasPin(5, 30_000, 5, 2), m.tentativas.ler()) // reancorado e gravado
        m.relogio.avancar(10_000)
        assertEquals(20_000L, m.g.esperaRestanteMs())
        assertEquals("sem regravar a cada leitura", 5L, m.tentativas.ler().desdeMs)
        // outro processo no mesmo boot continua a contagem
        assertEquals(20_000L, GerenciarBloqueio(m.repo, m.servico, TentativasPreferencias(m.prefsTent), m.relogio, m.gate, m.bio, m.apagador).esperaRestanteMs())
    }
}
