package io.legado.app.ui.widget.components.privacy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.domain.gateway.PrivateAccessGateway
import io.legado.app.domain.model.PrivateAccessState
import io.legado.app.domain.model.PrivateUnlockTarget
import io.legado.app.help.security.BiometricUnlockLauncher
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppTextField
import io.legado.app.ui.widget.components.alert.AppAlertDialog
import io.legado.app.ui.widget.components.text.AppText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * SPEC-294：标签页切换「无痕」分段前的验证。
 *
 * 只校验并授予 [PrivateUnlockTarget.IncognitoTabs]：验证通过后由「解锁频率」决定
 * 这次授权保持多久；离开标签页时调用方按 EveryTime 撤销。
 * 未设本地密码或总开关关闭时调用方不应打开本弹窗。
 */
@Composable
fun IncognitoTabsVerifyDialog(
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
    gateway: PrivateAccessGateway = koinInject(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var autoLaunched by rememberSaveable { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }

    val title = stringResource(R.string.private_incognito_tabs_verify_title)
    val description = stringResource(R.string.private_incognito_tabs_verify_subtitle)
    val usePassword = stringResource(R.string.private_unlock_use_password)
    val passwordTitle = stringResource(R.string.private_unlock_password_title)
    val passwordErrorText = stringResource(R.string.private_unlock_password_error)

    fun submit(input: String) {
        if (submitting) return
        submitting = true
        scope.launch {
            val ok = runCatching {
                gateway.verifyPassword(input, PrivateUnlockTarget.IncognitoTabs)
            }.getOrDefault(false)
            submitting = false
            if (ok) {
                onVerified()
            } else {
                showPasswordDialog = true
                passwordError = true
            }
        }
    }

    fun launchVerify(current: PrivateAccessState) {
        val activity = context.findFragmentActivity()
        if (activity != null && current.canUseBiometricShortcut) {
            BiometricUnlockLauncher.launch(
                activity = activity,
                title = title,
                subtitle = description,
                negativeButtonText = usePassword,
                onPassword = { submit(it) },
                onFallback = { showPasswordDialog = true },
                onCancel = onDismiss,
                onError = { showPasswordDialog = true },
            )
        } else {
            showPasswordDialog = true
        }
    }

    LaunchedEffect(Unit) {
        if (autoLaunched) return@LaunchedEffect
        autoLaunched = true
        // SPEC-299: 首帧的 collectAsState 还是默认值（指纹不可用），必须等真实状态到达，
        // 否则每次都会直接弹密码框，指纹永远用不上。
        val current = runCatching { gateway.state.first() }.getOrDefault(PrivateAccessState())
        launchVerify(current)
    }

    if (showPasswordDialog) {
        AppAlertDialog(
            show = true,
            onDismissRequest = onDismiss,
            title = passwordTitle,
            content = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    AppText(
                        text = description,
                        color = LegadoTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    AppTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            passwordError = false
                        },
                        label = passwordTitle,
                        backgroundColor = LegadoTheme.colorScheme.surface,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (passwordError) {
                        AppText(
                            text = passwordErrorText,
                            color = LegadoTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmText = stringResource(R.string.ok),
            onConfirm = { submit(password) },
            dismissText = stringResource(R.string.cancel),
            onDismiss = onDismiss,
        )
    }
}
