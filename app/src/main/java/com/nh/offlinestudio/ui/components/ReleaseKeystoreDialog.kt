package com.nh.offlinestudio.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nh.offlinestudio.runtime.ReleaseKeystoreConfig
import com.nh.offlinestudio.ui.theme.LocalStudioPalette

@Composable
fun ReleaseKeystoreDialog(
    initialConfig: ReleaseKeystoreConfig,
    onPickKeystoreUri: (Uri) -> Unit,
    onSave: (keyAlias: String, storePassword: String, keyPassword: String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val pal = LocalStudioPalette.current

    var keyAlias by remember(initialConfig.keyAlias) { mutableStateOf(initialConfig.keyAlias) }
    var storePassword by remember(initialConfig.storePassword) { mutableStateOf(initialConfig.storePassword) }
    var keyPassword by remember(initialConfig.keyPassword) { mutableStateOf(initialConfig.keyPassword) }
    var showStorePass by remember { mutableStateOf(false) }
    var showKeyPass by remember { mutableStateOf(false) }

    val ksPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickKeystoreUri(uri)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = pal.bgCard,
            border = BorderStroke(1.dp, pal.borderSubtle),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = pal.textPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Release Keystore",
                        color = pal.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Keystore File Selector Pill
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            ksPicker.launch(arrayOf("*/*"))
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = pal.bgSurface,
                    border = BorderStroke(1.dp, if (initialConfig.hasFile) pal.statusGreen else pal.borderSubtle),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = if (initialConfig.hasFile) pal.statusGreen else pal.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (initialConfig.hasFile) {
                                "Keystore: ${initialConfig.fileName}"
                            } else {
                                "Select .jks / .keystore file"
                            },
                            color = pal.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = pal.primaryButtonBg,
                    unfocusedBorderColor = pal.borderSubtle,
                    focusedTextColor = pal.textPrimary,
                    unfocusedTextColor = pal.textPrimary,
                    focusedContainerColor = pal.bgSurface,
                    unfocusedContainerColor = pal.bgSurface,
                )

                Text("Key alias", color = pal.textPrimary, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                Spacer(Modifier.height(5.dp))
                OutlinedTextField(
                    value = keyAlias,
                    onValueChange = { keyAlias = it },
                    placeholder = { Text("e.g. my_release_key", color = pal.textSecondary, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))

                Text("Store password", color = pal.textPrimary, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                Spacer(Modifier.height(5.dp))
                OutlinedTextField(
                    value = storePassword,
                    onValueChange = { storePassword = it },
                    placeholder = { Text("Enter store password", color = pal.textSecondary, fontSize = 13.sp) },
                    singleLine = true,
                    visualTransformation = if (showStorePass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showStorePass = !showStorePass }) {
                            Icon(
                                imageVector = if (showStorePass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = pal.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "Key password (blank = store password)",
                    color = pal.textPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(5.dp))
                OutlinedTextField(
                    value = keyPassword,
                    onValueChange = { keyPassword = it },
                    placeholder = { Text("Optional — defaults to store password", color = pal.textSecondary, fontSize = 13.sp) },
                    singleLine = true,
                    visualTransformation = if (showKeyPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKeyPass = !showKeyPass }) {
                            Icon(
                                imageVector = if (showKeyPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = pal.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = "Release APK isi keystore se 100% offline sign hogi. Keystore app ki private storage me safely save hoti hai.",
                    color = pal.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )

                if (initialConfig.hasFile || initialConfig.keyAlias.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onRemove,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, pal.errorRed.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = pal.errorRed),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Remove Keystore", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, pal.borderSubtle),
                    ) {
                        Text("Cancel", color = pal.textPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { onSave(keyAlias, storePassword, keyPassword) },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = pal.primaryButtonBg,
                            contentColor = pal.primaryButtonFg,
                        ),
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
