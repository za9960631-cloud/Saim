package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PendingSmsDraft
import com.example.domain.SmsCardStatus

@Composable
fun SmsConfirmationCard(
    draft: PendingSmsDraft,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onOpenInMessages: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = when (draft.status) {
        SmsCardStatus.AWAITING_CONFIRMATION -> MaterialTheme.colorScheme.tertiary
        SmsCardStatus.SENDING -> MaterialTheme.colorScheme.primary
        SmsCardStatus.SENT -> MaterialTheme.colorScheme.secondary
        SmsCardStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
        SmsCardStatus.PERMISSION_DENIED,
        SmsCardStatus.FAILED -> MaterialTheme.colorScheme.error
    }

    val statusText = when (draft.status) {
        SmsCardStatus.AWAITING_CONFIRMATION -> stringResource(R.string.sms_awaiting_label)
        SmsCardStatus.SENDING -> "Sending SMS…"
        SmsCardStatus.SENT -> stringResource(R.string.sms_sent_label)
        SmsCardStatus.CANCELLED -> stringResource(R.string.sms_cancelled_label)
        SmsCardStatus.PERMISSION_DENIED -> stringResource(R.string.sms_denied_label)
        SmsCardStatus.FAILED -> "Couldn't Send"
    }

    val statusIcon = when (draft.status) {
        SmsCardStatus.AWAITING_CONFIRMATION -> Icons.Rounded.Shield
        SmsCardStatus.SENDING -> Icons.Rounded.Sms
        SmsCardStatus.SENT -> Icons.Rounded.CheckCircle
        SmsCardStatus.CANCELLED -> Icons.Rounded.Block
        SmsCardStatus.PERMISSION_DENIED,
        SmsCardStatus.FAILED -> Icons.Rounded.ErrorOutline
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sms_confirmation_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.confirm_send_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (draft.status == SmsCardStatus.SENT) "confirmed=true" else statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "RECIPIENT",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = draft.phoneNumber,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "FULL MESSAGE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Text(
                    text = draft.message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                )
            }

            draft.errorDetail?.takeIf { it.isNotBlank() }?.let { detail ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            when (draft.status) {
                SmsCardStatus.AWAITING_CONFIRMATION -> {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sms_cancel_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(R.string.cancel_button))
                        }
                        Button(
                            onClick = onConfirm,
                            modifier = Modifier
                                .weight(1.35f)
                                .heightIn(min = 48.dp)
                                .testTag("sms_confirm_send_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.confirm_send_button))
                        }
                    }
                }

                SmsCardStatus.SENDING -> {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Sending your message…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                SmsCardStatus.PERMISSION_DENIED,
                SmsCardStatus.FAILED -> {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenInMessages,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sms_open_messages_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.open_in_messages_button))
                        }
                        Button(
                            onClick = onConfirm,
                            modifier = Modifier
                                .weight(0.85f)
                                .heightIn(min = 48.dp)
                                .testTag("sms_retry_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Retry")
                        }
                    }
                }

                SmsCardStatus.SENT,
                SmsCardStatus.CANCELLED -> Unit
            }
        }
    }
}
