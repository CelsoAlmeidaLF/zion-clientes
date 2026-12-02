package com.systekna.zion.clientes

import android.app.Application
import android.os.Build
import com.systekna.zion.clientes.application.ConsultarDiagnostico
import com.systekna.zion.clientes.application.FluxoAtual
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.domain.RegistroErros
import com.systekna.zion.clientes.infrastructure.diagnostico.CapturaDeQuedas
import com.systekna.zion.clientes.infrastructure.diagnostico.RegistroErrosArquivo
import java.io.File
import com.systekna.zion.clientes.application.AbrirMensagem
import com.systekna.zion.clientes.application.BloqueioGatePadrao
import com.systekna.zion.clientes.application.LerEstadoBloqueio
import com.systekna.zion.clientes.application.GerenciarBloqueio
import com.systekna.zion.clientes.infrastructure.seguranca.ApagadorAndroid
import com.systekna.zion.clientes.infrastructure.seguranca.BiometriaAndroid
import com.systekna.zion.clientes.infrastructure.seguranca.RelogioAndroid
import com.systekna.zion.clientes.infrastructure.seguranca.SeladorKeystore
import com.systekna.zion.clientes.infrastructure.seguranca.TentativasPreferencias
import com.systekna.zion.clientes.infrastructure.seguranca.VerificadorPin
import com.systekna.zion.clientes.domain.AbridorLink
import com.systekna.zion.clientes.domain.BloqueioGate
import com.systekna.zion.clientes.domain.BloqueioRepositorio
import com.systekna.zion.clientes.domain.LeitorVersao
import com.systekna.zion.clientes.domain.ServicoPin
import com.systekna.zion.clientes.infrastructure.seguranca.BloqueioPreferencias
import com.systekna.zion.clientes.infrastructure.sistema.LeitorVersaoAndroid
import com.systekna.zion.clientes.infrastructure.sistema.AparelhoAndroid
import com.systekna.zion.clientes.infrastructure.sistema.NavegadorAndroid
import com.systekna.zion.clientes.application.ExcluirCliente
import com.systekna.zion.clientes.application.ExcluirClientes
import com.systekna.zion.clientes.application.ExportarClientes
import com.systekna.zion.clientes.application.ImportarBackupClientes
import com.systekna.zion.clientes.domain.ArquivosExportacao
import com.systekna.zion.clientes.infrastructure.arquivos.ArquivosExportacaoAndroid
import com.systekna.zion.clientes.infrastructure.contacts.AgendaDoCelularAndroid
import com.systekna.zion.clientes.application.ExcluirModelo
import com.systekna.zion.clientes.application.LimparCompartilhar
import com.systekna.zion.clientes.application.ListarModelos
import com.systekna.zion.clientes.application.PrepararImagem
import com.systekna.zion.clientes.domain.ArquivosImagem
import com.systekna.zion.clientes.infrastructure.arquivos.ArquivosImagemAndroid
import com.systekna.zion.clientes.infrastructure.whatsapp.PreferenciaWhatsAppAndroid
import com.systekna.zion.clientes.application.SalvarModelo
import com.systekna.zion.clientes.domain.ModeloRepository
import com.systekna.zion.clientes.infrastructure.db.RoomModeloRepository
import com.systekna.zion.clientes.infrastructure.whatsapp.AbridorWhatsAppAndroid
import com.systekna.zion.clientes.application.ImportarContatos
import com.systekna.zion.clientes.application.ListarClientes
import com.systekna.zion.clientes.application.SalvarCliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.infrastructure.contacts.ContactsContractFonte
import com.systekna.zion.clientes.infrastructure.db.AppDatabase
import com.systekna.zion.clientes.infrastructure.db.RoomClienteRepository

/** Raiz de composição (DI manual): liga as portas aos adaptadores concretos. */
class ZionClientesApp : Application() {
    lateinit var container: Container
        private set

    override fun onCreate() {
        super.onCreate()
        // Primeiro de tudo: se montar o container já falhar, a queda também fica no registro.
        val versao = runCatching { LeitorVersaoAndroid(this).ler() }.getOrNull()
        val registro = RegistroErrosArquivo(File(filesDir, RegistroErrosArquivo.NOME_DIRETORIO))
        val fluxo = FluxoAtual()
        val reportar = ReportarErro(registro, versao?.nome ?: "?", versao?.codigo ?: 0L, fluxo = fluxo)
        CapturaDeQuedas.instalar(reportar)
        container = Container(this, registro, reportar, fluxo)
    }

    class Container(app: Application, val registroErros: RegistroErros, val reportarErro: ReportarErro, val fluxoAtual: FluxoAtual) {
        private val banco = AppDatabase.criar(app)
        val repositorio: ClienteRepository = RoomClienteRepository(banco.clienteDao())
        val modelos: ModeloRepository = RoomModeloRepository(banco.modeloDao())
        val abridorWhatsApp = AbridorWhatsAppAndroid(app, reportarErro)
        val arquivos: ArquivosImagem = ArquivosImagemAndroid(app, reportarErro)
        val listarModelos = ListarModelos(modelos)
        val salvarModelo = SalvarModelo(modelos, arquivos)
        val excluirModelo = ExcluirModelo(modelos, arquivos)
        val prepararImagem = PrepararImagem(arquivos)
        val limparCompartilhar = LimparCompartilhar(arquivos)
        val abrirMensagem = AbrirMensagem(repositorio, abridorWhatsApp, arquivos, PreferenciaWhatsAppAndroid(app))
        private val fonteContatos = ContactsContractFonte(app.contentResolver)
        val listarClientes = ListarClientes(repositorio)
        val salvarCliente = SalvarCliente(repositorio)
        val excluirCliente = ExcluirCliente(repositorio)
        val importarContatos = ImportarContatos(fonteContatos, repositorio)
        val excluirClientes = ExcluirClientes(repositorio)
        val exportarClientes = ExportarClientes(repositorio)
        val importarBackup = ImportarBackupClientes(repositorio)
        val arquivosExportacao: ArquivosExportacao = ArquivosExportacaoAndroid(app)
        /** Cadastro no app de Contatos (sem WRITE_CONTACTS: quem grava é o Contatos). */
        val agenda = AgendaDoCelularAndroid(app, reportarErro)

        // Configurações (0.4.0). Bloqueio por PIN e biometria: tudo fora do Room e de qualquer exportação.
        val bloqueioRepositorio: BloqueioRepositorio = BloqueioPreferencias(app)
        val bloqueioGate: BloqueioGate = BloqueioGatePadrao(bloqueioRepositorio)
        val servicoPin: ServicoPin = VerificadorPin(app, SeladorKeystore())
        val biometria = BiometriaAndroid(app)
        val gerenciarBloqueio = GerenciarBloqueio(
            bloqueioRepositorio, servicoPin, TentativasPreferencias(app), RelogioAndroid(app), bloqueioGate, biometria, ApagadorAndroid(app),
        )
        val lerEstadoBloqueio = LerEstadoBloqueio(bloqueioRepositorio)
        val navegador: AbridorLink = NavegadorAndroid(app)
        val leitorVersao: LeitorVersao = LeitorVersaoAndroid(app)

        // Configurações > Diagnóstico (0.5.1): registro de erros do próprio app, só no aparelho.
        val consultarDiagnostico = ConsultarDiagnostico(registroErros, leitorVersao, AparelhoAndroid(), bloqueioRepositorio)
    }
}
