
package com.f1hub

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Bg = Color(0xFF090A0D)
private val Panel = Color(0xFF191B20)
private val Red = Color(0xFFE10600)
private val Muted = Color(0xFF9A9DA6)
private const val API = "https://api.jolpi.ca/ergast/f1"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { F1HubApp() }
    }
}

private enum class Tab { HOME, CALENDAR, RESULTS, HISTORY, DRIVERS }

private data class Race(
    val round: String,
    val name: String,
    val circuit: String,
    val place: String,
    val date: String
)

private data class Winner(
    val round: String,
    val race: String,
    val date: String,
    val driver: String,
    val team: String
)

private data class Driver(
    val name: String,
    val nationality: String,
    val code: String
)

private suspend fun getJson(path: String): JSONObject =
    withContext(Dispatchers.IO) {
        val connection =
            URL("$API/$path").openConnection() as HttpURLConnection

        try {
            connection.connectTimeout = 12000
            connection.readTimeout = 15000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "F1HUB/0.2.0 Android")

            if (connection.responseCode !in 200..299) {
                error("HTTP ${connection.responseCode}")
            }

            JSONObject(
                connection.inputStream.bufferedReader().use { it.readText() }
            )
        } finally {
            connection.disconnect()
        }
    }

private fun raceArray(json: JSONObject) =
    json.optJSONObject("MRData")
        ?.optJSONObject("RaceTable")
        ?.optJSONArray("Races")

private suspend fun getCalendar(year: Int): List<Race> {
    val array = raceArray(
        getJson("$year/races.json?limit=100")
    ) ?: return emptyList()

    return (0 until array.length()).mapNotNull { i ->
        val race = array.optJSONObject(i) ?: return@mapNotNull null
        val circuit = race.optJSONObject("Circuit") ?: JSONObject()
        val location = circuit.optJSONObject("Location") ?: JSONObject()

        Race(
            race.optString("round"),
            race.optString("raceName"),
            circuit.optString("circuitName"),
            location.optString("locality"),
            race.optString("date")
        )
    }
}

private suspend fun getWinners(year: Int): List<Winner> {
    val array = raceArray(
        getJson("$year/results/1.json?limit=100")
    ) ?: return emptyList()

    return (0 until array.length()).mapNotNull { i ->
        val race = array.optJSONObject(i) ?: return@mapNotNull null
        val result = race.optJSONArray("Results")
            ?.optJSONObject(0) ?: JSONObject()

        val driver = result.optJSONObject("Driver") ?: JSONObject()
        val team = result.optJSONObject("Constructor") ?: JSONObject()

        Winner(
            race.optString("round"),
            race.optString("raceName"),
            race.optString("date"),
            listOf(
                driver.optString("givenName"),
                driver.optString("familyName")
            ).filter { it.isNotBlank() }.joinToString(" "),
            team.optString("name")
        )
    }
}

private suspend fun getDrivers(): List<Driver> {
    val array = getJson("drivers.json?limit=100")
        .optJSONObject("MRData")
        ?.optJSONObject("DriverTable")
        ?.optJSONArray("Drivers") ?: return emptyList()

    return (0 until array.length()).mapNotNull { i ->
        val driver = array.optJSONObject(i)
            ?: return@mapNotNull null

        Driver(
            listOf(
                driver.optString("givenName"),
                driver.optString("familyName")
            ).filter { it.isNotBlank() }.joinToString(" "),
            driver.optString("nationality"),
            driver.optString("code")
        )
    }
}

@Composable
private fun F1HubApp() {
    var tab by remember { mutableStateOf(Tab.HOME) }
    var english by remember { mutableStateOf(false) }
    var year by remember { mutableIntStateOf(2026) }

    val labels = if (english) {
        listOf("Home", "Calendar", "Results", "History", "Drivers")
    } else {
        listOf("Главная", "Календарь", "Результаты", "История", "Пилоты")
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Red,
            background = Bg,
            surface = Panel,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Scaffold(
            containerColor = Bg,
            topBar = {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Bg)
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("F1", color = Red, fontSize = 28.sp,
                            fontWeight = FontWeight.Black)
                        Text(" HUB", color = Color.White, fontSize = 23.sp,
                            fontWeight = FontWeight.Bold)
                        Text("  0.2.0", color = Muted, fontSize = 11.sp)
                    }
                    TextButton(onClick = { english = !english }) {
                        Text(if (english) "EN | RU" else "RU | EN",
                            color = Color.White)
                    }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    val icons = listOf(
                        Icons.Default.Home,
                        Icons.Default.CalendarMonth,
                        Icons.Default.EmojiEvents,
                        Icons.Default.History,
                        Icons.Default.Groups
                    )

                    Tab.entries.forEachIndexed { i, t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = {
                                Icon(icons[i], contentDescription = labels[i])
                            },
                            label = { Text(labels[i], fontSize = 9.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Red,
                                selectedTextColor = Color.White,
                                indicatorColor = Color(0xFF402020),
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize()
            ) {
                when (tab) {
                    Tab.HOME -> Home(english) { tab = Tab.CALENDAR }
                    Tab.CALENDAR -> CalendarScreen(english, year)
                    Tab.RESULTS -> WinnersScreen(english, year) { year = it }
                    Tab.HISTORY -> HistoryScreen(english, year) { year = it }
                    Tab.DRIVERS -> DriversScreen(english)
                }
            }
        }
    }
}

@Composable
private fun Title(title: String, subtitle: String) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold,
            color = Color.White)
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 7.dp)
            .background(Panel, RoundedCornerShape(16.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun Home(en: Boolean, openCalendar: () -> Unit) {
    LazyColumn {
        item {
            Title(
                if (en) "Race control" else "Центр управления",
                if (en) "F1 SEASON ARCHIVE" else "АРХИВ ФОРМУЛЫ-1"
            )
        }
        item {
            Card {
                Text("1950 — 2026", color = Red, fontSize = 30.sp,
                    fontWeight = FontWeight.Black)
                Text(
                    if (en) "Calendar, race winners and driver data from Jolpica F1."
                    else "Календарь, победители гонок и данные пилотов из Jolpica F1.",
                    color = Muted
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = openCalendar,
                    colors = ButtonDefaults.buttonColors(containerColor = Red)
                ) {
                    Text(if (en) "OPEN CALENDAR" else "ОТКРЫТЬ КАЛЕНДАРЬ")
                }
            }
        }
        item {
            Card {
                Text(
                    if (en) "LIVE DATA SOURCE" else "ИСТОЧНИК ДАННЫХ",
                    color = Red,
                    fontWeight = FontWeight.Bold
                )
                Text("Jolpica F1 API", fontSize = 20.sp,
                    fontWeight = FontWeight.Bold)
                Text(
                    if (en) "Historical Formula 1 data"
                    else "Исторические данные Формулы-1",
                    color = Muted
                )
            }
        }
    }
}

@Composable
private fun CalendarScreen(en: Boolean, year: Int) {
    var races by remember(year) { mutableStateOf<List<Race>>(emptyList()) }
    var loading by remember(year) { mutableStateOf(true) }
    var error by remember(year) { mutableStateOf<String?>(null) }

    LaunchedEffect(year) {
        try {
            races = getCalendar(year)
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Network error"
        }
        loading = false
    }

    Column {
        Title(
            if (en) "Race calendar" else "Календарь гонок",
            "$year"
        )

        when {
            loading -> CircularProgressIndicator(color = Red)
            error != null -> Text(
                "${if (en) "Loading error" else "Ошибка загрузки"}: $error",
                color = Color.Red,
                modifier = Modifier.padding(16.dp)
            )
            races.isEmpty() -> Text(
                if (en) "No races found" else "Гонки не найдены",
                color = Muted,
                modifier = Modifier.padding(16.dp)
            )
            else -> LazyColumn {
                items(races.size) { i ->
                    val race = races[i]
                    Card {
                        Text(
                            "${if (en) "ROUND" else "ЭТАП"} ${race.round}",
                            color = Red,
                            fontWeight = FontWeight.Bold
                        )
                        Text(race.name, fontSize = 18.sp,
                            fontWeight = FontWeight.Bold)
                        Text(race.circuit, color = Muted)
                        Text("${race.place} • ${race.date}",
                            color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun WinnersScreen(
    en: Boolean,
    year: Int,
    onYearChange: (Int) -> Unit
) {
    var winners by remember(year) {
        mutableStateOf<List<Winner>>(emptyList())
    }
    var loading by remember(year) { mutableStateOf(true) }
    var error by remember(year) { mutableStateOf<String?>(null) }

    LaunchedEffect(year) {
        try {
            winners = getWinners(year)
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Network error"
        }
        loading = false
    }

    Column {
        Title(
            if (en) "Race winners" else "Победители гонок",
            if (en) "Season $year" else "Сезон $year"
        )

        YearSelector(year, onYearChange)

        when {
            loading -> CircularProgressIndicator(color = Red)
            error != null -> Text(
                "${if (en) "Loading error" else "Ошибка загрузки"}: $error",
                color = Color.Red,
                modifier = Modifier.padding(16.dp)
            )
            else -> LazyColumn {
                items(winners.size) { i ->
                    val winner = winners[i]
                    Card {
                        Text(
                            "${if (en) "ROUND" else "ЭТАП"} ${winner.round}",
                            color = Red
                        )
                        Text(winner.race, fontWeight = FontWeight.Bold,
                            fontSize = 18.sp)
                        Text(winner.driver, color = Color.White)
                        Text(winner.team, color = Muted)
                        Text(winner.date, color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(
    en: Boolean,
    year: Int,
    onYearChange: (Int) -> Unit
) {
    Column {
        Title(
            if (en) "Season history" else "История сезона",
            if (en) "Race winners archive" else "Архив победителей гонок"
        )
        YearSelector(year, onYearChange)
        WinnersScreen(en, year, onYearChange)
    }
}

@Composable
private fun DriversScreen(en: Boolean) {
    var drivers by remember { mutableStateOf<List<Driver>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            drivers = getDrivers()
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Network error"
        }
        loading = false
    }

    Column {
        Title(
            if (en) "Drivers" else "Пилоты",
            if (en) "Formula 1 driver database" else "База пилотов Формулы-1"
        )

        when {
            loading -> CircularProgressIndicator(color = Red)
            error != null -> Text(
                "${if (en) "Loading error" else "Ошибка загрузки"}: $error",
                color = Color.Red,
                modifier = Modifier.padding(16.dp)
            )
            else -> LazyColumn {
                items(drivers.size) { i ->
                    val driver = drivers[i]
                    Card {
                        Text(driver.name, fontSize = 18.sp,
                            fontWeight = FontWeight.Bold)
                        Text(driver.nationality, color = Muted)
                        if (driver.code.isNotBlank()) {
                            Text(driver.code, color = Red)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YearSelector(
    year: Int,
    onYearChange: (Int) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = { if (year > 1950) onYearChange(year - 1) }
        ) {
            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous")
        }

        Text(year.toString(), color = Color.White,
            fontSize = 20.sp, fontWeight = FontWeight.Bold)

        IconButton(
            onClick = { if (year < 2026) onYearChange(year + 1) }
        ) {
            Icon(Icons.Default.ChevronRight, contentDescription = "Next")
        }
    }
}

@Composable
private fun CalendarScreen(en: Boolean, year: Int) {
    var races by remember(year) { mutableStateOf<List<Race>>(emptyList()) }
    var loading by remember(year) { mutableStateOf(true) }
    var error by remember(year) { mutableStateOf<String?>(null) }

    LaunchedEffect(year) {
        try {
            races = getCalendar(year)
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Network error"
        }
        loading = false
    }

    Column {
        Title(
            if (en) "Race calendar" else "Календарь гонок",
            "$year"
        )

        when {
            loading -> CircularProgressIndicator(color = Red)
            error != null -> Text(
                "${if (en) "Loading error" else "Ошибка загрузки"}: $error",
                color = Color.Red,
                modifier = Modifier.padding(16.dp)
            )
            races.isEmpty() -> Text(
                if (en) "No races found" else "Гонки не найдены",
                color = Muted,
                modifier = Modifier.padding(16.dp)
            )
            else -> LazyColumn {
                items(races.size) { i ->
                    val race = races[i]
                    Card {
                        Text(
                            "${if (en) "ROUND" else "ЭТАП"} ${race.round}",
                            color = Red,
                            fontWeight = FontWeight.Bold
                        )
                        Text(race.name, fontSize = 18.sp,
                            fontWeight = FontWeight.Bold)
                        Text(race.circuit, color = Muted)
                        Text("${race.place} • ${race.date}",
                            color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun WinnersScreen(
    en: Boolean,
    year: Int,
    onYearChange: (Int) -> Unit
) {
    var winners by remember(year) {
        mutableStateOf<List<Winner>>(emptyList())
    }
    var loading by remember(year) { mutableStateOf(true) }
    var error by remember(year) { mutableStateOf<String?>(null) }

    LaunchedEffect(year) {
        try {
            winners = getWinners(year)
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Network error"
        }
        loading = false
    }

    Column {
        Title(
            if (en) "Race winners" else "Победители гонок",
            if (en) "Season $year" else "Сезон $year"
        )

        YearSelector(year, onYearChange)

        when {
            loading -> CircularProgressIndicator(color = Red)
            error != null -> Text(
                "${if (en) "Loading error" else "Ошибка загрузки"}: $error",
                color = Color.Red,
                modifier = Modifier.padding(16.dp)
            )
            else -> LazyColumn {
                items(winners.size) { i ->
                    val winner = winners[i]
                    Card {
                        Text(
                            "${if (en) "ROUND" else "ЭТАП"} ${winner.round}",
                            color = Red
                        )
                        Text(winner.race, fontWeight = FontWeight.Bold,
                            fontSize = 18.sp)
                        Text(winner.driver, color = Color.White)
                        Text(winner.team, color = Muted)
                        Text(winner.date, color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(
    en: Boolean,
    year: Int,
    onYearChange: (Int) -> Unit
) {
    Column {
        Title(
            if (en) "Season history" else "История сезона",
            if (en) "Race winners archive" else "Архив победителей гонок"
        )
        YearSelector(year, onYearChange)
        WinnersScreen(en, year, onYearChange)
    }
}

@Composable
private fun DriversScreen(en: Boolean) {
    var drivers by remember { mutableStateOf<List<Driver>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            drivers = getDrivers()
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Network error"
        }
        loading = false
    }

    Column {
        Title(
            if (en) "Drivers" else "Пилоты",
            if (en) "Formula 1 driver database" else "База пилотов Формулы-1"
        )

        when {
            loading -> CircularProgressIndicator(color = Red)
            error != null -> Text(
                "${if (en) "Loading error" else "Ошибка загрузки"}: $error",
                color = Color.Red,
                modifier = Modifier.padding(16.dp)
            )
            else -> LazyColumn {
                items(drivers.size) { i ->
                    val driver = drivers[i]
                    Card {
                        Text(driver.name, fontSize = 18.sp,
                            fontWeight = FontWeight.Bold)
                        Text(driver.nationality, color = Muted)
                        if (driver.code.isNotBlank()) {
                            Text(driver.code, color = Red)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YearSelector(
    year: Int,
    onYearChange: (Int) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = { if (year > 1950) onYearChange(year - 1) }
        ) {
            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous")
        }

        Text(year.toString(), color = Color.White,
            fontSize = 20.sp, fontWeight = FontWeight.Bold)

        IconButton(
            onClick = { if (year < 2026) onYearChange(year + 1) }
        ) {
            Icon(Icons.Default.ChevronRight, contentDescription = "Next")
        }
    }
}
