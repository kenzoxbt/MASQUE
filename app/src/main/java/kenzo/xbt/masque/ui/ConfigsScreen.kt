package kenzo.xbt.masque.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import kenzo.xbt.masque.data.ConfigRepository
import kenzo.xbt.masque.data.ServerConfig
import kenzo.xbt.masque.R

@Composable
fun ConfigsScreen(
    context: Context,
    onBack: () -> Unit,
    onEdit: (String?) -> Unit,
) {
    val configs by ConfigRepository.configs.collectAsState()
    val activeId by ConfigRepository.activeId.collectAsState()
    val tests by TestController.status.collectAsState()
    var pendingDelete by remember { mutableStateOf<ServerConfig?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val listState = rememberLazyListState()

    ScreenFrame(stringResource(R.string.protocol_settings), onBack) {
        Text(
            stringResource(R.string.configs_reorder_hint),
            color = Palette.TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            itemsIndexed(configs, key = { _, config -> config.id }) { _, config ->
                val isDragging = draggingId == config.id
                ConfigRow(
                    context = context,
                    config = config,
                    selected = config.id == activeId,
                    status = tests[config.id],
                    canDelete = configs.size > 1,
                    modifier = Modifier
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffset else 0f
                            shadowElevation = if (isDragging) 12.dp.toPx() else 0f
                        }
                        .pointerInput(config.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingId = config.id
                                    dragOffset = 0f
                                },
                                onDragEnd = {
                                    draggingId = null
                                    dragOffset = 0f
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragOffset = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val activeDragId = draggingId ?: return@detectDragGesturesAfterLongPress
                                    dragOffset += dragAmount.y

                                    val draggedItem = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.key == activeDragId }
                                        ?: return@detectDragGesturesAfterLongPress
                                    val draggedCenter = draggedItem.offset + dragOffset + draggedItem.size / 2
                                    val targetItem = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                        draggedCenter >= it.offset && draggedCenter < it.offset + it.size
                                    } ?: return@detectDragGesturesAfterLongPress
                                    val targetId = targetItem.key as? String
                                        ?: return@detectDragGesturesAfterLongPress

                                    if (targetId != activeDragId) {
                                        ConfigRepository.move(activeDragId, targetId)
                                        dragOffset += draggedItem.offset - targetItem.offset
                                    }
                                },
                            )
                        },
                    onSelect = { ConfigRepository.select(config.id) },
                    onEdit = { onEdit(config.id) },
                    onDelete = { pendingDelete = config },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        PillButton(
            text = stringResource(R.string.add_config),
            onClick = { onEdit(null) },
            filled = true,
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(vertical = 14.dp),
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_config)) },
            text = { Text(stringResource(R.string.delete_config_body, target.remark)) },
            confirmButton = {
                TextButton(onClick = {
                    ConfigRepository.delete(target.id)
                    TestController.forget(target.id)
                    pendingDelete = null
                }) { Text(stringResource(R.string.delete), color = Palette.Coral) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ConfigRow(
    context: Context,
    config: ServerConfig,
    selected: Boolean,
    status: TestStatus?,
    canDelete: Boolean,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    MaterialCard(modifier.fillMaxWidth(), onClick = onSelect) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SelectionDot(selected)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        config.remark,
                        color = Palette.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProtocolTag(config.engine.label)
                        ProtocolTag(config.protocol.tag)
                    }
                }
                Text("↕", color = Palette.TextMuted, fontSize = 20.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(config.summary(), color = Palette.TextMuted, fontSize = 12.sp)
            Text(config.addressLine(), color = Palette.TextMuted, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.edit), onClick = onEdit, color = Palette.TextPrimary)
                if (canDelete) PillButton(stringResource(R.string.delete), onClick = onDelete, color = Palette.Coral)
                Spacer(Modifier.weight(1f))
                TestButton(context, config, status)
            }
        }
    }
}

@Composable
private fun SelectionDot(selected: Boolean) {
    val selectedColor = Palette.Orange
    val unselectedColor = Palette.TextMuted
    Canvas(Modifier.size(22.dp)) {
        val stroke = 2.dp.toPx()
        drawCircle(
            color = if (selected) selectedColor else unselectedColor,
            radius = size.minDimension / 2 - stroke,
            center = Offset(size.width / 2, size.height / 2),
            style = Stroke(stroke),
        )
        if (selected) {
            drawCircle(selectedColor, radius = size.minDimension / 4, center = Offset(size.width / 2, size.height / 2))
        }
    }
}
