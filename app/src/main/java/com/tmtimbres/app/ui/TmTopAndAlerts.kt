package com.tmtimbres.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.model.MidiDeviceEntry
import com.tmtimbres.app.network.AppUpdateInfo

@Composable
fun TmTopBar(
    currentTab: Int,
    onSelectTab: (Int) -> Unit,
    onSave: () -> Unit,
    onPanic: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0E131B))
            .border(1.dp, Color(0xFF232C3D), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF241B08))
                .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "TM TIMBRES",
                color = Color(0xFFFFCA28),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                maxLines = 1
            )
        }

        listOf(
            0 to "Faders",
            3 to "Piano",
            6 to "Pads",
            1 to "DAW",
            2 to "Estudo / IA",
            7 to "Config"
        ).forEach { (tabIndex, label) ->
            val selected = currentTab == tabIndex
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) Color(0xFFFFB300) else Color(0xFF171E2B))
                    .border(
                        width = 1.dp,
                        color = if (selected) Color(0xFFFFE082) else Color(0xFF283246),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectTab(tabIndex) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (selected) Color(0xFF0B0F17) else Color(0xFFE2E8F0),
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.width(2.dp))

        Button(
            onClick = onSave,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF1E3A5F),
                contentColor = Color(0xFFE0F2FE)
            ),
            modifier = Modifier.height(32.dp)
        ) {
            Text("Salvar", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }

        OutlinedButton(
            onClick = onPanic,
            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0xFF2B1114),
                contentColor = Color(0xFFFF6B6B)
            ),
            modifier = Modifier.height(32.dp)
        ) {
            Text(
                "PANIC",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TmUpdateBanner(
    update: AppUpdateInfo,
    onUpdateClick: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF28200B))
            .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (update.versionName.isNotBlank()) "${update.title} (${update.versionName})"
                else update.title,
                color = Color(0xFFFFCA28),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (update.notes.isNotBlank()) {
                Text(
                    update.notes,
                    color = Color(0xFFF8FAFC),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Button(
            onClick = { onUpdateClick(update.apkUrl) },
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier.height(28.dp)
        ) { Text("Atualizar", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        TextButton(
            onClick = onDismiss,
            contentPadding = PaddingValues(horizontal = 4.dp),
            modifier = Modifier.height(28.dp)
        ) { Text("Depois", fontSize = 10.sp) }
    }
}

@Composable
fun TmDisconnectBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF3B1518))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            message,
            color = Color(0xFFFFCDD2),
            fontSize = 11.sp,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onDismiss) { Text("OK", fontSize = 10.sp) }
    }
}

@Composable
fun TmPendingMidiDialog(
    device: MidiDeviceEntry,
    onDismiss: () -> Unit,
    onConnect: (MidiDeviceEntry) -> Unit,
    onIgnore: (MidiDeviceEntry) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF10141C),
        title = {
            Text(
                "MIDI DETECTADO",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFFB300)
            )
        },
        text = { Text("Conectar controlador ${device.name}?", fontSize = 12.sp) },
        confirmButton = {
            Button(onClick = { onConnect(device) }) { Text("Conectar") }
        },
        dismissButton = {
            TextButton(onClick = { onIgnore(device) }) { Text("Ignorar") }
        }
    )
}
