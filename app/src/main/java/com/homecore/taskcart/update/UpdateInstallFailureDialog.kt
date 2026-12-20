package com.homecore.taskcart.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun UpdateInstallFailureDialog(
    failure: UpdateInstallFailure,
    onOpenSecurity: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val isSignatureMismatch = failure.reason == UpdateInstallFailureReason.SIGNATURE_MISMATCH

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isSignatureMismatch) {
                    "Assinatura incompatível"
                } else {
                    "Não foi possível concluir a atualização"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isSignatureMismatch) {
                    Text(
                        text = "A versão instalada no aparelho foi assinada com uma chave diferente da atualização ${failure.update.versionName}. Para concluir a atualização, desinstale o TaskCart atual e instale a nova versão.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Text(
                        text = "O Bloqueador automático (Auto Blocker) da Samsung pode estar impedindo a instalação da versão ${failure.update.versionName}.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Vá em Configurações > Segurança e privacidade > Bloqueador automático, desative temporariamente para concluir a atualização e reative em seguida.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!isSignatureMismatch) {
                    Button(
                        onClick = onOpenSecurity,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Abrir Segurança")
                    }
                }
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Tentar novamente")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancelar")
                }
            }
        }
    )
}
