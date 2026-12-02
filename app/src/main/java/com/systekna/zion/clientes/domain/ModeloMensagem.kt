package com.systekna.zion.clientes.domain

import java.time.Instant
import java.util.UUID

/** Modelo de texto reutilizável, com variáveis {nome}, {primeiro_nome} e {aniversario}. */
data class ModeloMensagem(
    val id: String,
    val titulo: String,
    val corpo: String,
    val criadoEm: String,
    val atualizadoEm: String,
    /** Caminho absoluto da imagem fixa do modelo (filesDir/modelos/<id>.jpg), ou null. */
    val imagem: String? = null,
) {

    /** Privacidade: nunca expõe dados pessoais num toString acidental (log, mensagem de exceção, interpolação). */
    override fun toString(): String = "ModeloMensagem(id=$id, dados=[omitido])"
    companion object {
        /** Id fixo do modelo inicial usado como padrão na tela de aniversariantes. */
        const val ID_ANIVERSARIO = "modelo-aniversario"
        const val ID_LEMBRETE = "modelo-lembrete-horario"
        const val ID_PROMOCAO = "modelo-promocao"

        const val TITULO_MAX = 60
        const val CORPO_MAX = 1000

        fun novo(
            titulo: String, corpo: String, agora: Instant = Instant.now(),
            id: String = UUID.randomUUID().toString(), imagem: String? = null,
        ): ModeloMensagem {
            val ts = agora.toString()
            return ModeloMensagem(id, titulo, corpo, ts, ts, imagem)
        }

        /** Modelos que acompanham o app (editáveis e excluíveis). Também semeados pela migração v1 para v2. */
        val INICIAIS: List<Triple<String, String, String>> = listOf(
            Triple(ID_ANIVERSARIO, "Aniversário", "Oi, {primeiro_nome}! Hoje é o seu dia, {aniversario}. A equipe do ZION deseja muita saúde e alegria. Parabéns!"),
            Triple(ID_LEMBRETE, "Lembrete de horário", "Oi, {primeiro_nome}! Passando para lembrar do seu horário no ZION. Se precisar remarcar, é só responder esta mensagem."),
            Triple(ID_PROMOCAO, "Promoção", "Oi, {primeiro_nome}! Estamos com uma condição especial no ZION neste mês. Responda esta mensagem para saber os detalhes."),
        )
    }
}
