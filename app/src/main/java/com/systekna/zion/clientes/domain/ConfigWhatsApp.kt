package com.systekna.zion.clientes.domain

/**
 * O que a linha "WhatsApp padrão" de Configurações mostra, a partir dos WhatsApp instalados e da escolha salva.
 * A escolha só tem sentido com os dois instalados; com um só, ele é usado sem perguntar.
 */
data class LinhaWhatsApp(
    val texto: String,
    /** Dois instalados: dá para escolher/trocar o padrão. */
    val podeEscolher: Boolean,
    /** Dois instalados e uma escolha salva: dá para voltar a "perguntar de novo". */
    val podePerguntarDeNovo: Boolean,
) {
    companion object {
        fun de(instalados: List<AppWhatsApp>, preferido: AppWhatsApp?): LinhaWhatsApp = when (instalados.size) {
            0 -> LinhaWhatsApp("Nenhum WhatsApp instalado neste celular.", podeEscolher = false, podePerguntarDeNovo = false)
            1 -> LinhaWhatsApp("Instalado: ${instalados[0].rotulo}. É ele que o app abre.", podeEscolher = false, podePerguntarDeNovo = false)
            else -> {
                val salvo = preferido?.takeIf { it in instalados }
                if (salvo != null) LinhaWhatsApp("Padrão: ${salvo.rotulo}.", podeEscolher = true, podePerguntarDeNovo = true)
                else LinhaWhatsApp("Os dois estão instalados. O app pergunta qual usar ao abrir.", podeEscolher = true, podePerguntarDeNovo = false)
            }
        }
    }
}
