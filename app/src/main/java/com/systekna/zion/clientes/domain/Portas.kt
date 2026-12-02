package com.systekna.zion.clientes.domain

import kotlinx.coroutines.flow.Flow

/** Porta de saída: persistência de clientes. */
interface ClienteRepository {
    fun observarTodos(): Flow<List<Cliente>>
    suspend fun buscarPorId(id: String): Cliente?
    suspend fun buscarPorChave(chave: String): Cliente?
    suspend fun chavesExistentes(): Set<String>
    suspend fun inserir(cliente: Cliente)
    suspend fun atualizar(cliente: Cliente)
    suspend fun excluir(id: String)

    /**
     * Exclui vários clientes de uma vez, tudo ou nada (uma transação). Devolve quantos existiam e foram removidos
     * (ids repetidos ou já apagados não contam).
     */
    suspend fun excluirVarios(ids: Collection<String>): Int

    /** Grava só a data da última mensagem (não mexe em atualizadoEm). */
    suspend fun registrarUltimaMensagem(id: String, dataIso: String)
}

/** Resultado de tentar abrir o WhatsApp. */
enum class ResultadoAbertura {
    ABERTO, SEM_WHATSAPP, FALHA, TEXTO_LONGO,

    /** A imagem não existe mais ou não pôde ser copiada para compartilhar. */
    IMAGEM_INDISPONIVEL,

    /** Os dois WhatsApp estão instalados e o usuário ainda não escolheu qual usar com imagem. */
    ESCOLHER_WHATSAPP,
}

/** Os dois aplicativos que o envio com imagem sabe abrir (pacote usado em setPackage). */
enum class AppWhatsApp(val pacote: String, val rotulo: String) {
    WHATSAPP("com.whatsapp", "WhatsApp"),
    BUSINESS("com.whatsapp.w4b", "WhatsApp Business"),
}

/** Dados para abrir o WhatsApp com uma imagem (ACTION_SEND): [caminhoImagem] já está no cache de compartilhar. */
data class PedidoImagem(val texto: String, val caminhoImagem: String, val jid: String?, val app: AppWhatsApp) {
    /** Privacidade: sem dados pessoais em toString. */
    override fun toString() = "PedidoImagem([omitido])"
}

/** Porta de saída: abre o WhatsApp numa conversa já com o texto pronto. Nunca envia sozinho. */
interface AbridorWhatsApp {
    /** Sem imagem: abre o link wa.me (o Android decide entre os WhatsApp instalados). */
    fun abrir(url: String): ResultadoAbertura

    /** Quais WhatsApp estão instalados, na ordem de [AppWhatsApp]. */
    fun instalados(): List<AppWhatsApp>

    /** Com imagem: ACTION_SEND direto no [PedidoImagem.app]. */
    fun abrirComImagem(pedido: PedidoImagem): ResultadoAbertura
}

/** Porta de saída: qual WhatsApp usar no envio com imagem quando os dois estão instalados. */
interface PreferenciaWhatsApp {
    var preferido: AppWhatsApp?
}

/** Arquivo do cache de compartilhar, com a data da última modificação (ms desde 1970). */
data class ArquivoCache(val nome: String, val modificadoEm: Long)

/**
 * Porta de saída: arquivos de imagem. "ref" é um caminho de arquivo do app ou a URI (texto) devolvida pelo
 * seletor de fotos. As cópias para compartilhar ficam em cacheDir/compartilhar; as imagens de modelo,
 * em filesDir/modelos/<id>.jpg (reduzidas).
 */
interface ArquivosImagem {
    /**
     * Leva [ref] para o cache de compartilhar e devolve o caminho; se já estiver lá, devolve o mesmo. Imagem de fora
     * (seletor) é reduzida a 1600 px e regravada como JPEG; a de modelo (já reduzida) só é copiada. Null se falhar.
     */
    suspend fun copiarParaCompartilhar(ref: String): String?

    /** Reduz (lado maior até 1600 px, JPEG ~85) e grava a imagem do modelo. Devolve o caminho ou null se falhar. */
    suspend fun importarParaModelo(modeloId: String, ref: String): String?

    fun existe(caminho: String): Boolean

    /** Apaga a imagem de um modelo (só aceita caminhos da pasta de modelos). */
    fun apagarImagemModelo(caminho: String)

    fun listarCompartilhar(): List<ArquivoCache>

    fun apagarCompartilhar(nome: String)
}

/** Porta de saída: persistência dos modelos de mensagem. */
interface ModeloRepository {
    fun observarTodos(): Flow<List<ModeloMensagem>>
    suspend fun buscarPorId(id: String): ModeloMensagem?
    suspend fun inserir(modelo: ModeloMensagem)
    suspend fun atualizar(modelo: ModeloMensagem)
    suspend fun excluir(id: String)
}

/** Telefone cru vindo da agenda do aparelho. */
data class TelefoneContato(val numero: String, val ehCelular: Boolean) {
    /** Privacidade: sem dados pessoais em toString. */
    override fun toString() = "TelefoneContato([omitido])"
}

/** Contato cru vindo da agenda do aparelho. */
data class ContatoBruto(
    val nome: String,
    val telefones: List<TelefoneContato>,
    val aniversario: String? = null,
) {
    /** Privacidade: sem dados pessoais em toString. */
    override fun toString() = "ContatoBruto(telefones=${telefones.size}, dados=[omitido])"
}

/** Porta de entrada de dados: leitura dos contatos do celular. */
interface FonteDeContatos {
    suspend fun lerContatos(): List<ContatoBruto>
}

/** Resultado da importação mostrado ao usuário. */
data class ResumoImportacao(val importados: Int, val jaExistiam: Int, val semTelefone: Int)

/** Resultado de abrir o app de Contatos do celular para cadastrar um cliente. */
enum class ResultadoAgenda { ABERTA, SEM_APP_DE_CONTATOS, FALHA }

/**
 * Porta de saída: leva o cliente para a agenda do celular. Quem grava o contato é o app de Contatos, depois da
 * confirmação do usuário: o ZION Clientes não tem (nem pede) a permissão WRITE_CONTACTS.
 */
interface AgendaDoCelular {
    fun abrirCadastro(cliente: Cliente): ResultadoAgenda
}
