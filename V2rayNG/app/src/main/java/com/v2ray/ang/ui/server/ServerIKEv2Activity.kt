package com.v2ray.ang.ui.server

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.ui.compose.FormTextField

/**
 * IKEv2/IPsec server configuration screen.
 * 
 * This screen is for manual single-server configuration.
 * To add multiple IKEv2 servers, use the Subscription feature:
 * 1. Go to "Add Subscription"
 * 2. Enter URL: https://netlixy.ir/ikv.json
 * 3. All IKEv2 servers will be automatically imported
 */
class ServerIKEv2Activity : BaseServerActivity() {

    override val serverConfigType: EConfigType = EConfigType.IKEV2

    @Composable
    override fun EditorContent() {
        val uiState = rememberSaveable(saver = ServerUiState.Saver) {
            ServerUiState.from(
                initialConfig = initialConfig
            )
        }.apply {
            configType = serverConfigType
        }

        ServerEditorScaffold(
            title = "IKEv2/IPsec",
            onSaveClick = { saveServer(uiState) }
        ) {
            Column {
                // Info message about subscriptions
                Text(
                    text = stringResource(R.string.ikev2_subscription_info),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
                
                CommonBasicFields(uiState)
                
                Spacer(modifier = Modifier.height(8.dp))
                
                IKEv2ProtocolFields(uiState)
                
                CommonDialModeField(uiState)
            }
        }
    }

    @Composable
    private fun IKEv2ProtocolFields(state: ServerUiState) {
        FormTextField(
            stringResource(R.string.server_lab_security4),
            state.username,
            { state.username = it }
        )
        FormTextField(
            stringResource(R.string.server_lab_id4),
            state.password,
            { state.password = it }
        )
    }
}
