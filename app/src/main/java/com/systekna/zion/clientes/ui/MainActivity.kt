package com.systekna.zion.clientes.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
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
import com.systekna.zion.clientes.ui.importar.ImportarScreen
import com.systekna.zion.clientes.ui.importar.ImportarViewModel
import com.systekna.zion.clientes.ui.lista.ListaScreen
import com.systekna.zion.clientes.ui.lista.ListaViewModel
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.Surface1
import com.systekna.zion.clientes.ui.theme.ZionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Barra de status na cor da marca (ícones claros); barra de navegação clara (ícones escuros).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Brand.toArgb()),
            navigationBarStyle = SystemBarStyle.light(Surface1.toArgb(), Surface1.toArgb()),
        )
        super.onCreate(savedInstanceState)
        val c = (application as ZionClientesApp).container
        setContent {
            ZionTheme {
                Surface(Modifier.fillMaxSize(), color = Surface1) {
                    val nav = rememberNavController()
                    NavHost(nav, startDestination = "lista") {
                        composable("lista") {
                            val vm = viewModel<ListaViewModel>(factory = viewModelFactory { initializer { ListaViewModel(c.listarClientes, c.excluirCliente) } })
                            ListaScreen(vm, onNovo = { nav.navigate("form") }, onEditar = { nav.navigate("form?id=$it") }, onImportar = { nav.navigate("importar") })
                        }
                        composable(
                            "form?id={id}",
                            arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null }),
                        ) { entry ->
                            val id = entry.arguments?.getString("id")
                            val vm = viewModel<FormViewModel>(factory = viewModelFactory { initializer { FormViewModel(id, c.repositorio, c.salvarCliente, c.excluirCliente) } })
                            FormScreen(vm, onConcluir = { nav.popBackStack() }, onVoltar = { nav.popBackStack() })
                        }
                        composable("importar") {
                            val vm = viewModel<ImportarViewModel>(factory = viewModelFactory { initializer { ImportarViewModel(c.importarContatos) } })
                            ImportarScreen(vm, onVoltar = { nav.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}
