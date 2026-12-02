package com.systekna.zion.clientes.ui

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.SystemBarStyle
import androidx.fragment.app.FragmentActivity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import com.systekna.zion.clientes.ui.seguranca.BloqueioViewModel
import com.systekna.zion.clientes.ui.seguranca.TelaConfigurarPinInicial
import com.systekna.zion.clientes.ui.seguranca.TelaDesbloqueio
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.systekna.zion.clientes.ZionClientesApp
import com.systekna.zion.clientes.ui.form.FormScreen
import com.systekna.zion.clientes.ui.form.FormViewModel
import com.systekna.zion.clientes.ui.aniversariantes.AniversariantesScreen
import com.systekna.zion.clientes.ui.aniversariantes.AniversariantesViewModel
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import com.systekna.zion.clientes.ui.envio.FilaScreen
import com.systekna.zion.clientes.ui.modelos.ModelosScreen
import com.systekna.zion.clientes.ui.modelos.ModelosViewModel
import com.systekna.zion.clientes.ui.importar.ImportarScreen
import com.systekna.zion.clientes.ui.importar.ImportarViewModel
import com.systekna.zion.clientes.ui.configuracoes.ConfiguracoesScreen
import com.systekna.zion.clientes.ui.diagnostico.DialogoErro
import com.systekna.zion.clientes.ui.diagnostico.ErrosScreen
import com.systekna.zion.clientes.ui.diagnostico.ErrosViewModel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary
import com.systekna.zion.clientes.ui.lista.ListaScreen
import com.systekna.zion.clientes.ui.lista.ListaViewModel
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.Surface1
import com.systekna.zion.clientes.ui.theme.ZionTheme

class MainActivity : FragmentActivity() {
    private val container get() = (application as ZionClientesApp).container

    // Portão do bloqueio por PIN/biometria. Relógio monotônico de propósito (imune a mudar data e hora).
    override fun onStart() {
        super.onStart()
        container.bloqueioGate.aoIniciar(SystemClock.elapsedRealtime())
    }

    override fun onStop() {
        // Girar a tela recria a Activity e NÃO conta como sair do app.
        if (!isChangingConfigurations) container.bloqueioGate.aoParar(SystemClock.elapsedRealtime())
        super.onStop()
    }

    override fun onDestroy() {
        (application as ZionClientesApp).container.abridorWhatsApp.desvincular(this)
        container.agenda.desvincular(this)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Barra de status na cor da marca (ícones claros); barra de navegação clara (ícones escuros).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Brand.toArgb()),
            navigationBarStyle = SystemBarStyle.light(Surface1.toArgb(), Surface1.toArgb()),
        )
        super.onCreate(savedInstanceState)
        val c = (application as ZionClientesApp).container
        // Ao abrir o app: apaga do cache de compartilhar o que passou de 24 h (as imagens de modelo ficam intactas).
        if (savedInstanceState == null) {
            Thread { runCatching { c.limparCompartilhar() } }.start()
        }
        c.abridorWhatsApp.vincular(this)
        c.agenda.vincular(this)
        // FLAG_SECURE só com o PIN ligado: some do "recentes" e bloqueia captura/gravação. Sem PIN o usuário pode capturar.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                c.bloqueioGate.bloqueioAtivo.collect { ativo ->
                    if (ativo) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }
        setContent {
            ZionTheme {
                Surface(Modifier.fillMaxSize(), color = Surface1) {
                    val nav = rememberNavController()
                    val bloqueioVm = viewModel<BloqueioViewModel>(factory = viewModelFactory { initializer { BloqueioViewModel(c.gerenciarBloqueio, c.bloqueioGate) } })
                    val estadoBloqueio by bloqueioVm.estado.collectAsState()
                    val trancado by bloqueioVm.bloqueado.collectAsState()
                    // Primeiro uso (ou após apagar tudo): exige configurar o PIN pelo teclado do próprio app antes de entrar.
                    // Permanece aberto até concluir também a oferta opcional de impressão digital.
                    var configurandoInicial by remember { mutableStateOf(estadoBloqueio.precisaConfigurarPin) }
                    if (estadoBloqueio.precisaConfigurarPin && !configurandoInicial) configurandoInicial = true
                    // Escopo da Activity: a fila de envio é única e sobrevive a rotação/segundo plano.
                    val envio = viewModel<EnvioViewModel>(factory = viewModelFactory {
                        initializer { EnvioViewModel(createSavedStateHandle(), c.listarModelos, c.repositorio, c.abrirMensagem, c.prepararImagem, c.reportarErro) }
                    })
                    // Primeiro uso ou trancado: o NavHost SAI da composição. Não basta cobrir: os AlertDialog das telas são janelas próprias,
                    // ficam por cima de qualquer overlay e mostrariam (e deixariam usar) dados com o app trancado.
                    // Nada se perde de importante: a pilha do NavController, os ViewModels (inclusive a fila de envio) e o
                    // SavedStateHandle ficam fora desta composição; só estados locais de tela (rolagem, diálogo aberto) recomeçam.
                    when {
                        configurandoInicial -> TelaConfigurarPinInicial(bloqueioVm, this@MainActivity, c.biometria) {
                            configurandoInicial = false
                        }
                        trancado -> TelaDesbloqueio(bloqueioVm, this@MainActivity, c.biometria)
                        else -> NavHost(nav, startDestination = "lista") {
                        composable("lista") {
                            val vm = viewModel<ListaViewModel>(factory = viewModelFactory { initializer { ListaViewModel(c.listarClientes, c.excluirCliente, c.excluirClientes, c.reportarErro) } })
                            ListaScreen(
                                vm, envio,
                                onNovo = { nav.navigate("form") }, onEditar = { nav.navigate("form?id=$it") },
                                onImportar = { nav.navigate("importar") },
                                onAniversariantes = { nav.navigate("aniversariantes") },
                                onFila = { nav.navigate("fila") { launchSingleTop = true } },
                                onConfiguracoes = { nav.navigate("configuracoes") },
                            )
                        }
                        composable(
                            "form?id={id}",
                            arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null }),
                        ) { entry ->
                            val id = entry.arguments?.getString("id")
                            val vm = viewModel<FormViewModel>(factory = viewModelFactory { initializer { FormViewModel(id, c.repositorio, c.salvarCliente, c.excluirCliente, c.agenda, c.reportarErro) } })
                            FormScreen(vm, envio, onConcluir = { nav.popBackStack() }, onVoltar = { nav.popBackStack() })
                        }
                        composable("modelos") {
                            val vm = viewModel<ModelosViewModel>(factory = viewModelFactory { initializer { ModelosViewModel(c.listarModelos, c.salvarModelo, c.excluirModelo, c.prepararImagem, c.reportarErro) } })
                            ModelosScreen(vm, onVoltar = { nav.popBackStack() })
                        }
                        composable("aniversariantes") {
                            val vm = viewModel<AniversariantesViewModel>(factory = viewModelFactory { initializer { AniversariantesViewModel(c.listarClientes, reportar = c.reportarErro) } })
                            AniversariantesScreen(vm, envio, onVoltar = { nav.popBackStack() }, onFilaIniciada = { nav.navigate("fila") { launchSingleTop = true } })
                        }
                        composable("fila") {
                            FilaScreen(envio, onSair = { nav.popBackStack("lista", inclusive = false) })
                        }
                        composable("configuracoes") {
                            ConfiguracoesScreen(
                                versao = c.leitorVersao.ler(), bloqueio = bloqueioVm, activity = this@MainActivity, biometria = c.biometria,
                                navegador = c.navegador, envio = envio,
                                exportarClientes = c.exportarClientes, importarBackup = c.importarBackup, arquivosExportacao = c.arquivosExportacao,
                                reportar = c.reportarErro,
                                onModelos = { nav.navigate("modelos") }, onImportar = { nav.navigate("importar") },
                                onDiagnostico = { nav.navigate("erros") },
                                onVoltar = { nav.popBackStack() },
                            )
                        }
                        composable(
                            "erros?ultimo={ultimo}",
                            arguments = listOf(navArgument("ultimo") { type = NavType.BoolType; defaultValue = false }),
                        ) { entry ->
                            val ultimo = entry.arguments?.getBoolean("ultimo") ?: false
                            val vm = viewModel<ErrosViewModel>(factory = viewModelFactory { initializer { ErrosViewModel(c.consultarDiagnostico, c.reportarErro, abrirUltimo = ultimo) } })
                            ErrosScreen(vm, onVoltar = { nav.popBackStack() })
                        }
                        composable("importar") {
                            val vm = viewModel<ImportarViewModel>(factory = viewModelFactory { initializer { ImportarViewModel(c.importarContatos, c.reportarErro) } })
                            ImportarScreen(vm, onVoltar = { nav.popBackStack() })
                        }
                    }
                    }
                    // Fluxo atual (nome da rota, nunca o id do cliente) para o "onde" do registro de queda.
                    DisposableEffect(nav) {
                        val ouvinte = NavController.OnDestinationChangedListener { _, destino, _ -> c.fluxoAtual.rota(destino.route) }
                        nav.addOnDestinationChangedListener(ouvinte)
                        onDispose { nav.removeOnDestinationChangedListener(ouvinte) }
                    }
                    // "Algo deu errado" e o aviso de queda: MESMA condição do NavHost (destrancado e PIN já configurado).
                    // Trancado ou no primeiro uso, nada disto é composto; o erro fica pendente e aparece depois de destrancar.
                    if (!configurandoInicial && !trancado) {
                        val erroVisivel by c.reportarErro.visivel.collectAsState()
                        erroVisivel?.let { erro ->
                            DialogoErro(
                                erro,
                                onVerDetalhes = { c.reportarErro.dispensar(); nav.navigate("erros?ultimo=true") },
                                onFechar = c.reportarErro::dispensar,
                            )
                        }
                        var avisoQueda by remember { mutableStateOf(c.registroErros.quedaPendente()) }
                        if (avisoQueda) {
                            AlertDialog(
                                onDismissRequest = { c.registroErros.marcarQuedaVista(); avisoQueda = false },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                                containerColor = Surface0,
                                title = { Text("O app fechou", style = androidx.compose.material3.MaterialTheme.typography.titleLarge, color = TextPrimary) },
                                text = { Text("O app fechou da última vez.", style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = TextSecondary) },
                                confirmButton = {
                                    TextButton(onClick = { avisoQueda = false; nav.navigate("erros") }, Modifier.heightIn(min = Dimens.TouchMin)) {
                                        Text("Ver registro de erros", style = androidx.compose.material3.MaterialTheme.typography.labelLarge, color = Action)
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { c.registroErros.marcarQuedaVista(); avisoQueda = false }, Modifier.heightIn(min = Dimens.TouchMin)) {
                                        Text("Agora não", style = androidx.compose.material3.MaterialTheme.typography.labelLarge, color = TextSecondary)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
