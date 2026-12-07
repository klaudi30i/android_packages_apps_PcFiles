package org.lineageos.pcfiles.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.lineageos.pcfiles.FilesDialog
import org.lineageos.pcfiles.FilesViewModel
import org.lineageos.pcfiles.R
import org.lineageos.pcfiles.core.FoundServer
import org.lineageos.pcfiles.core.ShareConnection
import org.lineageos.pcfiles.core.ShareProblem
import org.lineageos.pcfiles.core.ShareProtocol

private val PROTOCOL_NAMES: Map<ShareProtocol, Int> = mapOf(
    ShareProtocol.SMB to R.string.share_protocol_smb,
    ShareProtocol.NFS to R.string.share_protocol_nfs,
    ShareProtocol.SFTP to R.string.share_protocol_sftp,
    ShareProtocol.FTP to R.string.share_protocol_ftp,
    ShareProtocol.FTPS to R.string.share_protocol_ftps,
    ShareProtocol.WEBDAV to R.string.share_protocol_webdav,
    ShareProtocol.WEBDAVS to R.string.share_protocol_webdavs,
)

private val FOLDER_LABELS: Map<ShareProtocol, Int> = ShareProtocol.entries.associateWith { R.string.share_folder_other } +
    mapOf(ShareProtocol.SMB to R.string.share_folder_smb, ShareProtocol.NFS to R.string.share_folder_nfs)

private val PROBLEM_TEXTS: Map<ShareProblem, Int> = mapOf(
    ShareProblem.NO_NAME to R.string.share_problem_no_name,
    ShareProblem.NAME_TAKEN to R.string.name_exists,
    ShareProblem.NO_HOST to R.string.share_problem_no_host,
    ShareProblem.BAD_PORT to R.string.share_problem_bad_port,
    ShareProblem.NO_PATH to R.string.share_problem_no_path,
    ShareProblem.NO_USER to R.string.share_problem_no_user,
)

/** What the form holds; turned into a connection when saved. */
private class ShareForm(start: ShareConnection?) {
    var protocol by mutableStateOf(start?.protocol ?: ShareProtocol.SMB)
    var name by mutableStateOf(start?.name.orEmpty())
    var host by mutableStateOf(start?.host.orEmpty())
    var port by mutableStateOf(start?.port?.takeIf { it > 0 }?.toString().orEmpty())
    var path by mutableStateOf(start?.path.orEmpty())
    var user by mutableStateOf(start?.user.orEmpty())
    var password by mutableStateOf("")
    var domain by mutableStateOf(start?.domain.orEmpty())
    var isGuest by mutableStateOf(start?.isGuest ?: false)
    var autoConnect by mutableStateOf(start?.autoConnect ?: false)

    fun toConnection(id: String) = ShareConnection(
        id = id, protocol = protocol, name = name.trim(), host = host.trim(), port = port.trim().toIntOrNull() ?: if (port.isBlank()) 0 else -1,
        path = path.trim(), user = user.trim(), domain = domain.trim(), isGuest = isGuest && protocol.hasLogin, autoConnect = autoConnect,
    )
}

@Composable
fun ShareEditorDialog(vm: FilesViewModel, dialog: FilesDialog.ShareEditor) {
    val existing = dialog.existing
    val id = remember(dialog) { existing?.id ?: vm.newShareId() }
    val form = remember(dialog) { ShareForm(dialog.draft ?: existing) }
    var isChecked by remember { mutableStateOf(false) }
    val connection = form.toConnection(id)
    val problem = vm.checkShare(connection)
    val hasSavedPassword = existing != null && vm.hasShareSecret(existing)
    val isSignedIn = form.protocol.hasLogin && !form.isGuest
    fun save(connectNow: Boolean) {
        isChecked = true
        if (problem != null) return
        val password = form.password.takeIf { it.isNotEmpty() || existing == null || !hasSavedPassword }
        vm.saveShare(connection, password.takeIf { form.protocol.hasLogin }, connectNow)
    }
    DialogFrame(
        icon = Icons.Filled.Dns,
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(if (existing == null) R.string.dialog_share_new else R.string.dialog_share_edit)) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShareProtocol.entries.forEach { protocol ->
                        FilterChip(selected = form.protocol == protocol, onClick = { form.protocol = protocol },
                            label = { Text(stringResource(PROTOCOL_NAMES.getValue(protocol))) })
                    }
                }
                Field(R.string.share_name, form.name) { form.name = it }
                Field(R.string.share_server, form.host) { form.host = it }
                TextButton(onClick = { vm.dialog = FilesDialog.ShareFinder(connection, existing) }) { Text(stringResource(R.string.action_find_servers)) }
                Field(R.string.share_port, form.port, KeyboardType.Number, placeholder = form.protocol.defaultPort.toString()) { form.port = it }
                Field(FOLDER_LABELS.getValue(form.protocol), form.path) { form.path = it }
                if (form.protocol == ShareProtocol.NFS) NfsFolders(vm, form.host) { form.path = it }
                if (form.protocol.hasLogin) {
                    CheckRow(R.string.share_guest, form.isGuest) { form.isGuest = it }
                }
                if (isSignedIn) {
                    Field(R.string.share_user, form.user) { form.user = it }
                    Field(R.string.share_password, form.password, KeyboardType.Password, isSecret = true,
                        hint = stringResource(R.string.share_password_saved).takeIf { hasSavedPassword }) { form.password = it }
                }
                if (isSignedIn && form.protocol.hasDomain) Field(R.string.share_domain, form.domain) { form.domain = it }
                CheckRow(R.string.share_auto, form.autoConnect) { form.autoConnect = it }
                problem?.takeIf { isChecked }?.let { Text(stringResource(PROBLEM_TEXTS.getValue(it)), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.action_cancel)) }
                TextButton(onClick = { save(connectNow = false) }) { Text(stringResource(R.string.action_save)) }
                TextButton(onClick = { save(connectNow = true) }) { Text(stringResource(R.string.action_connect)) }
            }
        },
    )
}

@Composable
private fun Field(
    label: Int,
    value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    isSecret: Boolean = false,
    placeholder: String? = null,
    hint: String? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        placeholder = placeholder?.let { text -> { Text(text) } },
        supportingText = hint?.let { text -> { Text(text) } },
        singleLine = true,
        visualTransformation = if (isSecret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CheckRow(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(stringResource(label))
    }
}

/** NFS: the folders the server offers, asked of it (like showmount); a tap fills the folder field. */
@Composable
private fun NfsFolders(vm: FilesViewModel, host: String, onPick: (String) -> Unit) {
    TextButton(onClick = { vm.findNfsExports(host) }, enabled = host.isNotBlank()) { Text(stringResource(R.string.action_list_exports)) }
    vm.nfsExports.forEach { folder ->
        Text(folder, Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(folder) }.padding(8.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun ShareFinderDialog(vm: FilesViewModel, dialog: FilesDialog.ShareFinder) {
    DisposableEffect(Unit) {
        vm.startFindingServers()
        onDispose { vm.stopFindingServers() }
    }
    DialogFrame(
        icon = Icons.Filled.Dns,
        onDismissRequest = { vm.dialog = FilesDialog.ShareEditor(dialog.existing, dialog.draft) },
        title = { Text(stringResource(R.string.dialog_share_find)) },
        text = {
            if (vm.foundServers.isEmpty()) return@DialogFrame Text(stringResource(R.string.dialog_share_find_empty))
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(vm.foundServers, key = { it.address }) { server -> ServerRow(server) { vm.dialog = FilesDialog.ShareEditor(dialog.existing, pick(dialog.draft, server)) } }
            }
        },
        confirmButton = { TextButton(onClick = { vm.dialog = FilesDialog.ShareEditor(dialog.existing, dialog.draft) }) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** The form with the server's address, the first kind it answered for, and its name when the form had none. */
private fun pick(draft: ShareConnection, server: FoundServer): ShareConnection = draft.copy(
    host = server.address,
    protocol = ShareProtocol.entries.first { it in server.kinds },
    port = 0,
    name = draft.name.ifBlank { server.name },
)

@Composable
private fun ServerRow(server: FoundServer, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(server.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(server.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            server.kinds.joinToString(", ") { it.name },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
