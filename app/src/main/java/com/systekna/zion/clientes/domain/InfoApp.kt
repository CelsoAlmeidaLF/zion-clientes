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

/** Textos da seção Sobre: descrição básica do aplicativo e privacidade. */
object SobreApp {
    const val NOME = "ZION Clientes"
    const val DESCRICAO = "Guarda a lista de clientes no seu celular, importa os contatos e abre o WhatsApp com a mensagem pronta. " +
        "Você confere e toca em Enviar: o app nunca envia nada sozinho."
    const val CREDITO = "Feito pela Systekna para o ZION"
    const val PRIVACIDADE = "Seus dados ficam só neste celular. O app não tem internet, não pede conta e não rastreia você. " +
        "As permissões são a de contatos, usada para importar a agenda, e a de biometria, só para o atalho opcional do PIN."
}
