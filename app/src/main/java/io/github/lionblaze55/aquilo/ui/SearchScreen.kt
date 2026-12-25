/*
 * Searching for a city to add.
 */
package io.github.lionblaze55.aquilo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.services.text

/** City search: type to search, or use the current location. */
@Composable
fun SearchScreen(vm: MainViewModel, onBack: () -> Unit, onPicked: (Place) -> Unit, onUseCurrent: () -> Unit) {
    val c = LocalListColors.current
    val query by vm.query.collectAsState()
    val state by vm.search.collectAsState()
    val settings by vm.settings.collectAsState()
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.query.value = ""; onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = c.text) }
            SearchField(query, Modifier.weight(1f).padding(end = 12.dp)) { vm.query.value = it }
        }
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
            if (!settings.useCurrentLocation) item { UseCurrentLocation(onUseCurrent) }
            item {
                when (val s = state) {
                    SearchState.Idle -> Message("Search by city name. Results come from the Open-Meteo geocoding database (GeoNames).")
                    SearchState.Loading -> CircularProgressIndicator(Modifier.padding(24.dp))
                    is SearchState.Error -> Message(s.message)
                    is SearchState.Results ->
                        if (s.places.isEmpty()) Message("No results found")
                        else Results(s.places, query) { vm.addPlace(it); vm.query.value = ""; onPicked(it) }
                }
            }
        }
    }
}

/** The text field. It's ready to type in straight away. */
@Composable
private fun SearchField(query: String, modifier: Modifier, onChange: (String) -> Unit) {
    val c = LocalListColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value = query, onValueChange = onChange, singleLine = true, shape = RoundedCornerShape(50),
        placeholder = { Text("Search for a city", color = c.subText) },
        leadingIcon = { Icon(Icons.Filled.Search, null, tint = c.subText) },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = c.card, unfocusedContainerColor = c.card,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.accent,
        ),
        modifier = modifier.focusRequester(focus),
    )
}

/** The button for the phone's own location. */
@Composable
private fun UseCurrentLocation(onClick: () -> Unit) = ListGroup(Modifier.padding(vertical = 6.dp)) {
    val c = LocalListColors.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.LocationOn, null, tint = c.accent)
        Text("Use current location", color = c.accent, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 12.dp))
    }
}

/** The places that were found. */
@Composable
private fun Results(places: List<Place>, query: String, onPick: (Place) -> Unit) = ListGroup(Modifier.padding(vertical = 6.dp)) {
    val c = LocalListColors.current
    places.forEachIndexed { i, p ->
        if (i > 0) GroupDivider()
        Column(Modifier.fillMaxWidth().clickable { onPick(p) }.padding(horizontal = 20.dp, vertical = 13.dp)) {
            Text(highlight(p.name, query, c.accent), color = c.text, fontSize = 17.sp)
            if (p.subtitle.isNotBlank()) Text(p.subtitle, color = c.subText, fontSize = 14.sp)
        }
    }
}

/** A line of small text. */
@Composable
private fun Message(text: String) = Text(text, color = LocalListColors.current.subText, fontSize = 13.sp, modifier = Modifier.padding(24.dp))

/** [text] with the part matching [query] highlighted. */
private fun highlight(text: String, query: String, color: Color) = buildAnnotatedString {
    val i = text.indexOf(query.trim(), ignoreCase = true)
    if (query.isBlank() || i < 0) { append(text); return@buildAnnotatedString }
    append(text.substring(0, i))
    withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(text.substring(i, i + query.trim().length)) }
    append(text.substring(i + query.trim().length))
}
