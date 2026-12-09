package com.tmtimbres.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/**
 * Representa um item real da estrutura de timbres:
 * - isFolder = true: já vem organizado em pasta ou banco com vários timbres.
 * - isFolder = false: instrumento avulso / direto (não cria pasta artificial).
 */
data class TimbreNodeItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val isFolder: Boolean = false,
    val presetIndex: Int = -1,
    val sfPath: String = "",
    val children: List<TimbreNodeItem> = emptyList()
)

@Composable
fun TimbrePickerDialog(
    slotTitle: String,
    rootItems: List<TimbreNodeItem>,
    selectedPresetIndex: Int,
    selectedSfPath: String,
    onImportSf2: () -> Unit,
    onSelectInstrument: (TimbreNodeItem) -> Unit,
    onDismiss: () -> Unit
) {
    // Pilha de pastas abertas para permitir "Voltar" nível a nível
    val folderStack = remember { mutableStateListOf<TimbreNodeItem>() }
    var lastOpenedFolderId by remember(slotTitle) { mutableStateOf<String?>(null) }

    // Ao abrir o diálogo pela primeira vez no slot, tenta focar na pasta do timbre atual se existir
    remember(slotTitle, rootItems) {
        if (folderStack.isEmpty() && lastOpenedFolderId != null) {
            val found = findFolderById(rootItems, lastOpenedFolderId!!)
            if (found != null) {
                folderStack.add(found)
            }
        }
        true
    }

    val currentFolder = folderStack.lastOrNull()
    val visibleItems = currentFolder?.children ?: rootItems
    val breadcrumbText = if (folderStack.isEmpty()) {
        "$slotTitle · Raiz"
    } else {
        "$slotTitle · " + folderStack.joinToString(" / ") { it.title }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF101622),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFF283449), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Topo limpo: Voltar (quando dentro de pasta), caminho e Fechar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (folderStack.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    folderStack.removeAt(folderStack.lastIndex)
                                    lastOpenedFolderId = folderStack.lastOrNull()?.id
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(
                                    text = "← Voltar",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFB300),
                                    maxLines = 1
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = breadcrumbText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFF8FAFC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onImportSf2,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(
                                text = "+ .sf2",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8),
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF253044)),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(
                                text = "Fechar",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Lista limpa: pastas reais abrem nível; instrumentos soltos tocam e mantêm aberto
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(visibleItems, key = { it.id }) { item ->
                        if (item.isFolder) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF172030))
                                    .border(1.dp, Color(0xFF2B384E), RoundedCornerShape(10.dp))
                                    .clickable {
                                        folderStack.add(item)
                                        lastOpenedFolderId = item.id
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "📁 ${item.title}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFF1F5F9),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.subtitle.isNotBlank()) {
                                        Text(
                                            text = item.subtitle,
                                            fontSize = 10.sp,
                                            color = Color(0xFF94A3B8),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = "›",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFB300)
                                )
                            }
                        } else {
                            val isSelected = (item.presetIndex >= 0 && item.presetIndex == selectedPresetIndex &&
                                (item.sfPath.isBlank() || item.sfPath == selectedSfPath))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) Color(0xFF223047) else Color(0xFF141C2A)
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) Color(0xFFFFB300) else Color(0xFF242F42),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        // Seleciona e dispara o som na hora SEM fechar o diálogo
                                        onSelectInstrument(item)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (isSelected) Color.White else Color(0xFFE2E8F0),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.subtitle.isNotBlank()) {
                                        Text(
                                            text = item.subtitle,
                                            fontSize = 10.sp,
                                            color = if (isSelected) Color(0xFFFFB300) else Color(0xFF94A3B8),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (isSelected) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF4ADE80))
                                        )
                                        Text(
                                            text = "ATIVO",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFFFB300)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun findFolderById(items: List<TimbreNodeItem>, id: String): TimbreNodeItem? {
    for (item in items) {
        if (item.isFolder && item.id == id) return item
        if (item.children.isNotEmpty()) {
            val nested = findFolderById(item.children, id)
            if (nested != null) return nested
        }
    }
    return null
}
