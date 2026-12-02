package com.systekna.zion.clientes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DadosContatoTest {
    @Test fun celular_leva_55_e_mascara_de_11_digitos() {
        val d = DadosContato.de(Cliente.novo("Ana Souza", "11912345678"))
        assertEquals("Ana Souza", d.nome)
        assertEquals("+55 (11) 91234-5678", d.celular)
    }

    @Test fun celular_antigo_de_10_digitos_usa_a_mascara_de_8() {
        assertEquals("+55 (21) 3333-4444", DadosContato.de(Cliente.novo("Bia", "2133334444")).celular)
    }

    @Test fun celular_que_ja_veio_com_ddi_nao_duplica_o_55() {
        assertEquals("+55 (11) 91234-5678", DadosContato.de(Cliente.novo("Ana", "5511912345678")).celular)
    }

    @Test fun aniversario_com_ano_vai_em_iso_completo() {
        assertEquals("1985-10-20", DadosContato.de(Cliente.novo("Caio", "31977771111", Aniversario(20, 10, 1985))).aniversario)
    }

    @Test fun aniversario_sem_ano_vai_no_formato_traco_traco_mes_dia() {
        assertEquals("--03-08", DadosContato.de(Cliente.novo("Bia", "21988887777", Aniversario(8, 3))).aniversario)
    }

    @Test fun sem_aniversario_nao_manda_a_linha_de_evento() {
        assertNull(DadosContato.de(Cliente.novo("Duda", "21988887777")).aniversario)
    }

    @Test fun nome_e_aparado() {
        assertEquals("Eva", DadosContato.de(Cliente.novo("  Eva ", "21988887777")).nome)
    }

    @Test fun avisos_do_app_de_contatos() {
        assertNull(ResultadoAgenda.ABERTA.aviso())
        assertTrue(ResultadoAgenda.SEM_APP_DE_CONTATOS.aviso()!!.contains("app de Contatos"))
        assertTrue(ResultadoAgenda.FALHA.aviso()!!.isNotBlank())
    }

    // O adaptador usa classes do Android (não rodam na JVM dos testes): guardas lendo o fonte.
    private val adaptador = File("src/main/java/com/systekna/zion/clientes/infrastructure/contacts/AgendaDoCelularAndroid.kt").readText()

    @Test fun adaptador_usa_insert_com_tipo_raw_contacts_celular_e_evento_de_aniversario() {
        assertTrue(adaptador.contains("Intent(ContactsContract.Intents.Insert.ACTION)"))
        assertTrue(adaptador.contains("type = ContactsContract.RawContacts.CONTENT_TYPE"))
        assertTrue(adaptador.contains("Insert.NAME") && adaptador.contains("Insert.PHONE,") && adaptador.contains("Phone.TYPE_MOBILE"))
        assertTrue(adaptador.contains("Event.CONTENT_ITEM_TYPE") && adaptador.contains("Event.TYPE_BIRTHDAY") && adaptador.contains("Insert.DATA"))
    }

    @Test fun sem_app_de_contatos_nao_derruba_o_app() {
        assertTrue(adaptador.contains("catch (_: ActivityNotFoundException)"))
        assertTrue(adaptador.contains("ResultadoAgenda.SEM_APP_DE_CONTATOS"))
    }

    @Test fun nao_pede_write_contacts_nem_usa_content_resolver_para_gravar() {
        val manifesto = File("src/main/AndroidManifest.xml").readText().replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        assertFalse(manifesto.contains("WRITE_CONTACTS"))
        assertFalse(adaptador.contains("contentResolver") || adaptador.contains("applyBatch"))
    }

    @Test fun icone_user_plus_e_vetorial() {
        assertTrue(File("src/main/res/drawable/ic_user_plus.xml").readText().contains("<vector"))
    }
}

class LinhaWhatsAppTest {
    private val ambos = AppWhatsApp.entries

    @Test fun sem_nenhum_instalado_so_informa() {
        val l = LinhaWhatsApp.de(emptyList(), null)
        assertTrue(l.texto.contains("Nenhum WhatsApp")); assertFalse(l.podeEscolher); assertFalse(l.podePerguntarDeNovo)
    }

    @Test fun com_um_instalado_mostra_qual_e_sem_escolha() {
        val l = LinhaWhatsApp.de(listOf(AppWhatsApp.BUSINESS), null)
        assertTrue(l.texto.contains("WhatsApp Business")); assertFalse(l.podeEscolher)
        assertFalse(LinhaWhatsApp.de(listOf(AppWhatsApp.WHATSAPP), AppWhatsApp.BUSINESS).podeEscolher)
    }

    @Test fun com_os_dois_e_escolha_salva_mostra_o_padrao_e_permite_trocar_e_perguntar_de_novo() {
        val l = LinhaWhatsApp.de(ambos, AppWhatsApp.BUSINESS)
        assertEquals("Padrão: WhatsApp Business.", l.texto); assertTrue(l.podeEscolher); assertTrue(l.podePerguntarDeNovo)
    }

    @Test fun com_os_dois_e_sem_escolha_diz_que_pergunta_ao_abrir() {
        val l = LinhaWhatsApp.de(ambos, null)
        assertTrue(l.texto.contains("pergunta")); assertTrue(l.podeEscolher); assertFalse(l.podePerguntarDeNovo)
    }

    @Test fun escolha_de_app_que_nao_esta_mais_instalado_e_ignorada() {
        assertFalse(LinhaWhatsApp.de(ambos.filter { it == AppWhatsApp.WHATSAPP }, AppWhatsApp.BUSINESS).podePerguntarDeNovo)
        assertTrue(LinhaWhatsApp.de(ambos, null).texto.contains("Os dois"))
    }
}

/** Guardas de fonte da reorganização: a barra da lista só com o dia a dia; tudo de configuração em Configurações. */
class CentralizacaoConfiguracoesTest {
    private val base = "src/main/java/com/systekna/zion/clientes/ui"
    private val lista = File("$base/lista/ListaScreen.kt").readText()
    private val config = File("$base/configuracoes/ConfiguracoesScreen.kt").readText()
    private val barra = lista.substring(lista.indexOf("ZionAppBar(\n                    titulo = \"Clientes\""), lista.indexOf("CampoBusca(busca"))

    @Test fun barra_da_lista_so_tem_buscar_selecionar_aniversariantes_e_engrenagem() {
        assertTrue(barra.contains("ic_list_checks") && barra.contains("ic_cake") && barra.contains("ic_settings"))
        assertFalse("importar saiu da barra", barra.contains("ic_download") || barra.contains("Importar contatos do celular") || barra.contains("onImportar"))
        assertFalse("modelos saíram da barra", barra.contains("ic_file_text") || barra.contains("Modelos de mensagem") || barra.contains("onModelos"))
        assertEquals("só 3 ícones na barra", 3, Regex("IconButton\\(").findAll(barra).count())
    }

    @Test fun a_lista_nem_recebe_mais_o_atalho_de_modelos() {
        assertFalse(lista.contains("onModelos"))
    }

    @Test fun configuracoes_tem_as_secoes_na_ordem_definida() {
        val ordem = listOf("Secao(\"Segurança\"", "Secao(\"Mensagens\"", "Secao(\"Contatos\"", "Secao(\"Atualização\"", "Secao(\"Sobre\"").map { config.indexOf(it) }
        assertTrue(ordem.all { it >= 0 })
        assertEquals(ordem.sorted(), ordem)
    }

    @Test fun configuracoes_traz_modelos_whatsapp_padrao_importar_e_exportar_desabilitado() {
        assertTrue(config.contains("\"Modelos de mensagem\"") && config.contains("onModelos"))
        assertTrue(config.contains("\"WhatsApp padrão\"") && config.contains("\"Perguntar de novo\"") && config.contains("LinhaWhatsApp.de("))
        assertTrue(config.contains("\"Importar contatos do celular\"") && config.contains("onImportar"))
        assertTrue(config.contains("Exportar clientes (CSV, JSON ou Excel): em breve") && config.contains("onClick = null"))
    }

    @Test fun a_navegacao_leva_modelos_e_importar_pelas_configuracoes() {
        val main = File("$base/MainActivity.kt").readText()
        val tela = main.substring(main.indexOf("composable(\"configuracoes\")"), main.indexOf("composable(\"importar\")"))
        assertTrue(tela.contains("onModelos = { nav.navigate(\"modelos\") }") && tela.contains("onImportar = { nav.navigate(\"importar\") }"))
    }

    @Test fun exclusao_em_lote_na_selecao_com_perigo_icone_trash_e_confirmacao_com_quantidade() {
        assertTrue(lista.contains("\"Excluir selecionados\""))
        assertTrue(lista.contains("ExclusaoLote.titulo(quantidade)") && lista.contains("BotaoPerigo(ExclusaoLote.botao(quantidade)"))
        assertTrue(lista.contains("ExclusaoLote.resultado(it)"))
    }

    @Test fun ficha_e_cadastro_novo_tem_as_opcoes_de_contatos() {
        val form = File("$base/form/FormScreen.kt").readText()
        assertTrue(form.contains("\"Salvar nos contatos do celular\"") && form.contains("ic_user_plus"))
        assertTrue(form.contains("\"Salvar também nos contatos do celular\""))
    }

    @Test fun sem_emoji_nas_telas_novas() {
        val emoji = Regex("[\\x{1F300}-\\x{1FAFF}\\x{2600}-\\x{27BF}]")
        for (f in listOf(lista, config, File("$base/form/FormScreen.kt").readText(), File("src/main/java/com/systekna/zion/clientes/domain/InfoApp.kt").readText())) assertFalse(emoji.containsMatchIn(f))
    }

    @Test fun novidades_da_0_4_0_falam_das_tres_mudancas() {
        val t = SobreApp.NOVIDADES.joinToString("\n")
        assertTrue(t.contains("Configurações") && t.contains("Excluir selecionados") && t.contains("contatos do celular"))
        assertEquals("0.4.0", SobreApp.VERSAO_NOVIDADES)
    }
}
