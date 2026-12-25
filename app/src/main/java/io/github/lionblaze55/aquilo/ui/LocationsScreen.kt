/*
 * Manage locations (reorder, delete) and search for new cities.
 */
package io.github.lionblaze55.aquilo.ui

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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

/** The saved places list: tap to open, long-press to select, drag to reorder, delete in edit mode. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LocationsScreen(vm: MainViewModel, onBack: () -> Unit, onOpen: (Int) -> Unit, onAdd: () -> Unit) {
    val places by vm.places.collectAsState()
    val weather by vm.weather.collectAsState()
    val settings by vm.settings.collectAsState()
    val f = remember(settings) { Fmt(settings) }
    var editing by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    val order = remember { mutableStateListOf<Place>() }
    LaunchedEffect(places, editing) { if (!editing) { order.clear(); order.addAll(places) } }
    val is24h = DateFormat.is24HourFormat(LocalContext.current)

    /** Leaves edit mode and saves the new order. */
    fun exitEdit() {
        vm.reorder(order.toList())
        editing = false; selected.clear()
    }
    BackHandler(editing) { exitEdit() }

    Box(Modifier.fillMaxSize()) {
        ListScreen(
            title = if (editing) (if (selected.isEmpty()) "Select locations" else "${selected.size} selected") else "Manage locations",
            onBack = if (editing) ({ exitEdit() }) else onBack,
            actions = {
                if (!editing) {
                    IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, "Add location", tint = LocalListColors.current.text) }
                } else {
                    Text(if (selected.size == order.size) "Deselect all" else "Select all", color = LocalListColors.current.accent, fontSize = 15.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                            if (selected.size == order.size) selected.clear() else { selected.clear(); selected.addAll(order.map { it.id }) }
                        }.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            },
        ) {
            item {
                ReorderableColumn(
                    items = order,
                    editing = editing,
                    canMove = { !it.isCurrent },
                ) { p, dragHandle ->
                    LocationCard(
                        p, weather[p.id], f, is24h, editing, p.id in selected, dragHandle,
                        onClick = {
                            if (editing) { if (p.id in selected) selected.remove(p.id) else selected.add(p.id) }
                            else onOpen(places.indexOfFirst { it.id == p.id }.coerceAtLeast(0))
                        },
                        onLongClick = { if (!editing) { editing = true; selected.add(p.id) } },
                    )
                }
                if (!editing) {
                    Text(
                        "Touch and hold a location to edit or reorder.",
                        color = LocalListColors.current.subText, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center,
                    )
                }
            }
        }
        // Bottom action bar for edit mode
        AnimatedVisibility(
            visible = editing && selected.isNotEmpty(), modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it }, exit = slideOutVertically { it },
        ) {
            Row(
                Modifier.fillMaxWidth().background(LocalListColors.current.background).navigationBarsPadding().height(72.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.clip(RoundedCornerShape(16.dp)).clickable {
                        vm.removePlaces(selected.toSet()); selected.clear(); editing = false
                    }.padding(horizontal = 28.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Filled.Delete, null, tint = LocalListColors.current.text)
                    Text("Delete", color = LocalListColors.current.text, fontSize = 13.sp)
                }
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
    p: Place, b: WeatherBundle?, f: Fmt, is24h: Boolean, editing: Boolean, checked: Boolean, dragHandle: Modifier,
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
        if (editing) {
            Box(
                Modifier.size(24.dp).clip(CircleShape)
                    .background(if (checked) AccentBlue else Color.Transparent)
                    .border(2.dp, if (checked) AccentBlue else Color.White.copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { if (checked) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (p.isCurrent) Icon(Icons.Filled.LocationOn, null, tint = Color.White, modifier = Modifier.size(17.dp).padding(end = 2.dp))
                Text(p.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val sub = if (p.isCurrent) "My location" else p.subtitle
            if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (b != null) {
                val local = Summary.timeLabel(b, Clock.nowSec(), is24h)
                Text("$local · ${Conditions.describe(b.current.code, !b.isNightNow)}", color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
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
        if (editing) {
            Box(dragHandle.size(44.dp).graphicsLayer { alpha = if (p.isCurrent) 0.25f else 1f }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(20.dp)) {
                    for (i in 0..2) {
                        val y = size.height * (0.25f + i * 0.25f)
                        drawLine(Color.White, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
        }
    }
}

// --------------------------------------------------------------------------- Search

/** City search: type to search, or use the current location. */
@Composable
fun SearchScreen(vm: MainViewModel, onBack: () -> Unit, onPicked: (Place) -> Unit, onUseCurrent: () -> Unit) {
    val c = LocalListColors.current
    val q by vm.query.collectAsState()
    val state by vm.search.collectAsState()
    val settings by vm.settings.collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxSize().background(c.background).padding(top = 0.dp)) {
        Spacer(Modifier.statusBarsPadding())
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.query.value = ""; onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = c.text)
            }
            TextField(
                value = q, onValueChange = { vm.query.value = it },
                placeholder = { Text("Search for a city", color = c.subText) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = c.subText) },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = c.card, unfocusedContainerColor = c.card,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.accent,
                ),
                modifier = Modifier.weight(1f).padding(end = 12.dp).focusRequester(focus),
            )
        }
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
            if (!settings.useCurrentLocation) item {
                ListGroup(Modifier.padding(vertical = 6.dp)) {
                    Row(Modifier.fillMaxWidth().clickable(onClick = onUseCurrent).padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.LocationOn, null, tint = c.accent)
                        Text("Use current location", color = c.accent, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
            when (val s = state) {
                SearchState.Idle -> item {
                    Text("Search by city name. Results come from the Open-Meteo geocoding database (GeoNames).",
                        color = c.subText, fontSize = 13.sp, modifier = Modifier.padding(24.dp))
                }
                SearchState.Loading -> item { CircularProgressIndicator(Modifier.padding(24.dp)) }
                is SearchState.Error -> item { Text(s.message, color = c.subText, modifier = Modifier.padding(24.dp)) }
                is SearchState.Results -> {
                    if (s.places.isEmpty()) item { Text("No results found", color = c.subText, modifier = Modifier.padding(24.dp)) }
                    else item {
                        ListGroup(Modifier.padding(vertical = 6.dp)) {
                            s.places.forEachIndexed { i, p ->
                                if (i > 0) GroupDivider()
                                Column(Modifier.fillMaxWidth().clickable { vm.addPlace(p); vm.query.value = ""; onPicked(p) }.padding(horizontal = 20.dp, vertical = 13.dp)) {
                                    Text(highlight(p.name, q, c.accent), color = c.text, fontSize = 17.sp)
                                    if (p.subtitle.isNotBlank()) Text(p.subtitle, color = c.subText, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** [text] with the part matching [query] highlighted. */
private fun highlight(text: String, query: String, color: Color) = buildAnnotatedString {
    val i = text.indexOf(query.trim(), ignoreCase = true)
    if (query.isBlank() || i < 0) { append(text); return@buildAnnotatedString }
    append(text.substring(0, i))
    withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(text.substring(i, i + query.trim().length)) }
    append(text.substring(i + query.trim().length))
}
