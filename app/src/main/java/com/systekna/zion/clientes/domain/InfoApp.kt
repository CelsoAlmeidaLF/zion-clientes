package com.systekna.zion.clientes.domain

/** Versão instalada do app (versionName e versionCode do APK). */
data class VersaoApp(val nome: String, val codigo: Long) {
    /** Texto mostrado em Configurações, por exemplo "Versão 0.4.0 (código 4)". */
    fun texto(): String = "Versão $nome (código $codigo)"
}

/** Onde o usuário confere se há versão nova. O app não acessa a internet: quem abre a página é o navegador. */
object PaginaAtualizacao {
    const val URL = "https://celsoalmeidalf.github.io/zion-clientes/"
    const val EXPLICACAO = "Se a versão da página for maior que a sua, baixe e instale por cima; seus clientes continuam."
}

/** Porta de saída: abre um link no navegador do aparelho. false se não houver app capaz de abrir. */
interface AbridorLink {
    fun abrir(url: String): Boolean
}

/** Porta de saída: lê a versão instalada. */
interface LeitorVersao {
    fun ler(): VersaoApp
}

/** Textos da seção Sobre e as novidades da versão atual (resumo embutido, atualizar a cada versão). */
object SobreApp {
    const val NOME = "ZION Clientes"
    const val DESCRICAO = "Guarda a lista de clientes no seu celular, importa os contatos e abre o WhatsApp com a mensagem pronta. " +
        "Você confere e toca em Enviar: o app nunca envia nada sozinho."
    const val CREDITO = "Feito pela Systekna para o ZION"
    const val PRIVACIDADE = "Seus dados ficam só neste celular. O app não tem internet, não pede conta e não rastreia você. " +
        "As permissões são a de contatos, usada para importar a agenda, e a de biometria, só para o atalho opcional do PIN."
    const val FONTE = "Fonte Nunito Sans, licença SIL Open Font License 1.1."

    /** Versão a que [NOVIDADES] se refere; um teste confere com o versionName do build. */
    const val VERSAO_NOVIDADES = "0.4.0"
    val NOVIDADES = listOf(
        "Nova tela Configurações, no ícone de engrenagem da lista.",
        "Atualização: veja a versão instalada e procure uma nova na página de download.",
        "Sobre o app: privacidade, licença da fonte e novidades.",
        "PIN de acesso (6 números) e biometria como atalho, em Configurações: o app abre trancado e tranca de novo depois do tempo que você escolher.",
        "O PIN só tranca a tela: ele não cifra os dados. Esqueceu o PIN? Não há recuperação; só apagando os dados do app.",
        "Com o PIN ligado, o conteúdo some dos apps recentes e as capturas de tela ficam bloqueadas.",
        "Tudo que é ajuste do app agora fica em Configurações: modelos de mensagem, WhatsApp padrão (comum ou Business) e importar contatos. A barra da lista ficou só com as ações do dia a dia.",
        "Excluir vários clientes de uma vez: na seleção, toque em Excluir selecionados e confirme a quantidade.",
        "Salvar o cliente nos contatos do celular: botão na ficha e opção no cadastro novo. O app de Contatos abre já preenchido e quem salva é você.",
    )
}
