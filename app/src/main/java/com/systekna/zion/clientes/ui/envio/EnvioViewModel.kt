package com.systekna.zion.clientes.ui.envio

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.AbrirMensagem
import com.systekna.zion.clientes.application.ListarModelos
import com.systekna.zion.clientes.application.PrepararImagem
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.application.FRASE_LEITURA
import com.systekna.zion.clientes.application.protegido
import com.systekna.zion.clientes.application.protegidoNaLeitura
import com.systekna.zion.clientes.domain.AppWhatsApp
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.FilaEnvio
import com.systekna.zion.clientes.domain.Mensagem
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.ResultadoAbertura
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** O que a tela da fila mostra. */
data class FilaUi(
    val atualNome: String?,
    val proximoNome: String?,
    val posicao: Int,
    val total: Int,
    val aberto: Boolean,
    val encerrada: Boolean,
    val parada: Boolean,
    val temProximo: Boolean,
    val abertos: Int,
    val pulados: Int,
    /** A fila leva uma imagem (a mesma para todos). */
    val comImagem: Boolean = false,
)

/** Quais WhatsApp existem no aparelho e qual está salvo para o envio com imagem. */
data class EstadoWhatsApp(val instalados: List<AppWhatsApp> = emptyList(), val preferido: AppWhatsApp? = null) {
    val doisInstalados: Boolean get() = instalados.size > 1
}

/**
 * Envio por WhatsApp, compartilhado entre telas (escopo da Activity). A fila vive no
 * [SavedStateHandle]: sobrevive à rotação, ao app ir para o fundo e à morte do processo.
 * Nada é enviado nem aberto sozinho: cada abertura parte de um toque do usuário.
 */
class EnvioViewModel(
    private val estado: SavedStateHandle,
    listarModelos: ListarModelos,
    private val clientes: ClienteRepository,
    private val abrirMensagem: AbrirMensagem,
    private val prepararImagem: PrepararImagem? = null,
    private val reportar: ReportarErro? = null,
) : ViewModel() {

    private val tentativa = MutableStateFlow(0)
    private val _erroLeitura = MutableStateFlow(false)

    /** A leitura dos modelos ou da fila no banco falhou: a lista de clientes avisa e oferece "Tentar de novo". */
    val erroLeitura: StateFlow<Boolean> = _erroLeitura

    fun tentarDeNovo() { _erroLeitura.value = false; tentativa.update { it + 1 } }

    @OptIn(ExperimentalCoroutinesApi::class)
    val modelos: StateFlow<List<ModeloMensagem>> = tentativa
        .flatMapLatest {
            listarModelos().protegidoNaLeitura(reportar, "Ler modelos", "Não foi possível ler os modelos de mensagem.") { _erroLeitura.value = true }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _fila = MutableStateFlow(lerFila())
    val fila: StateFlow<FilaEnvio?> = _fila

    /** Mensagem de aviso (ex.: WhatsApp não instalado), exibida em diálogo até ser dispensada. */
    private val _aviso = MutableStateFlow<String?>(null)
    val aviso: StateFlow<String?> = _aviso

    private val _whatsApp = MutableStateFlow(lerWhatsApp())
    val whatsApp: StateFlow<EstadoWhatsApp> = _whatsApp

    /** true enquanto o diálogo "Abrir com qual WhatsApp?" está aberto. */
    private val _escolhendoWhatsApp = MutableStateFlow(false)
    val escolhendoWhatsApp: StateFlow<Boolean> = _escolhendoWhatsApp

    /** O que refazer depois que o usuário escolher o WhatsApp (null quando ele só quis trocar a preferência). */
    private var aoEscolher: (() -> Unit)? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val filaUi: StateFlow<FilaUi?> = tentativa.flatMapLatest {
        val todosOsClientes = clientes.observarTodos()
            .protegidoNaLeitura(reportar, "Ler fila de envio", FRASE_LEITURA) { _erroLeitura.value = true }
        combine(_fila, todosOsClientes) { f, todos ->
            if (f == null) null else {
                val porId = todos.associateBy { it.id }
                FilaUi(
                    atualNome = f.atualId?.let { porId[it]?.nome },
                    proximoNome = f.proximoId?.let { porId[it]?.nome },
                    posicao = f.posicao, total = f.total, aberto = f.aberto, encerrada = f.encerrada,
                    parada = f.parada, temProximo = f.temProximo, abertos = f.abertos, pulados = f.pulados,
                    comImagem = f.imagem != null,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun dispensarAviso() { _aviso.value = null }

    /** Copia a imagem escolhida no seletor de fotos (URI) para o cache do app; devolve o caminho ou null. */
    suspend fun copiarEscolhida(uri: String): String? =
        reportar.protegido(ORIGEM_IMAGEM, "Não foi possível usar a imagem.") { prepararImagem?.invoke(uri) }

    /** Abre o WhatsApp de um cliente com o texto final (já editado) e, opcionalmente, uma imagem. */
    fun abrirIndividual(cliente: Cliente, texto: String, imagem: String? = null) {
        viewModelScope.launch {
            val r = reportar.protegido(origem(imagem), FRASE) { abrirMensagem.comTexto(cliente, texto, imagem) } ?: return@launch
            if (r == ResultadoAbertura.ESCOLHER_WHATSAPP) aoEscolher = { abrirIndividual(cliente, texto, imagem) }
            avisar(r)
        }
    }

    /**
     * Começa a fila e abre o WhatsApp do 1º cliente; [aoIniciar] roda só se abriu. A imagem (se houver) é copiada
     * uma única vez para o cache e a fila guarda esse caminho: todos recebem a mesma cópia.
     */
    fun iniciarFila(ids: List<String>, corpo: String, imagem: String? = null, aoIniciar: () -> Unit) {
        viewModelScope.launch {
            reportar.protegido(ORIGEM_FILA, FRASE) {
                val caminho = if (imagem.isNullOrBlank()) null else abrirMensagem.prepararImagem(imagem)
                if (!imagem.isNullOrBlank() && caminho == null) { avisar(ResultadoAbertura.IMAGEM_INDISPONIVEL); return@protegido }
                val fila = FilaEnvio.criar(ids, corpo, caminho) ?: return@protegido
                val r = abrirAtual(fila, persistirFalha = false)
                if (r == ResultadoAbertura.ABERTO) aoIniciar()
                else if (r == ResultadoAbertura.ESCOLHER_WHATSAPP) aoEscolher = { iniciarFila(ids, corpo, caminho, aoIniciar) }
            }
        }
    }

    /** Reabre o WhatsApp do cliente atual (quando a abertura anterior falhou ou ainda não houve). */
    fun abrirAtual() {
        val f = _fila.value ?: return
        viewModelScope.launch { reportar.protegido(ORIGEM_FILA, FRASE) { abrirAtual(f) } }
    }

    /** A cópia em cache da imagem sumiu: a fila passa a usar [caminho] (já copiado) e reabre só o cliente atual. */
    fun trocarImagemDaFila(caminho: String) {
        val f = _fila.value ?: return
        if (f.encerrada) return
        val nova = f.copy(imagem = caminho)
        gravar(nova)
        viewModelScope.launch { reportar.protegido(ORIGEM_FILA, FRASE) { abrirAtual(nova) } }
    }

    /** Segue a fila sem imagem (os próximos vão pelo wa.me) e reabre só o cliente atual. */
    fun seguirSemImagem() {
        val f = _fila.value ?: return
        if (f.encerrada) return
        val nova = f.copy(imagem = null)
        gravar(nova)
        viewModelScope.launch { reportar.protegido(ORIGEM_FILA, FRASE) { abrirAtual(nova) } }
    }

    /** Usuário escolheu o WhatsApp: salva a preferência e refaz a abertura que estava pendente. */
    fun escolherWhatsApp(app: AppWhatsApp) {
        abrirMensagem.definirPreferido(app)
        _whatsApp.value = lerWhatsApp()
        _escolhendoWhatsApp.value = false
        aoEscolher?.invoke()
        aoEscolher = null
    }

    /** Abre o diálogo de escolha só para trocar a preferência (sem abrir nada depois). */
    fun trocarWhatsApp() { aoEscolher = null; _whatsApp.value = lerWhatsApp(); _escolhendoWhatsApp.value = true }

    /** Configurações: volta a "perguntar de novo" (apaga o WhatsApp padrão salvo). */
    fun perguntarDeNovo() { abrirMensagem.definirPreferido(null); _whatsApp.value = lerWhatsApp() }

    /** Relê quais WhatsApp estão instalados e a escolha salva (ao abrir Configurações). */
    fun atualizarWhatsApp() { _whatsApp.value = lerWhatsApp() }

    fun cancelarEscolhaWhatsApp() { aoEscolher = null; _escolhendoWhatsApp.value = false }

    private fun lerWhatsApp() = EstadoWhatsApp(abrirMensagem.instalados(), abrirMensagem.preferido())

    /** Próximo: abre o WhatsApp do seguinte. */
    fun proximo() {
        val f = _fila.value ?: return
        viewModelScope.launch { reportar.protegido(ORIGEM_FILA, FRASE) { seguir(f.avancar()) } }
    }

    /** Pular: descarta o próximo e abre o seguinte a ele. */
    fun pular() {
        val f = _fila.value ?: return
        viewModelScope.launch { reportar.protegido(ORIGEM_FILA, FRASE) { seguir(f.pular()) } }
    }

    fun parar() { _fila.value?.let { gravar(it.parar()) } }

    /** Fecha o resumo e descarta a fila. */
    fun concluir() { gravar(null) }

    private suspend fun seguir(nova: FilaEnvio) {
        if (nova.encerrada) gravar(nova) else abrirAtual(nova)
    }

    /**
     * Abre o cliente atual de [fila]. Cliente apagado no meio do caminho conta como pulado.
     * Devolve o resultado, ou null se a fila acabou sem abrir ninguém.
     */
    private suspend fun abrirAtual(fila: FilaEnvio, persistirFalha: Boolean = true): ResultadoAbertura? {
        var f = fila
        while (!f.encerrada) {
            val cliente = clientes.buscarPorId(f.atualId!!)
            if (cliente == null) {
                f = f.avancar().let { it.copy(pulados = it.pulados + 1) }
                continue
            }
            val r = abrirMensagem.comModelo(cliente, f.corpo, f.imagem)
            if (r == ResultadoAbertura.ABERTO) gravar(f.abrirAtual()) else {
                // Não abriu: se a fila já existia, ela fica no cliente atual para tentar de novo.
                if (persistirFalha) {
                    gravar(f)
                    if (r == ResultadoAbertura.ESCOLHER_WHATSAPP) aoEscolher = { abrirAtual() }
                }
                avisar(r)
            }
            return r
        }
        gravar(f)
        return null
    }

    private fun avisar(r: ResultadoAbertura) {
        if (r == ResultadoAbertura.ESCOLHER_WHATSAPP) { _whatsApp.value = lerWhatsApp(); _escolhendoWhatsApp.value = true }
        _aviso.update {
            when (r) {
                ResultadoAbertura.ABERTO -> it
                ResultadoAbertura.ESCOLHER_WHATSAPP -> it  // não é erro: abre o diálogo de escolha (abaixo)
                ResultadoAbertura.IMAGEM_INDISPONIVEL -> "Não foi possível usar a imagem (ela foi apagada ou não pôde ser copiada). Escolha a imagem de novo."
                ResultadoAbertura.SEM_WHATSAPP -> "O WhatsApp não está instalado neste celular. Instale o WhatsApp ou o WhatsApp Business para enviar mensagens."
                ResultadoAbertura.TEXTO_LONGO -> "A mensagem passa de ${Mensagem.LIMITE} caracteres. Encurte o texto e tente de novo."
                ResultadoAbertura.FALHA -> "Não foi possível abrir o WhatsApp. Confira o celular do cliente (DDD + número) e tente de novo."
            }
        }
    }

    private fun gravar(f: FilaEnvio?) {
        _fila.value = f
        if (f == null) {
            estado.remove<Any>(K_IDS); estado.remove<Any>(K_CORPO); estado.remove<Any>(K_ESTADO); estado.remove<Any>(K_IMAGEM)
        } else {
            estado[K_IDS] = ArrayList(f.clienteIds)
            estado[K_CORPO] = f.corpo
            estado[K_IMAGEM] = f.imagem
            // indice, aberto(0/1), abertos, pulados, parada(0/1)
            estado[K_ESTADO] = intArrayOf(f.indice, if (f.aberto) 1 else 0, f.abertos, f.pulados, if (f.parada) 1 else 0)
        }
    }

    private fun lerFila(): FilaEnvio? {
        val ids = estado.get<ArrayList<String>>(K_IDS) ?: return null
        val corpo = estado.get<String>(K_CORPO) ?: return null
        val e = estado.get<IntArray>(K_ESTADO) ?: return null
        if (e.size < 5) return null
        return FilaEnvio(ids, corpo, indice = e[0], aberto = e[1] == 1, abertos = e[2], pulados = e[3], parada = e[4] == 1, imagem = estado.get<String>(K_IMAGEM))
    }

    private fun origem(imagem: String?) = if (imagem.isNullOrBlank()) ORIGEM_TEXTO else ORIGEM_IMAGEM

    private companion object {
        const val FRASE = "Não foi possível abrir o WhatsApp."
        const val ORIGEM_TEXTO = "Enviar pelo WhatsApp"
        const val ORIGEM_IMAGEM = "Enviar pelo WhatsApp com imagem"
        const val ORIGEM_FILA = "Fila de envio do WhatsApp"
        const val K_IDS = "fila_ids"
        const val K_CORPO = "fila_corpo"
        const val K_ESTADO = "fila_estado"
        const val K_IMAGEM = "fila_imagem"
    }
}
