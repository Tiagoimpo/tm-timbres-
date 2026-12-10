package com.tmtimbres.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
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
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF141A24))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            "TM TIMBRES",
            color = Color(0xFFFFB300),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp
        )
        listOf(
            0 to "Faders",
            3 to "Piano",
            6 to "Pads",
            1 to "DAW",
            2 to "Estudo / IA",
            7 to "Config"
        ).forEach { (i, lbl) ->
            FilterChip(
                selected = currentTab == i,
                onClick = { onSelectTab(i) },
                label = { Text(lbl, fontSize = 11.sp) }
            )
        }
        FilledTonalButton(
            onClick = onSave,
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.height(28.dp)
        ) { Text("Salvar", fontSize = 11.sp) }
        OutlinedButton(
            onClick = onPanic,
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.height(28.dp)
        ) {
            Text(
                "PANIC",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFEF5350)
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
