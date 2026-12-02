package com.systekna.zion.clientes.ui.seguranca

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.domain.PoliticaPin
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.TextSecondary
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * Campo do PIN: teclado numérico (NumberPassword: sem sugestões nem aprendizado de teclado), só dígitos, no máximo 6,
 * oculto por padrão com botão de olho (eye / eye-off, Lucide) de 48 dp. O texto digitado fica só em estado de composição (nunca salvo):
 * o PIN em claro nunca entra no estado salvo da Activity.
 */
@Composable
fun CampoPin(
    valor: String,
    onValor: (String) -> Unit,
    rotulo: String,
    modifier: Modifier = Modifier,
    erro: String? = null,
    enabled: Boolean = true,
    ultimoCampo: Boolean = true,
    onConfirmar: () -> Unit = {},
    focar: Boolean = false,
) {
    var visivel by remember { mutableStateOf(false) }
    val foco = remember { FocusRequester() }
    if (focar) androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    OutlinedTextField(
        value = valor,
        onValueChange = { novo -> onValor(novo.filter { it in '0'..'9' }.take(PoliticaPin.TAMANHO)) },
        label = { Text(rotulo) },
        singleLine = true, enabled = enabled, isError = erro != null,
        supportingText = { Text(erro ?: "${valor.length} de ${PoliticaPin.TAMANHO} números", color = if (erro != null) DangerText else TextSecondary) },
        visualTransformation = if (visivel) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = if (ultimoCampo) ImeAction.Done else ImeAction.Next, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { if (valor.length == PoliticaPin.TAMANHO) onConfirmar() }),
        trailingIcon = {
            IconButton(onClick = { visivel = !visivel }, Modifier.size(Dimens.TouchMin)) {
                ZIcon(if (visivel) R.drawable.ic_eye_off else R.drawable.ic_eye, if (visivel) "Ocultar o PIN" else "Mostrar o PIN", tint = TextSecondary)
            }
        },
        modifier = modifier.fillMaxWidth().heightIn(min = Dimens.Field).focusRequester(foco),
        shape = RadiusMd, textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Brand, unfocusedBorderColor = Brand, focusedLabelColor = Brand, unfocusedLabelColor = TextSecondary,
            cursorColor = Brand, errorBorderColor = DangerText, errorLabelColor = DangerText,
            focusedContainerColor = Surface0, unfocusedContainerColor = Surface0, errorContainerColor = Surface0,
        ),
    )
}
