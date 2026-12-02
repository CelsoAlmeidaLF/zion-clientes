package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.AbridorWhatsApp
import com.systekna.zion.clientes.domain.AppWhatsApp
import com.systekna.zion.clientes.domain.ArquivosImagem
import com.systekna.zion.clientes.domain.EstrategiaEnvio
import com.systekna.zion.clientes.domain.LimpezaCache
import com.systekna.zion.clientes.domain.PedidoImagem
import com.systekna.zion.clientes.domain.PreferenciaWhatsApp
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.Mensagem
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.ModeloRepository
import com.systekna.zion.clientes.domain.ResultadoAbertura
import com.systekna.zion.clientes.domain.WhatsAppLink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Modelos ordenados por título (sem diferenciar maiúsculas). */
class ListarModelos(private val repositorio: ModeloRepository) {
    operator fun invoke(): Flow<List<ModeloMensagem>> =
        repositorio.observarTodos().map { l -> l.sortedBy { it.titulo.lowercase() } }
}

sealed interface ResultadoSalvarModelo {
    data class Sucesso(val modelo: ModeloMensagem) : ResultadoSalvarModelo
    data class Invalido(val erroTitulo: String?, val erroCorpo: String?, val erroImagem: String? = null) : ResultadoSalvarModelo
}

/** O que fazer com a imagem fixa do modelo ao salvar. */
sealed interface AlteracaoImagem {
    /** Mantém a imagem atual (ou continua sem). */
    data object Manter : AlteracaoImagem

    /** Apaga o arquivo e deixa o modelo sem imagem. */
    data object Remover : AlteracaoImagem

    /** Usa [ref] (caminho do cache de compartilhar) como nova imagem, reduzida e gravada em filesDir/modelos. */
    data class Nova(val ref: String) : AlteracaoImagem
}

/** Cria (id nulo) ou edita um modelo. Título e corpo obrigatórios, com limite de tamanho. */
class SalvarModelo(
    private val repositorio: ModeloRepository,
    private val arquivos: ArquivosImagem? = null,
    private val relogio: () -> Instant = Instant::now,
) {
    suspend operator fun invoke(
        id: String?, titulo: String, corpo: String, imagem: AlteracaoImagem = AlteracaoImagem.Manter,
    ): ResultadoSalvarModelo {
        val t = titulo.trim()
        val c = corpo.trim()
        val erroTitulo = when {
            t.isEmpty() -> "Informe o título"
            t.length > ModeloMensagem.TITULO_MAX -> "Use até ${ModeloMensagem.TITULO_MAX} caracteres"
            else -> null
        }
        val erroCorpo = when {
            c.isEmpty() -> "Escreva o texto da mensagem"
            c.length > ModeloMensagem.CORPO_MAX -> "Use até ${ModeloMensagem.CORPO_MAX} caracteres"
            else -> null
        }
        if (erroTitulo != null || erroCorpo != null) return ResultadoSalvarModelo.Invalido(erroTitulo, erroCorpo)
        val agora = relogio()
        val atual = id?.let { repositorio.buscarPorId(it) }
        val idFinal = atual?.id ?: UUID.randomUUID().toString()
        var caminho = atual?.imagem
        when (imagem) {
            AlteracaoImagem.Manter, AlteracaoImagem.Remover -> Unit
            is AlteracaoImagem.Nova -> {
                caminho = arquivos?.importarParaModelo(idFinal, imagem.ref)
                    ?: return ResultadoSalvarModelo.Invalido(null, null, "Não foi possível usar esta imagem. Escolha outra.")
            }
        }
        if (imagem == AlteracaoImagem.Remover) caminho = null
        val modelo = try {
            if (atual == null) {
                ModeloMensagem.novo(t, c, agora, idFinal, caminho).also { repositorio.inserir(it) }
            } else {
                atual.copy(titulo = t, corpo = c, atualizadoEm = agora.toString(), imagem = caminho).also { repositorio.atualizar(it) }
            }
        } catch (e: Exception) {
            // Não deixa arquivo órfão se o banco recusou a gravação de um modelo novo.
            if (atual == null && caminho != null) arquivos?.apagarImagemModelo(caminho)
            throw e
        }
        // O arquivo antigo só é apagado depois que o banco já não aponta mais para ele.
        if (imagem == AlteracaoImagem.Remover) atual?.imagem?.let { arquivos?.apagarImagemModelo(it) }
        return ResultadoSalvarModelo.Sucesso(modelo)
    }
}

/** Exclui o modelo e o arquivo da sua imagem. */
class ExcluirModelo(
    private val repositorio: ModeloRepository,
    private val arquivos: ArquivosImagem? = null,
) {
    suspend operator fun invoke(id: String) {
        val imagem = repositorio.buscarPorId(id)?.imagem
        repositorio.excluir(id)
        if (imagem != null) arquivos?.apagarImagemModelo(imagem)
    }
}

/** Copia uma imagem (URI do seletor de fotos ou caminho) para o cache de compartilhar; null se falhar. */
class PrepararImagem(private val arquivos: ArquivosImagem) {
    suspend operator fun invoke(ref: String): String? = arquivos.copiarParaCompartilhar(ref)
}

/** Apaga do cache de compartilhar o que tem mais de 24 h. Nunca toca nas imagens de modelo. Devolve quantos apagou. */
class LimparCompartilhar(
    private val arquivos: ArquivosImagem,
    private val agoraMs: () -> Long = System::currentTimeMillis,
) {
    operator fun invoke(): Int {
        val velhos = LimpezaCache.expirados(arquivos.listarCompartilhar(), agoraMs())
        velhos.forEach { arquivos.apagarCompartilhar(it) }
        return velhos.size
    }
}

/**
 * Abre o WhatsApp com o texto pronto (nunca envia) e, só se abriu, grava a data de hoje como
 * "última mensagem" do cliente. O texto e a imagem enviados não são guardados em lugar nenhum.
 *
 * Sem imagem: link wa.me. Com imagem: ACTION_SEND direto no WhatsApp escolhido, com o jid do cliente
 * (extra não oficial). Com os dois WhatsApp instalados e sem escolha salva, devolve ESCOLHER_WHATSAPP.
 */
class AbrirMensagem(
    private val clientes: ClienteRepository,
    private val abridor: AbridorWhatsApp,
    private val arquivos: ArquivosImagem? = null,
    private val preferencia: PreferenciaWhatsApp? = null,
    private val hoje: () -> LocalDate = { LocalDate.now(ZoneId.systemDefault()) },
) {
    /** Texto final já pronto (edição livre do usuário). [imagem]: caminho ou URI da imagem a anexar, ou null. */
    suspend fun comTexto(cliente: Cliente, texto: String, imagem: String? = null): ResultadoAbertura {
        if (texto.length > Mensagem.LIMITE) return ResultadoAbertura.TEXTO_LONGO
        val r = when (EstrategiaEnvio.para(imagem)) {
            EstrategiaEnvio.WA_ME -> {
                val url = WhatsAppLink.url(cliente.celular, texto) ?: return ResultadoAbertura.FALHA
                abridor.abrir(url)
            }
            EstrategiaEnvio.ACTION_SEND -> abrirComImagem(cliente, texto, imagem!!)
        }
        if (r == ResultadoAbertura.ABERTO) clientes.registrarUltimaMensagem(cliente.id, hoje().toString())
        return r
    }

    /** Renderiza o corpo do modelo com os dados do cliente e abre. */
    suspend fun comModelo(cliente: Cliente, corpo: String, imagem: String? = null): ResultadoAbertura =
        comTexto(cliente, Mensagem.renderizar(corpo, cliente), imagem)

    private suspend fun abrirComImagem(cliente: Cliente, texto: String, imagem: String): ResultadoAbertura {
        // Celular inválido não abre (igual ao wa.me): evita mandar imagem para um contato escolhido por engano.
        val jid = WhatsAppLink.jid(cliente.celular) ?: return ResultadoAbertura.FALHA
        val app = alvo() ?: return if (abridor.instalados().isEmpty()) ResultadoAbertura.SEM_WHATSAPP else ResultadoAbertura.ESCOLHER_WHATSAPP
        val caminho = arquivos?.copiarParaCompartilhar(imagem) ?: return ResultadoAbertura.IMAGEM_INDISPONIVEL
        return abridor.abrirComImagem(PedidoImagem(texto, caminho, jid, app))
    }

    /** Copia a imagem para o cache de compartilhar (uma vez, para a fila inteira). Null se falhar. */
    suspend fun prepararImagem(ref: String): String? = arquivos?.copiarParaCompartilhar(ref)

    fun instalados(): List<AppWhatsApp> = abridor.instalados()

    /** O WhatsApp salvo, se ainda estiver instalado. */
    fun preferido(): AppWhatsApp? = preferencia?.preferido?.takeIf { it in abridor.instalados() }

    /** Grava o WhatsApp padrão; null volta a "perguntar de novo". Único ponto de escrita (Configurações e atalhos do envio). */
    fun definirPreferido(app: AppWhatsApp?) { preferencia?.preferido = app }

    /** Um só instalado: ele. Dois: o preferido. Nenhum, ou dois sem preferência: null. */
    private fun alvo(): AppWhatsApp? {
        val instalados = abridor.instalados()
        return when (instalados.size) {
            0 -> null
            1 -> instalados[0]
            else -> preferido()
        }
    }
}
