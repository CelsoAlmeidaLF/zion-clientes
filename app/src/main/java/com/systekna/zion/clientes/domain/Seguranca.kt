package com.systekna.zion.clientes.domain

import kotlinx.coroutines.flow.StateFlow

/**
 * Quanto tempo o app pode ficar em segundo plano antes de pedir o PIN de novo (conta pelo relógio monotônico).
 *
 * Alinhado com a ZION Agenda (1, 5, 15, 30 min e "nunca"). Não há "imediato" nem 30 s de propósito: o envio em fila
 * manda o usuário ao WhatsApp e de volta a cada cliente (e o seletor de fotos também tira o app da tela); com 0 ou
 * 30 s o app trancaria no meio de quase todo envio. Padrão: 1 minuto, o mais curto que ainda deixa um envio caber.
 */
enum class TempoBloqueio(val segundos: Long?, val rotulo: String) {
    APOS_1_MINUTO(60, "1 minuto"),
    APOS_5_MINUTOS(300, "5 minutos"),
    APOS_15_MINUTOS(900, "15 minutos"),
    APOS_30_MINUTOS(1800, "30 minutos"),

    /** Só tranca ao abrir o app do zero (processo novo) ou depois de reiniciar o celular. */
    NUNCA(null, "Só ao abrir o app do zero");

    /** true se [foraMs] (tempo em segundo plano, monotônico) já passou do limite. Tempo negativo = anomalia: tranca. */
    fun venceu(foraMs: Long): Boolean {
        val s = segundos ?: return false
        return foraMs < 0 || foraMs >= s * 1000
    }

    companion object {
        val PADRAO = APOS_1_MINUTO

        /** Nome gravado desconhecido (ou null) volta ao padrão: o mais curto oferecido. */
        fun deNome(nome: String?): TempoBloqueio = entries.firstOrNull { it.name == nome } ?: PADRAO
    }
}

/**
 * Estado do bloqueio do app (PIN e biometria). Padrões no lado seguro para quem ainda não configurou: bloqueio
 * desligado, sem PIN, sem biometria.
 *
 * Invariantes (aplicadas por [normalizado]): o bloqueio só fica ativo se existir PIN, e a biometria só vale com o
 * bloqueio ativo (é um atalho para o PIN, nunca substituto).
 */
data class EstadoBloqueio(
    val ativo: Boolean = false,
    val temPin: Boolean = false,
    val biometriaAtiva: Boolean = false,
    val tempoBloqueio: TempoBloqueio = TempoBloqueio.PADRAO,
    /** true depois que o usuário configurou o PIN pela primeira vez (ou já tinha PIN ativo). */
    val pinConfiguradoInicialmente: Boolean = false,
) {
    /** true no primeiro uso do app (ou após apagar todos os dados): exige configurar o PIN antes de usar. */
    val precisaConfigurarPin: Boolean get() = !pinConfiguradoInicialmente && !temPin

    fun normalizado(): EstadoBloqueio {
        val ativoValido = ativo && temPin
        return copy(
            ativo = ativoValido,
            biometriaAtiva = biometriaAtiva && ativoValido,
            pinConfiguradoInicialmente = pinConfiguradoInicialmente || ativoValido,
        )
    }

    companion object { val DESLIGADO = EstadoBloqueio() }
}

/**
 * Porta de saída: onde o estado do bloqueio é guardado. Fica SEMPRE fora do Room e de qualquer exportação futura
 * (CSV/JSON/XLSX): o PIN e as preferências de segurança nunca saem do aparelho junto com os clientes.
 */
interface BloqueioRepositorio {
    fun ler(): EstadoBloqueio
    fun salvar(estado: EstadoBloqueio)
}

/**
 * Porta de entrada do ciclo de vida: a MainActivity chama [aoIniciar] no onStart e [aoParar] no onStop.
 * O tempo vem de um relógio monotônico (SystemClock.elapsedRealtime), imune a mudança de data e hora no aparelho.
 * Com o PIN ligado o portão nasce trancado (abertura a frio); quem decide destrancar é o [desbloquear].
 */
interface BloqueioGate {
    /** true quando o conteúdo do app deve ficar coberto pela tela de desbloqueio. */
    val bloqueado: StateFlow<Boolean>

    /** true quando o bloqueio está ligado (a UI usa para proteger a janela: FLAG_SECURE). */
    val bloqueioAtivo: StateFlow<Boolean>

    fun aoIniciar(agoraMs: Long)
    fun aoParar(agoraMs: Long)

    /** Chamado depois de um PIN (ou biometria) aceito. */
    fun desbloquear()

    /** Chamado quando as Configurações ligam, desligam ou trocam o PIN: a sessão atual continua aberta. */
    fun reavaliar()
}

/** Porta de saída do verificador do PIN. Nunca devolve o PIN nem o hash. */
interface ServicoPin {
    /** true se o verificador foi gravado. O chamador já validou a [PoliticaPin]. */
    fun definirPin(pin: CharArray): Boolean
    fun verificarPin(pin: CharArray): Boolean
    fun removerPin()

    /** false se não há verificador ou se ele não pode mais ser conferido (chave do Keystore perdida). */
    fun verificadorUtilizavel(): Boolean
}

/** Regras do PIN: 6 dígitos, sem PIN fácil de adivinhar (mesma regra da ZION Agenda). */
object PoliticaPin {
    const val TAMANHO = 6

    enum class Problema(val mensagem: String) {
        TAMANHO("O PIN tem que ter exatamente 6 números."),
        FACIL("Esse PIN é fácil de adivinhar. Evite números repetidos, em sequência (123456) ou repetindo um par ou trio (121212, 123123)."),
    }

    fun validar(pin: CharArray): Problema? {
        if (pin.size != TAMANHO || pin.any { it !in '0'..'9' }) return Problema.TAMANHO
        return if (ehFacil(pin)) Problema.FACIL else null
    }

    private fun ehFacil(p: CharArray): Boolean {
        val d = IntArray(p.size) { p[it] - '0' }
        if (d.all { it == d[0] }) return true
        val passos = (1 until d.size).map { d[it] - d[it - 1] }
        if (passos.all { it == 1 } || passos.all { it == -1 }) return true
        // Par ou trio repetido: 12 12 12 e 123 123.
        for (bloco in intArrayOf(2, 3)) {
            if (d.size % bloco == 0 && d.indices.all { d[it] == d[it % bloco] }) return true
        }
        return false
    }
}

/**
 * Tentativas erradas do PIN. Gravada ANTES de conferir (fechar o app no meio não zera) e só um acerto zera.
 * [esperaMs] é a espera imposta pela última falha; [desdeMs] e [idBoot] dizem quando (relógio monotônico) e em qual
 * boot ela começou.
 */
data class TentativasPin(val falhas: Int = 0, val esperaMs: Long = 0, val desdeMs: Long = 0, val idBoot: Long = 0)

object EsperaPin {
    const val FALHAS_ATE_ESPERA = 5
    const val TETO_MS = 30 * 60_000L

    /** 5ª falha seguida: 30 s; depois 1, 5, 15 e 30 min (teto). Antes da 5ª, sem espera. */
    fun aposFalha(falhas: Int): Long = when {
        falhas < FALHAS_ATE_ESPERA -> 0
        falhas == 5 -> 30_000L
        falhas == 6 -> 60_000L
        falhas == 7 -> 5 * 60_000L
        falhas == 8 -> 15 * 60_000L
        else -> TETO_MS
    }

    /**
     * Se a espera pendente foi gravada em outro boot (ou o relógio andou para trás), devolve a mesma espera reancorada
     * no boot e no instante atuais; senão null. Quem chama grava o resultado UMA vez: depois disso o boot confere e a
     * espera volta a contar normalmente (sem isso ela ficaria inteira para sempre: QA-Z04-01). [desdeMs] é o início
     * da contagem no boot atual: o instante da leitura (padrão) ou 0 (o relógio monotônico conta desde o boot).
     */
    fun reancorar(t: TentativasPin, agoraMs: Long, idBootAgora: Long, desdeMs: Long = agoraMs): TentativasPin? {
        if (t.esperaMs <= 0) return null
        if (t.idBoot == idBootAgora && agoraMs >= t.desdeMs) return null
        return t.copy(esperaMs = t.esperaMs.coerceIn(0, TETO_MS), desdeMs = desdeMs, idBoot = idBootAgora)
    }

    /**
     * Quanto falta de espera. Mesmo boot: espera menos o tempo monotônico decorrido (mudar a data do aparelho não
     * adianta nada). Boot diferente (reinício) ou relógio que andou para trás: não dá para saber quanto passou, então
     * a espera recomeça inteira. Reiniciar o celular nunca encurta a espera. Sempre limitada ao teto de 30 min.
     */
    fun restanteMs(t: TentativasPin, agoraMs: Long, idBootAgora: Long): Long {
        val espera = t.esperaMs.coerceIn(0, TETO_MS)
        if (espera == 0L) return 0
        if (t.idBoot != idBootAgora || agoraMs < t.desdeMs) return espera
        return (espera - (agoraMs - t.desdeMs)).coerceAtLeast(0)
    }
}

/** Porta de saída: tentativas erradas. [salvar] precisa ser síncrono (commit), para sobreviver à morte do processo. */
interface TentativasRepositorio {
    fun ler(): TentativasPin
    fun salvar(t: TentativasPin)
    fun limpar()
}

/** Porta de saída: relógio monotônico e identificador do boot atual (muda a cada reinício do aparelho). */
interface RelogioSeguranca {
    fun agoraMs(): Long
    fun idBoot(): Long
}

/**
 * Porta de saída: sela o hash do PIN com uma chave que não sai do Android Keystore (HMAC-SHA-256). Quem copia o
 * arquivo de preferências leva um valor que não dá para atacar offline sem o aparelho.
 */
interface Selador {
    /** Cria uma chave nova (substitui a anterior). false se o Keystore não puder. */
    fun criarChave(): Boolean
    /** null se a chave não existir ou não puder ser usada. */
    fun selar(dados: ByteArray): ByteArray?
    fun chavePresente(): Boolean
    fun remover()
}

enum class DisponibilidadeBiometria {
    /** Há biometria forte (classe 3) cadastrada e utilizável. */
    DISPONIVEL,
    /** O aparelho tem sensor, mas nenhuma biometria forte cadastrada. */
    NAO_CADASTRADA,
    /** Sem sensor biometria forte: a opção fica escondida. */
    SEM_SENSOR,
    /** Sensor temporariamente indisponível ou aparelho precisa de atualização de segurança. */
    INDISPONIVEL,
}

/** Porta de saída da biometria (o BiometricPrompt em si fica na UI). */
interface Biometria {
    fun disponibilidade(): DisponibilidadeBiometria
    /** Cria a chave do Keystore atrelada à biometria (invalidada se alguém cadastrar outra digital). */
    fun prepararChave(): Boolean
    fun removerChave()
}

/** Porta de saída: apaga TODOS os dados do app neste aparelho (clientes, modelos, imagens, preferências, PIN). */
interface ApagadorDeDados {
    /** false se o sistema recusou (o usuário então limpa os dados pelas Configurações do Android). */
    fun apagarTudo(): Boolean
}
