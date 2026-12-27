package com.example.duewhatsapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.duewhatsapp.DueCustomer
import com.example.duewhatsapp.data.db.SavedCustomer
import com.example.duewhatsapp.data.model.CustomerRow
import com.example.duewhatsapp.ui.theme.DuesyDimens
import com.example.duewhatsapp.ui.theme.DuesyTheme
import com.example.duewhatsapp.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date

@Composable
internal fun CodeBadge(code: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(DuesyDimens.RadiusSm)) {
        Text(
            text = "Code: $code",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
internal fun SmallPill(
    text: String,
    bg: Color,
    fg: Color,
    icon: ImageVector? = null,
) {
    Surface(color = bg, shape = RoundedCornerShape(DuesyDimens.RadiusSm)) {
        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(text, style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun AmountMini(
    label: String,
    value: Long,
    modifier: Modifier = Modifier,
    color: Color,
) {
    Column(modifier = modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
        Text(
            Formatters.inrPaise(value),
            style = MaterialTheme.typography.titleSmall,
            color = if (value > 0L) color else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DueCustomerCard(
    item: DueCustomer,
    onSend: () -> Unit,
    onDetails: () -> Unit = {},
) {
    val locale = LocalConfiguration.current.locales[0]

    val row = item.row
    val saved = item.saved
    val hasPhone = !saved?.phoneNumber.isNullOrBlank()
    val sentToday = Formatters.isSentToday(saved?.lastSentTimestamp)
    val urgent = row.hasAbove90()
    val colors = DuesyTheme.colors
    val primaryLabel =
        when {
            row.hasAbove90() -> "Above 90 Due"
            row.hasOverdue() -> "Overdue 31+ Due"
            row.notDue0To30Paise > 0L -> "0–30 Due"
            row.dueUnagedPaise > 0L -> "Outstanding (unaged)"
            else -> "Total Outstanding"
        }
    val primaryAmount =
        when {
            row.hasAbove90() -> row.dueAbove90Paise
            row.hasOverdue() -> row.overdue31PlusPaise
            row.notDue0To30Paise > 0L -> row.notDue0To30Paise
            else -> row.totalOutstandingPaise
        }
    val primaryColor =
        when {
            row.hasAbove90() || row.hasOverdue() -> MaterialTheme.colorScheme.error
            row.notDue0To30Paise > 0L -> colors.success
            row.dueUnagedPaise > 0L -> colors.info
            else -> MaterialTheme.colorScheme.primary
        }
    val cardTint =
        when {
            urgent -> MaterialTheme.colorScheme.error
            sentToday -> colors.success
            row.hasOverdue() -> colors.warning
            row.notDue0To30Paise > 0L -> MaterialTheme.colorScheme.primary
            row.dueUnagedPaise > 0L -> colors.info
            else -> MaterialTheme.colorScheme.primary
        }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, cardTint.copy(alpha = 0.28f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    row.customerName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CodeBadge(row.customerNo)
                    if (urgent) {
                        SmallPill(
                            "URGENT 90+",
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    if (sentToday) SmallPill("SENT", colors.successContainer, colors.onSuccessContainer, Icons.Default.CheckCircle)
                    if (!row.hasOverdue() &&
                        row.notDue0To30Paise > 0L
                    ) {
                        SmallPill("0-30 DUE", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    if (row.dueUnagedPaise > 0L) SmallPill("UNAGED", colors.infoContainer, colors.onInfoContainer)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${row.city.ifBlank { "-" }} • ${row.asmName.ifBlank { "-" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sentAt = saved?.lastSentTimestamp
                if (sentAt != null && sentAt > 0L) {
                    Text(
                        if (sentToday) {
                            "Last sent: ${Formatters.timeAgo(
                                sentAt,
                            )}"
                        } else {
                            "Last sent: ${SimpleDateFormat("dd MMM, hh:mm a", locale).format(Date(sentAt))}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sentToday) colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(DuesyDimens.RadiusSm),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                    Text(
                        primaryLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        Formatters.inrPaise(primaryAmount),
                        style = MaterialTheme.typography.titleSmall,
                        color = primaryColor,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AmountMini("0–30", row.notDue0To30Paise, Modifier.weight(1f), colors.success)
                        AmountMini("31+", row.overdue31PlusPaise, Modifier.weight(1f), MaterialTheme.colorScheme.error)
                        AmountMini("Unaged", row.dueUnagedPaise, Modifier.weight(1f), colors.info)
                        AmountMini("Total", row.totalOutstandingPaise, Modifier.weight(1f), MaterialTheme.colorScheme.secondary)
                    }
                    if (row.dueAbove90Paise > 0L) {
                        Text(
                            "Above 90: ${Formatters.inrPaise(row.dueAbove90Paise)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            if (hasPhone) {
                Text(
                    "Mobile: ${Formatters.displayPhone(saved!!.phoneNumber)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onSend,
                    modifier = Modifier.fillMaxWidth().heightIn(min = DuesyDimens.MinTouchTarget),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.success, contentColor = colors.onSuccess),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Send WhatsApp Message", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    androidx.compose.material3.TextButton(
                        onClick = onDetails,
                        modifier = Modifier.heightIn(min = DuesyDimens.MinTouchTarget),
                    ) { Text("Details", style = MaterialTheme.typography.labelLarge) }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(DuesyDimens.RadiusSm),
                ) {
                    Text(
                        "No mobile number saved. Add it in the Customers tab.",
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AllCustomerCard(
    row: CustomerRow,
    saved: SavedCustomer?,
    onPickContact: () -> Unit,
    onManualPhone: () -> Unit,
    onRemove: () -> Unit,
    onCopyPhone: () -> Unit,
    onCall: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]

    var menuOpen by remember { mutableStateOf(false) }
    val hasPhone = !saved?.phoneNumber.isNullOrBlank()
    val colors = DuesyTheme.colors
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    row.customerName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(row.customerNo, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("•", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (hasPhone) {
                        Text(
                            Formatters.displayPhone(saved!!.phoneNumber),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    } else {
                        Text("No number", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                if (row.dueUnagedPaise > 0L) {
                    Text(
                        "Unaged balance: ${Formatters.inrPaise(row.dueUnagedPaise)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.info,
                    )
                }
            }

            if (hasPhone) {
                OutlinedButton(
                    onClick = onPickContact,
                    modifier = Modifier.heightIn(min = DuesyDimens.MinTouchTarget),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                ) { Text("Change", style = MaterialTheme.typography.labelMedium) }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(DuesyDimens.MinTouchTarget)) {
                        Icon(Icons.Default.Menu, contentDescription = "More actions for ${row.customerName}")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Edit number") }, onClick = {
                            menuOpen = false
                            onManualPhone()
                        })
                        DropdownMenuItem(text = { Text("Copy number") }, onClick = {
                            menuOpen = false
                            onCopyPhone()
                        })
                        DropdownMenuItem(text = { Text("Call") }, onClick = {
                            menuOpen = false
                            onCall()
                        })
                        DropdownMenuItem(
                            text = { Text("Remove", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuOpen = false
                                onRemove()
                            },
                        )
                    }
                }
            } else {
                Button(
                    onClick = onPickContact,
                    modifier = Modifier.heightIn(min = DuesyDimens.MinTouchTarget).widthIn(min = DuesyDimens.MinTouchTarget),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                ) { Text("Add", style = MaterialTheme.typography.labelMedium) }
                IconButton(onClick = onManualPhone, modifier = Modifier.size(DuesyDimens.MinTouchTarget)) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Type number for ${row.customerName}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
