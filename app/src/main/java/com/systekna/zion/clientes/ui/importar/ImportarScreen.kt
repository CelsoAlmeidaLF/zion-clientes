package com.systekna.zion.clientes.ui.importar

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.ui.componentes.BotaoAcao
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.ConteudoResponsivo
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.componentes.ZionAppBar
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusLg
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

@Composable
fun ImportarScreen(vm: ImportarViewModel, onVoltar: () -> Unit) {
    val estado by vm.estado.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun concedida() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.importar() else {
            // Sem rationale após uma negação = "não perguntar de novo": só pelas configurações.
            val ativ = context.activity()
            val definitivo = ativ == null || !ActivityCompat.shouldShowRequestPermissionRationale(ativ, Manifest.permission.READ_CONTACTS)
            vm.negada(definitivo)
        }
    }
    // Voltando das configurações do sistema já com a permissão liberada, segue sem novo toque.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (estado is ImportarEstado.Negada && concedida()) vm.reiniciar()
    }
    val pedir = { if (concedida()) vm.importar() else launcher.launch(Manifest.permission.READ_CONTACTS) }

    Column(Modifier.fillMaxSize()) {
        ZionAppBar("Importar contatos", "ZION", R.drawable.ic_arrow_left, onNavegar = onVoltar)
        ConteudoResponsivo(Dimens.MaxForm, Modifier.weight(1f)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Dimens.Space5).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space5),
        ) {
            when (val e = estado) {
                ImportarEstado.Explicacao -> Explicacao(pedir)
                is ImportarEstado.Negada -> Negada(e.definitivo, pedir) {
                    // Sem tela de configurações de app (aparelhos restritos): não derruba, o texto já explica o caminho.
                    try {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (_: android.content.ActivityNotFoundException) { }
                }
                ImportarEstado.Importando -> Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Brand)
                    Text("Importando contatos...", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Dimens.Space5))
                }
                is ImportarEstado.Concluido -> Resumo(e, onVoltar, pedir)
                is ImportarEstado.Erro -> {
                    Cartao {
                        Text("Não foi possível importar", style = MaterialTheme.typography.titleLarge, color = DangerText)
                        Text(e.mensagem, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        if (e.tipo.isNotEmpty()) Text("Erro: ${e.tipo}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    BotaoAcao("Tentar novamente", pedir, Modifier.fillMaxWidth())
                }
            }
        }
        }
    }
}

@Composable
private fun Cartao(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Surface0, RadiusLg).border(1.5.dp, BorderCard, RadiusLg).padding(Dimens.Space5),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) { content() }
}

@Composable
private fun Explicacao(pedir: () -> Unit) {
    Cartao {
        ZIcon(R.drawable.ic_shield_check, null, tint = Brand, size = 40.dp)
        Text("Por que pedimos acesso aos contatos?", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Text(
            "Para montar sua base de clientes sem digitar tudo de novo, o app lê a agenda do celular uma vez e copia, para o banco de clientes deste aparelho:",
            style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
        )
        Item("Nome, celular e aniversário (quando o contato tiver).")
        Item("Contatos que já são clientes não são duplicados.")
        Item("Nada sai do aparelho: o app nem tem permissão de internet.")
        Item("Você pode importar de novo quando quiser.")
    }
    BotaoAcao("Permitir e importar", pedir, Modifier.fillMaxWidth())
}

@Composable
private fun Item(texto: String) = Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
    ZIcon(R.drawable.ic_check, null, tint = Brand, size = 20.dp)
    Text(texto, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
}

@Composable
private fun Negada(definitivo: Boolean, pedir: () -> Unit, abrirConfiguracoes: () -> Unit) {
    Cartao {
        Text("Permissão negada", style = MaterialTheme.typography.titleLarge, color = DangerText)
        Text(
            if (definitivo) "Sem acesso aos contatos não dá para importar. Libere em Configurações > Permissões > Contatos e volte aqui. Você ainda pode cadastrar clientes manualmente."
            else "Sem acesso aos contatos não dá para importar. Você pode tentar de novo ou cadastrar clientes manualmente.",
            style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
        )
    }
    if (definitivo) BotaoAcao("Abrir configurações", abrirConfiguracoes, Modifier.fillMaxWidth()) else BotaoAcao("Tentar novamente", pedir, Modifier.fillMaxWidth())
}

@Composable
private fun Resumo(e: ImportarEstado.Concluido, concluir: () -> Unit, reimportar: () -> Unit) {
    val r = e.resumo
    Cartao {
        ZIcon(R.drawable.ic_check, null, tint = Brand, size = 40.dp)
        Text("Importação concluída", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Linha("Importados", r.importados)
        Linha("Já existiam", r.jaExistiam)
        Linha("Sem telefone (ignorados)", r.semTelefone)
    }
    BotaoAcao("Ver clientes", concluir, Modifier.fillMaxWidth())
    BotaoContorno("Importar novamente", reimportar, Modifier.fillMaxWidth())
}

@Composable
private fun Linha(rotulo: String, n: Int) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(rotulo, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    Text(n.toString(), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
}
