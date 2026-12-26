package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.DeviceContact
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLiquidGlass
import com.example.R
import com.example.ui.i18n.str

@Composable
fun ContactsScreen(
    contacts: List<DeviceContact>,
    hasContactsPermission: Boolean,
    onRefreshContacts: () -> Unit,
    onToggleProtect: (DeviceContact) -> Unit,
    onEnrollVoice: (DeviceContact) -> Unit,
    onDeleteVoiceprint: (DeviceContact) -> Unit,
    onCallContact: (DeviceContact) -> Unit,
    onAddManualContact: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Protected, 2=Enrolled
    var showAddDialog by remember { mutableStateOf(false) }
    var confirmDeleteTarget by remember { mutableStateOf<DeviceContact?>(null) }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onRefreshContacts()
    }

    val filtered = remember(contacts, searchQuery, selectedFilter) {
        contacts.filter { c ->
            val matchesFilter = when (selectedFilter) {
                1 -> c.isProtected
                2 -> c.hasVoiceprint
                else -> true
            }
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                c.displayName.lowercase().contains(q) ||
                c.phoneNumber.contains(q)
            matchesFilter && matchesQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = str(R.string.contacts),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            LiquidGlassPill(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("add_protected_contact_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.PersonAdd,
                        contentDescription = str(R.string.add_contact),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = str(R.string.add),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = glass.subtleText)
            },
            placeholder = {
                Text(
                    text = str(R.string.search_name_or_number),
                    color = glass.subtleText
                )
            },
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = glass.glassHighlightTop.copy(alpha = 0.35f),
                focusedContainerColor = glass.glassFill.copy(alpha = 0.25f),
                unfocusedContainerColor = glass.glassFill.copy(alpha = 0.16f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("contacts_search_input")
        )

        Spacer(Modifier.height(10.dp))

        // Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters = listOf(
                str(R.string.all_contacts_size, contacts.size),
                str(R.string.protected_contacts_count_it_isprotected, contacts.count { it.isProtected }),
                str(R.string.enrolled_contacts_count_it_hasvoiceprint, contacts.count { it.hasVoiceprint })
            )
            filters.forEachIndexed { idx, label ->
                val selected = selectedFilter == idx
                LiquidGlassPill(
                    onClick = { selectedFilter = idx },
                    accentTint = if (selected) Color.White else null,
                    modifier = Modifier.testTag("contacts_filter_$idx")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (selected) MaterialTheme.colorScheme.onSurface else glass.subtleText,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Contacts Permission Prompt Card if not granted
        if (!hasContactsPermission) {
            LiquidGlassCard(
                cornerRadius = 22.dp,
                accentTint = glass.listening,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = str(R.string.access_device_contacts),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = str(R.string.allow_aman_to_read_your_contacts_to_mark_family),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.subtleText
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("grant_contacts_permission_button")
                    ) {
                        Text(str(R.string.allow))
                    }
                }
            }
        }

        // Contacts List
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = glass.listening,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = str(R.string.no_matching_contacts_yet),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = str(R.string.tap_add_above_to_create_a_protected_contact_and),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.subtleText
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.contactKey }) { contact ->
                    ContactGlassCard(
                        contact = contact,
                        onToggleProtect = { onToggleProtect(contact) },
                        onEnrollVoice = { onEnrollVoice(contact) },
                        onDeleteVoiceprint = { confirmDeleteTarget = contact },
                        onCall = { onCallContact(contact) }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddManualContactDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, phone ->
                onAddManualContact(name, phone)
                showAddDialog = false
            }
        )
    }

    confirmDeleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteTarget = null },
            title = { Text(str(R.string.delete_voiceprint)) },
            text = {
                Text(
                    str(R.string.this_will_permanently_delete_the_local_voiceprin, target.displayName)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteVoiceprint(target)
                        confirmDeleteTarget = null
                    }
                ) {
                    Text(str(R.string.delete), color = glass.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteTarget = null }) {
                    Text(str(R.string.cancel_2))
                }
            }
        )
    }
}

@Composable
private fun ContactGlassCard(
    contact: DeviceContact,
    onToggleProtect: () -> Unit,
    onEnrollVoice: () -> Unit,
    onDeleteVoiceprint: () -> Unit,
    onCall: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current
    val accent = when {
        contact.hasVoiceprint -> glass.safe
        contact.isProtected -> glass.listening
        else -> null
    }

    LiquidGlassCard(
        cornerRadius = 24.dp,
        accentTint = accent,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_card_${contact.normalizedPhone}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar monogram
                Surface(
                    shape = CircleShape,
                    color = (accent ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.22f),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = contact.displayName.take(1).uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = accent ?: MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = contact.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (contact.hasVoiceprint) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = str(R.string.voiceprint_enrolled),
                                tint = glass.safe,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = contact.phoneNumber,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = glass.subtleText
                        )
                    }
                }

                IconButton(
                    onClick = onToggleProtect,
                    modifier = Modifier.testTag("toggle_protect_${contact.normalizedPhone}")
                ) {
                    Icon(
                        imageVector = if (contact.isProtected) Icons.Filled.Shield else Icons.Outlined.Shield,
                        contentDescription = str(R.string.toggle_protection),
                        tint = if (contact.isProtected) glass.listening else glass.subtleText
                    )
                }

                IconButton(
                    onClick = onCall,
                    modifier = Modifier.testTag("call_contact_${contact.normalizedPhone}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = str(R.string.call),
                        tint = glass.safe
                    )
                }
            }

            if (contact.isProtected) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (contact.hasVoiceprint && contact.voiceprint != null) {
                        val vp = contact.voiceprint
                        Text(
                            text = str(R.string.enrolled_contact_sampledurationsec_s_f0_vp_f0min, contact.sampleDurationSec, vp.f0MinHz.toInt(), vp.f0MaxHz.toInt()),
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.safe,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            text = str(R.string.protected_enroll_voiceprint),
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.subtleText,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = onEnrollVoice,
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (contact.hasVoiceprint) {
                                    MaterialTheme.colorScheme.surfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                contentColor = if (contact.hasVoiceprint) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                }
                            ),
                            modifier = Modifier.testTag("enroll_voice_${contact.normalizedPhone}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (contact.hasVoiceprint) {
                                    str(R.string.re_record)
                                } else {
                                    str(R.string.enroll_voice)
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }

                        if (contact.hasVoiceprint) {
                            IconButton(
                                onClick = onDeleteVoiceprint,
                                modifier = Modifier.testTag("delete_voiceprint_${contact.normalizedPhone}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = str(R.string.delete_voiceprint_2),
                                    tint = glass.danger
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddManualContactDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    val lang = LocalAppLanguage.current
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.add_protected_contact)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(str(R.string.name_e_g_ahmed_mom)) },
                    singleLine = true,
                    modifier = Modifier.testTag("manual_contact_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(str(R.string.phone_number)) },
                    singleLine = true,
                    modifier = Modifier.testTag("manual_contact_phone_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && phone.isNotBlank(),
                onClick = { onConfirm(name, phone) },
                modifier = Modifier.testTag("confirm_add_contact_button")
            ) {
                Text(str(R.string.save_protect))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(str(R.string.cancel_2))
            }
        }
    )
}
