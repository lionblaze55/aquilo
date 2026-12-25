/*
 * The list of places, where they can be reordered and deleted.
 */
package io.github.lionblaze55.aquilo.ui

import android.annotation.SuppressLint
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.Sky
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.services.text
import io.github.lionblaze55.aquilo.ui.sky.palette
import io.github.lionblaze55.aquilo.ui.sky.skyGradient
import io.github.lionblaze55.aquilo.widget.icon

/**
 * The list of places. Tap one to open it. Touch and hold to edit: then tap to select, drag to
 * reorder, and delete with the button at the bottom.
 */
@Composable
fun LocationsScreen(vm: MainViewModel, onBack: () -> Unit, onOpen: (Int) -> Unit, onAdd: () -> Unit) {
    val places by vm.places.collectAsState()
    val weather by vm.weather.collectAsState()
    val settings by vm.settings.collectAsState()
    val f = remember(settings) { Fmt(settings) }
    val is24h = DateFormat.is24HourFormat(LocalContext.current)
    var editing by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    // While editing this is the new order, which is saved when editing ends.
    val order = remember { mutableStateListOf<Place>() }
    LaunchedEffect(places, editing) { if (!editing) { order.clear(); order.addAll(places) } }

    /** Leaves edit mode and saves the new order. */
    fun stopEditing() { vm.reorder(order.toList()); editing = false; selected.clear() }
    /** Selects or deselects a place. */
    fun toggle(id: String) { if (id in selected) selected.remove(id) else selected.add(id) }
    BackHandler(editing) { stopEditing() }

    Box(Modifier.fillMaxSize()) {
        ListScreen(
            title = when { !editing -> "Manage locations"; selected.isEmpty() -> "Select locations"; else -> "${selected.size} selected" },
            onBack = { if (editing) stopEditing() else onBack() },
            actions = {
                val c = LocalListColors.current
                if (!editing) { IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, "Add location", tint = c.text) }; return@ListScreen }
                val all = selected.size == order.size
                Text(if (all) "Deselect all" else "Select all", color = c.accent, fontSize = 15.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { selected.clear(); if (!all) selected.addAll(order.map { it.id }) }
                        .padding(horizontal = 14.dp, vertical = 8.dp))
            },
        ) {
            item {
                ReorderableColumn(order, editing, canMove = { !it.isCurrent }) { p, dragHandle ->
                    LocationCard(
                        p, weather[p.id], f, is24h, editing, p.id in selected, dragHandle,
                        onClick = { if (editing) toggle(p.id) else onOpen(places.indexOfFirst { it.id == p.id }.coerceAtLeast(0)) },
                        onLongClick = { if (!editing) { editing = true; selected.add(p.id) } },
                    )
                }
                if (!editing) Text(
                    "Touch and hold a location to edit or reorder.", color = LocalListColors.current.subText, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center,
                )
            }
        }
        DeleteBar(visible = editing && selected.isNotEmpty(), Modifier.align(Alignment.BottomCenter)) {
            vm.removePlaces(selected.toSet()); selected.clear(); editing = false
        }
    }
}

/** The bar with the delete button, which slides in while places are selected. */
@Composable
private fun DeleteBar(visible: Boolean, modifier: Modifier, onDelete: () -> Unit) {
    val c = LocalListColors.current
    AnimatedVisibility(visible, modifier, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
        Row(
            Modifier.fillMaxWidth().background(c.background).navigationBarsPadding().height(72.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onDelete).padding(horizontal = 28.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.Delete, null, tint = c.text)
                Text("Delete", color = c.text, fontSize = 13.sp)
            }
        }
    }
}

/** Column whose items can be dragged by their handle to reorder. Item heights are uniform. */
@Composable
private fun ReorderableColumn(
    items: MutableList<Place>,
    editing: Boolean,
    canMove: (Place) -> Boolean,
    itemContent: @Composable (Place, Modifier) -> Unit,
) {
    val spacing = 10.dp
    val itemHeight = 108.dp
    val stepPx = with(LocalDensity.current) { (itemHeight + spacing).toPx() }
    var dragging by remember { mutableStateOf<String?>(null) }
    val dragOffset = remember { mutableFloatStateOf(0f) }
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(spacing)) {
        items.forEach { p ->
            val isDragging = dragging == p.id
            val handle = if (editing && canMove(p)) Modifier.pointerInput(p.id) {
                detectDragGestures(
                    onDragStart = { dragging = p.id; dragOffset.floatValue = 0f },
                    onDragEnd = { dragging = null; dragOffset.floatValue = 0f },
                    onDragCancel = { dragging = null; dragOffset.floatValue = 0f },
                ) { change, amount ->
                    change.consume()
                    dragOffset.floatValue += amount.y
                    val idx = items.indexOfFirst { it.id == p.id }
                    if (dragOffset.floatValue > stepPx / 2 && idx < items.lastIndex) {
                        items.add(idx + 1, items.removeAt(idx)); dragOffset.floatValue -= stepPx
                    } else if (dragOffset.floatValue < -stepPx / 2 && idx > 0 && canMove(items[idx - 1])) {
                        items.add(idx - 1, items.removeAt(idx)); dragOffset.floatValue += stepPx
                    }
                }
            } else Modifier
            Box(
                Modifier.height(itemHeight).zIndex(if (isDragging) 1f else 0f).graphicsLayer {
                    translationY = if (isDragging) dragOffset.floatValue else 0f
                    scaleX = if (isDragging) 1.03f else 1f; scaleY = scaleX
                    shadowElevation = if (isDragging) 16f else 0f
                    shape = CardShape; clip = true
                }
            ) { itemContent(p, handle) }
        }
    }
}

/** One place in the list: its sky colours behind the name, time, conditions and temperature. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LocationCard(
    p: Place, b: WeatherBundle?, f: Fmt, is24h: Boolean, editing: Boolean, checked: Boolean,
    /** Put on the three lines that a place is dragged by. */
    @SuppressLint("ModifierParameter") dragHandle: Modifier,
    onClick: () -> Unit, onLongClick: () -> Unit,
) {
    val sky = b?.let { Conditions.sky(it.current.code) } ?: Sky.PARTLY
    val night = b?.isNightNow ?: false
    val colors = b?.palette()?.gradient ?: skyGradient(sky, night, false)
    Row(
        Modifier.fillMaxSize().clip(CardShape)
            .background(Brush.linearGradient(listOf(colors[0], colors[2]), Offset(0f, 0f), Offset(900f, 500f)))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = if (editing) 12.dp else 22.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (editing) { CheckCircle(checked); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (p.isCurrent) Icon(Icons.Filled.LocationOn, null, tint = Color.White, modifier = Modifier.size(17.dp).padding(end = 2.dp))
                Text(p.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val sub = if (p.isCurrent) "My location" else p.subtitle
            if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (b != null) {
                val local = Summary.timeLabel(b, Clock.nowSec(), is24h)
                Text("$local · ${Conditions.describe(b.current.code, !b.isNightNow)}", color = TextDim, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp), maxLines = 1)
            }
        }
        if (b != null) {
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherIcon(Conditions.icon(b.current.code, !b.isNightNow), Modifier.size(46.dp))
                    Text(f.temp(b.current.temp), color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Light)
                }
                b.todayDaily?.let { Text("${f.temp(it.tMax)} / ${f.temp(it.tMin)}", color = TextDim, fontSize = 13.sp) }
            }
        } else CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        if (editing) DragHandle(dragHandle, movable = !p.isCurrent)
    }
}

/** The circle that shows whether a place is selected. */
@Composable
private fun CheckCircle(checked: Boolean) {
    Box(
        Modifier.size(24.dp).clip(CircleShape)
            .background(if (checked) AccentBlue else Color.Transparent)
            .border(2.dp, if (checked) AccentBlue else Color.White.copy(alpha = 0.8f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (checked) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
}

/** Three lines to drag a place by. The current location always comes first, so it's faded. */
@Composable
private fun DragHandle(modifier: Modifier, movable: Boolean) {
    Box(modifier.size(44.dp).graphicsLayer { alpha = if (movable) 1f else 0.25f }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(20.dp)) {
            for (i in 1..3) drawLine(Color.White, Offset(0f, size.height * 0.25f * i), Offset(size.width, size.height * 0.25f * i),
                2.dp.toPx(), StrokeCap.Round)
        }
    }
}
