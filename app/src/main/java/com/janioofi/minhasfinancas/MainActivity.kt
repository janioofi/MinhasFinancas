package com.janioofi.minhasfinancas

import android.os.Bundle
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.janioofi.minhasfinancas.BuildConfig
import com.janioofi.minhasfinancas.data.*
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = FinanceRepository(FinanceDatabase.get(this).dao())
        val viewModel = ViewModelProvider(this, FinanceViewModelFactory(repository))[FinanceViewModel::class.java]
        setContent { AppTheme { FinanceApp(viewModel) } }
    }
}

private val Navy = Color(0xFF183A64)
private val Primary = Color(0xFF1769E0)
private val Background = Color(0xFFF4F7FB)
private val chartColors = listOf(
    Color(0xFF1769E0), Color(0xFF12A594), Color(0xFFF59E0B), Color(0xFFEC4899),
    Color(0xFF8B5CF6), Color(0xFFEF4444), Color(0xFF64748B), Color(0xFF84CC16)
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = lightColorScheme(primary = Primary, secondary = Color(0xFF12A594), background = Background, surface = Color.White, onSurface = Navy), content = content)
}

private data class Destination(val label: String, val icon: ImageVector)
private data class ChartDatum(val label: String, val value: Long, val color: Color)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceApp(viewModel: FinanceViewModel) {
    val context = LocalContext.current
    val appSettings = remember(context) { AppSettings(context.applicationContext) }
    var credentials by remember { mutableStateOf<SavedCredentials?>(null) }
    var loadingCredentials by remember { mutableStateOf(true) }
    var credentialError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(appSettings) {
        try {
            credentials = appSettings.loadCredentials()
        } catch (error: Exception) {
            credentialError = error.localizedMessage ?: "Não foi possível carregar o login salvo."
        } finally {
            loadingCredentials = false
        }
    }

    when {
        loadingCredentials -> Box(
            Modifier.fillMaxSize().background(Background),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator() }
        credentials == null -> LoginScreen(
            viewModel = viewModel,
            appSettings = appSettings,
            initialError = credentialError,
            onLogin = { credentials = it }
        )
        else -> MainFinanceContent(viewModel, credentials!!)
    }
}

@Composable
private fun LoginScreen(
    viewModel: FinanceViewModel,
    appSettings: AppSettings,
    initialError: String?,
    onLogin: (SavedCredentials) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember(initialError) { mutableStateOf(initialError) }
    var connecting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(
        Modifier.fillMaxSize().background(Background).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(shape = RoundedCornerShape(22.dp), color = Color.White) {
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(Icons.Default.AccountBalanceWallet, null, tint = Primary, modifier = Modifier.size(42.dp))
                Text("Entrar", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Informe seu usuário PostgreSQL. O schema usado será o mesmo nome do usuário.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF667085)
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.lowercase(Locale.ROOT) },
                    label = { Text("Usuário") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !connecting
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Senha") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !connecting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                Text(
                    "Após o primeiro acesso, o login é salvo criptografado neste aparelho.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF667085)
                )
                message?.let {
                    Text(it, color = Color(0xFFB42318), style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        val login = username.trim()
                        val enteredPassword = password
                        password = ""
                        message = null
                        if (!login.matches(Regex("[a-z_][a-z0-9_]{0,62}"))) {
                            message = "Usuário inválido. Use letras minúsculas, números e sublinhado."
                            return@Button
                        }
                        if (enteredPassword.isBlank()) {
                            message = "Informe a senha PostgreSQL."
                            return@Button
                        }
                        scope.launch {
                            connecting = true
                            try {
                                val settings = PostgresSettings(username = login, schema = login)
                                viewModel.testDatabaseConnection(settings, enteredPassword)
                                appSettings.saveCredentials(login, enteredPassword)
                                onLogin(SavedCredentials(login, enteredPassword))
                            } catch (error: Exception) {
                                message = "Não foi possível entrar: ${error.localizedMessage ?: "erro de conexão"}"
                            } finally {
                                connecting = false
                            }
                        }
                    },
                    enabled = !connecting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (connecting) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Conectando e carregando dados...")
                    } else {
                        Icon(Icons.Default.Login, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Entrar")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainFinanceContent(viewModel: FinanceViewModel, credentials: SavedCredentials) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableIntStateOf(0) }
    var showingHistory by remember { mutableStateOf(false) }
    var showExpense by remember { mutableStateOf(false) }
    var expenseEdit by remember { mutableStateOf<ExpenseEntity?>(null) }
    var showCategory by remember { mutableStateOf(false) }
    var categoryEdit by remember { mutableStateOf<CategoryEntity?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var syncJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var voiceDraft by remember { mutableStateOf<ParsedVoiceExpense?>(null) }
    var voiceMessage by remember { mutableStateOf<String?>(null) }
    var showAddMenu by remember { mutableStateOf(false) }
    val expenses by viewModel.expenses.collectAsState(initial = emptyList())
    val categories by viewModel.categories.collectAsState(initial = emptyList())
    val creditCards by viewModel.creditCards.collectAsState(initial = emptyList())
    val cardPayments by viewModel.cardPayments.collectAsState(initial = emptyList())
    val startSync by rememberUpdatedState(newValue = {
        if (syncJob?.isActive != true) {
            syncJob = scope.launch {
                syncing = true
                syncMessage = null
                try {
                    val settings = PostgresSettings(
                        username = credentials.username,
                        schema = credentials.username
                    )
                    val summary = viewModel.synchronize(settings, credentials.password)
                    syncMessage = "Sincronizado: ${summary.categories} categorias, ${summary.expenses} gastos, ${summary.creditCards} cartões e ${summary.cardPayments} faturas."
                } catch (error: Exception) {
                    syncMessage = "Falha na sincronização automática: ${error.localizedMessage ?: "erro PostgreSQL"}"
                } finally {
                    syncing = false
                }
            }
        }
    })
    DisposableEffect(lifecycleOwner, credentials.username) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) startSync()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) startSync()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (spoken.isNullOrBlank()) {
                voiceMessage = "Não consegui reconhecer a fala. Tente novamente ou preencha manualmente."
            } else {
                val parsed = VoiceExpenseParser.parse(spoken, categories)
                val selectedCategory = parsed.categoryId
                val amount = parsed.amountCents
                val date = parsed.date
                if (parsed.title.isNotBlank() && selectedCategory != null && amount != null && date != null) {
                    scope.launch {
                        val error = viewModel.addExpense(selectedCategory, parsed.title, "", amount, date)
                        voiceMessage = error ?: "Gasto de ${brl(amount)} adicionado. Você poderá editá-lo pelo histórico."
                    }
                } else {
                    voiceDraft = parsed
                    expenseEdit = null
                    showExpense = true
                }
            }
        }
    }
    fun startVoiceEntry() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Diga o gasto, valor, data e categoria")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            voiceMessage = "Este aparelho não tem um serviço de reconhecimento de voz disponível."
        }
    }
    val destinations = listOf(
        Destination("Início", Icons.Default.Home),
        Destination("Categorias", Icons.Default.Category),
        Destination("Cartões", Icons.Default.CreditCard),
        Destination("Relatórios", Icons.Default.BarChart),
        Destination("Ajustes", Icons.Default.Settings)
    )

    Scaffold(
        containerColor = Background,
        topBar = { TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy, titleContentColor = Color.White), title = { Text(if (showingHistory) "Todos os gastos" else destinations[selected].label, fontWeight = FontWeight.Bold) }, navigationIcon = { if (showingHistory) IconButton(onClick = { showingHistory = false }) { Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White) } }) },
        floatingActionButton = {
            if (!showingHistory && (selected == 0 || selected == 1)) {
                Box {
                    FloatingActionButton(onClick = {
                        if (selected == 0) showAddMenu = true
                        else { categoryEdit = null; showCategory = true }
                    }, containerColor = Primary) { Icon(Icons.Default.Add, null, tint = Color.White) }
                    DropdownMenu(expanded = showAddMenu, onDismissRequest = { showAddMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Adicionar gasto") },
                            leadingIcon = { Icon(Icons.Default.Add, null) },
                            onClick = {
                                showAddMenu = false
                                voiceDraft = null
                                expenseEdit = null
                                showExpense = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Adicionar com IA • voz") },
                            leadingIcon = { Icon(Icons.Default.AutoAwesome, null) },
                            onClick = { showAddMenu = false; startVoiceEntry() }
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (!showingHistory) NavigationBar(containerColor = Color.White) {
                destinations.forEachIndexed { index, item -> NavigationBarItem(selected == index, { selected = index }, { Icon(item.icon, null) }, label = { Text(item.label) }) }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (showingHistory) {
                HistoryScreen(expenses, categories, viewModel) { expenseEdit = it; showExpense = true }
            } else when (selected) {
                0 -> Dashboard(expenses, categories, viewModel, { expenseEdit = null; showExpense = true }, { expenseEdit = it; showExpense = true }, { showingHistory = true })
                1 -> CategoriesScreen(categories, expenses, viewModel, { categoryEdit = null; showCategory = true }, { categoryEdit = it; showCategory = true })
                2 -> CreditCardsScreen(creditCards, cardPayments, viewModel)
                3 -> ReportsScreen(expenses, categories)
                4 -> SettingsScreen(viewModel, credentials, syncing, syncMessage, startSync)
            }
        }
    }

    if (showExpense) ExpenseDialog(categories, expenseEdit, viewModel, { showExpense = false; voiceDraft = null }, { showCategory = true }, voiceDraft)
    if (showCategory) CategoryDialog(categoryEdit, categories, viewModel) { showCategory = false }
    voiceMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { voiceMessage = null },
            title = { Text(if (message.startsWith("Gasto de")) "Gasto adicionado" else "Lançamento por voz") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { voiceMessage = null }) { Text("OK") } }
        )
    }
}

fun brl(cents: Long): String = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(BigDecimal.valueOf(cents, 2))
fun categoryColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF94A3B8))

private fun categoryIcon(key: String): ImageVector = when (key) {
    "restaurant" -> Icons.Default.Restaurant
    "groceries" -> Icons.Default.LocalGroceryStore
    "fast_food" -> Icons.Default.Fastfood
    "coffee" -> Icons.Default.Coffee
    "shopping" -> Icons.Default.ShoppingCart
    "transport" -> Icons.Default.DirectionsCar
    "bus" -> Icons.Default.DirectionsBus
    "fuel" -> Icons.Default.LocalGasStation
    "travel" -> Icons.Default.Flight
    "motorcycle" -> Icons.Default.TwoWheeler
    "home" -> Icons.Default.Home
    "utilities" -> Icons.Default.ElectricalServices
    "repair" -> Icons.Default.Build
    "health" -> Icons.Default.MedicalServices
    "fitness" -> Icons.Default.FitnessCenter
    "pets" -> Icons.Default.Pets
    "leisure" -> Icons.Default.SportsEsports
    "movies" -> Icons.Default.Movie
    "music" -> Icons.Default.MusicNote
    "education" -> Icons.Default.School
    "books" -> Icons.Default.MenuBook
    "phone" -> Icons.Default.PhoneAndroid
    "internet" -> Icons.Default.Wifi
    "work" -> Icons.Default.Work
    "family" -> Icons.Default.ChildCare
    "clothing" -> Icons.Default.Checkroom
    "savings" -> Icons.Default.Savings
    else -> Icons.Default.Category
}

internal fun amountToCents(value: String): Long? {
    val normalized = value.trim().replace("R$", "", ignoreCase = true).replace(" ", "")
        .let { if (it.contains(',')) it.replace(".", "").replace(',', '.') else it }
    if (normalized.isBlank()) return null
    return runCatching {
        BigDecimal(normalized).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
    }.getOrNull()
}

internal fun sanitizeMoneyInput(value: String): String {
    val result = StringBuilder()
    var separatorSeen = false
    var fractionDigits = 0
    value.forEach { char ->
        when {
            char.isDigit() && (!separatorSeen || fractionDigits < 2) -> {
                result.append(char)
                if (separatorSeen) fractionDigits++
            }
            (char == '.' || char == ',') && !separatorSeen -> {
                if (result.isEmpty()) result.append('0')
                result.append(',')
                separatorSeen = true
            }
        }
    }
    return result.toString()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerField(value: String, label: String, onDateSelected: (String) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val selectedDateMillis = value.takeIf { it.isNotBlank() }
        ?.let { runCatching { LocalDate.parse(it).toEpochDay() * 86_400_000L }.getOrNull() }
    val pickerState = key(value) { rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis) }
    OutlinedTextField(
        value = value.takeIf { it.isNotBlank() }
            ?.let { runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(it) }
            .orEmpty(),
        onValueChange = {},
        label = { Text(label) },
        placeholder = { Text("Selecionar data") },
        readOnly = true,
        trailingIcon = {
            IconButton(onClick = { showPicker = true }) {
                Icon(Icons.Default.CalendarMonth, contentDescription = "Selecionar data")
            }
        },
        modifier = Modifier.fillMaxWidth()
            .clickable { showPicker = true },
        singleLine = true
    )
    if (showPicker) {
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onDateSelected(LocalDate.ofEpochDay(millis / 86_400_000L).toString())
                    }
                    showPicker = false
                }) { Text("Confirmar") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancelar") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
fun Dashboard(expenses: List<ExpenseEntity>, categories: List<CategoryEntity>, viewModel: FinanceViewModel, onAdd: () -> Unit, onEdit: (ExpenseEntity) -> Unit, onAllExpenses: () -> Unit) {
    var dashboardChart by remember { mutableStateOf("Categoria") }
    var dashboardChartType by remember { mutableStateOf("Rosca") }
    val month = YearMonth.now()
    val monthExpenses = expenses.filter { it.expenseDate.take(7) == month.toString() }
    val total = monthExpenses.sumOf { it.amountCents }
    val previous = month.minusMonths(1)
    val previousTotal = expenses.filter { it.expenseDate.take(7) == previous.toString() }.sumOf { it.amountCents }
    val variation = if (previousTotal == 0L) null else (total - previousTotal).toFloat() / previousTotal * 100

    LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = Color.White) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${month.month.getDisplayName(TextStyle.FULL, Locale("pt", "BR")).replaceFirstChar { it.uppercase() }} ${month.year}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f)); Surface(color = Color(0xFFEAF2FF), shape = RoundedCornerShape(12.dp)) { Text("Este mês", Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium, color = Primary) }
                    }
                    Spacer(Modifier.height(16.dp)); Text("Total de gastos", color = Color(0xFF667085))
                    Text(brl(total), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Navy)
                    variation?.let { Text(if (it >= 0) "▲ ${String.format(Locale.US, "%.1f", it)}% em relação ao mês anterior" else "▼ ${String.format(Locale.US, "%.1f", -it)}% em relação ao mês anterior", style = MaterialTheme.typography.bodySmall, color = if (it > 0) Color(0xFFC2410C) else Color(0xFF15803D)) }
                }
            }
        }
        item { SectionTitle("Gráficos de gastos") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Agrupar por", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Categoria", "Forma de pagamento", "Dia do mês").forEach { option ->
                        item { FilterChip(selected = dashboardChart == option, onClick = { dashboardChart = option }, label = { Text(option) }) }
                    }
                }
                Text("Tipo de gráfico", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Rosca", "Pizza", "Barras", "Linha", "Área", "Pareto").forEach { option ->
                        item { FilterChip(selected = dashboardChartType == option, onClick = { dashboardChartType = option }, label = { Text(option) }) }
                    }
                }
            }
        }
        item {
            if (monthExpenses.isEmpty()) {
                EmptyState("Ainda não há gastos", "Adicione seu primeiro lançamento usando o botão +.", Icons.Default.ReceiptLong)
            } else {
                val data = when (dashboardChart) {
                    "Forma de pagamento" -> monthExpenses.groupBy { it.paymentMethod }.mapValues { it.value.sumOf { expense -> expense.amountCents } }
                        .entries.sortedByDescending { it.value }.mapIndexed { index, entry -> ChartDatum(ExpensePaymentMethod.label(entry.key), entry.value, chartColors[index % chartColors.size]) }
                    "Dia do mês" -> monthExpenses.groupBy { it.expenseDate.takeLast(2) }.mapValues { it.value.sumOf { expense -> expense.amountCents } }
                        .entries.sortedBy { it.key }.mapIndexed { index, entry -> ChartDatum(entry.key, entry.value, chartColors[index % chartColors.size]) }
                    else -> monthExpenses.groupBy { it.categoryId }.mapValues { it.value.sumOf { expense -> expense.amountCents } }
                        .entries.sortedByDescending { it.value }.mapIndexed { index, entry ->
                            val category = categories.firstOrNull { it.id == entry.key }
                            ChartDatum(category?.name ?: "Sem categoria", entry.value, category?.let { categoryColor(it.colorHex) } ?: chartColors[index % chartColors.size])
                        }
                }
                ExpenseChart(chartType = dashboardChartType, data = data)
            }
        }
        item { BudgetSection(expenses, categories, viewModel) }
        item { RecurringExpensesSection(categories, viewModel) }
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("Últimos gastos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); TextButton(onClick = onAllExpenses) { Text("Ver todos →") } } }
        val recent = monthExpenses.take(8)
        if (recent.isEmpty()) item { EmptyState("Nenhum lançamento", "Os gastos deste mês aparecerão aqui.", Icons.Default.AddCard) }
        else items(recent) { expense -> ExpenseRow(expense, categories, viewModel) { onEdit(expense) } }
    }
}

@Composable
private fun ExpenseChart(chartType: String, data: List<ChartDatum>) {
    if (data.isEmpty()) {
        EmptyState("Sem dados", "Não há valores para exibir neste gráfico.", Icons.Default.BarChart)
        return
    }
    val entries = data.sortedByDescending { it.value }.take(10)
    val total = entries.sumOf { it.value }.coerceAtLeast(1L)

    Surface(shape = RoundedCornerShape(18.dp), color = Color.White) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (chartType) {
                "Pizza", "Rosca" -> {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(150.dp).padding(8.dp)) {
                            var start = -90f
                            entries.forEach { entry ->
                                val sweep = entry.value.toFloat() / total * 360f
                                drawArc(entry.color, start, sweep, true,
                                    style = if (chartType == "Rosca") Stroke(38.dp.toPx(), cap = StrokeCap.Butt) else Stroke(0f)
                                )
                                start += sweep
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            entries.forEach { entry ->
                                val percent = entry.value.toFloat() / total * 100f
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(entry.color))
                                    Spacer(Modifier.width(7.dp))
                                    Text(entry.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                    Text("${String.format(Locale.US, "%.1f", percent)}%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                "Barras", "Pareto" -> {
                    val maxValue = entries.maxOf { it.value }.coerceAtLeast(1L)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        var cumulative = 0f
                        entries.forEach { entry ->
                            val fraction = entry.value.toFloat() / maxValue
                            val percent = entry.value.toFloat() / total * 100f
                            cumulative += percent
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth()) {
                                    Text(entry.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text("${brl(entry.value)} • ${String.format(Locale.US, "%.1f", percent)}%", style = MaterialTheme.typography.bodySmall)
                                }
                                Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color(0xFFE8EEF7))) {
                                    Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape).background(entry.color))
                                }
                                if (chartType == "Pareto") Text("Acumulado: ${String.format(Locale.US, "%.1f", cumulative)}%", style = MaterialTheme.typography.labelSmall, color = Color(0xFF667085))
                            }
                        }
                    }
                }
                "Linha", "Área" -> {
                    val points = entries
                    val maxValue = (points.maxOfOrNull { it.value } ?: 1L).coerceAtLeast(1L)
                    Canvas(Modifier.fillMaxWidth().height(190.dp).padding(horizontal = 8.dp, vertical = 12.dp)) {
                        if (points.isEmpty()) return@Canvas
                        val left = 0f
                        val top = 8f
                        val bottom = size.height - 22f
                        val width = size.width
                        val stepX = if (points.size > 1) width / (points.size - 1) else width
                        val offsets = points.mapIndexed { index, datum ->
                            Offset(left + index * stepX, bottom - datum.value.toFloat() / maxValue * (bottom - top))
                        }
                        for (index in 1 until points.size) {
                            drawLine(Color(0xFFE2E8F0), offsets[index - 1].copy(y = bottom), offsets[index].copy(y = bottom), strokeWidth = 1.dp.toPx())
                        }
                        if (chartType == "Área") {
                            val path = Path().apply {
                                moveTo(offsets.first().x, bottom)
                                offsets.forEach { lineTo(it.x, it.y) }
                                lineTo(offsets.last().x, bottom)
                                close()
                            }
                            drawPath(path, Color(0x331769E0))
                        }
                        for (index in offsets.indices) {
                            if (index > 0) drawLine(Primary, offsets[index - 1], offsets[index], strokeWidth = 3.dp.toPx())
                            drawCircle(Primary, 5.dp.toPx(), offsets[index])
                        }
                    }
                    points.forEach { point ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(point.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            Text(brl(point.value), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) { Text("Total", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085)); Text(brl(total), fontWeight = FontWeight.Bold) }
                Column(horizontalAlignment = Alignment.End) { Text("Grupos", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085)); Text("${entries.size}", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun RecurringExpensesSection(
    categories: List<CategoryEntity>,
    viewModel: FinanceViewModel
) {
    val recurrences by viewModel.recurringExpenses.collectAsState(initial = emptyList())
    val pending by viewModel.pendingRecurringOccurrences.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<RecurringExpenseEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<RecurringExpenseEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()

    LaunchedEffect(viewModel, today.toString()) {
        viewModel.generateDueRecurringOccurrences(today)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Despesas recorrentes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Icon(Icons.Default.Autorenew, null, tint = Primary)
        }
        OutlinedButton(
            onClick = { editing = null; showEditor = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(6.dp))
            Text("Adicionar recorrência")
        }
        pending.forEach { occurrence ->
            val recurrence = recurrences.firstOrNull { it.id == occurrence.recurrenceId } ?: return@forEach
            Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFFFF7ED)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Confirme se esta cobrança aconteceu", style = MaterialTheme.typography.labelMedium, color = Color(0xFF9A3412))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(recurrence.title, fontWeight = FontWeight.SemiBold)
                            Text("${occurrence.occurrenceDate} • ${categories.firstOrNull { it.id == recurrence.categoryId }?.name ?: "Sem categoria"}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085))
                        }
                        Text(brl(recurrence.amountCents), fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { scope.launch { viewModel.skipRecurringOccurrence(occurrence.id) } },
                            modifier = Modifier.weight(1f)
                        ) { Text("Ignorar") }
                        Button(
                            onClick = { scope.launch { viewModel.confirmRecurringOccurrence(occurrence.id) } },
                            modifier = Modifier.weight(1f)
                        ) { Text("Confirmar gasto") }
                    }
                }
            }
        }
        if (recurrences.isEmpty()) {
            Text("Cadastre aluguel, internet e outras cobranças que se repetem.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085))
        } else {
            recurrences.forEach { recurrence ->
                Surface(shape = RoundedCornerShape(14.dp), color = Color.White) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(recurrence.title, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${brl(recurrence.amountCents)} • ${RecurringSchedule.label(recurrence.frequency)} • Próxima: ${recurrence.nextDate}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF667085)
                            )
                        }
                        IconButton(onClick = { editing = recurrence; showEditor = true }) {
                            Icon(Icons.Default.Edit, "Editar recorrência", tint = Primary)
                        }
                        IconButton(onClick = { viewModel.setRecurringExpenseActive(recurrence.id, !recurrence.isActive) }) {
                            Icon(
                                if (recurrence.isActive) Icons.Default.PauseCircleOutline else Icons.Default.PlayCircleOutline,
                                if (recurrence.isActive) "Pausar" else "Ativar",
                                tint = if (recurrence.isActive) Color(0xFFB54708) else Color(0xFF15803D)
                            )
                        }
                        IconButton(onClick = { pendingDelete = recurrence }) {
                            Icon(Icons.Default.DeleteOutline, "Excluir recorrência", tint = Color(0xFF667085))
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { recurrence ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Excluir recorrência?") },
            text = { Text("As ocorrências pendentes serão removidas. Os gastos já confirmados continuarão no histórico.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteRecurringExpense(recurrence.id)
                    pendingDelete = null
                }) { Text("Excluir") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") } }
        )
    }

    if (showEditor) {
        val existing = editing
        var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
        var description by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
        var amount by remember(existing) {
            mutableStateOf(existing?.let { BigDecimal.valueOf(it.amountCents, 2).toPlainString().replace('.', ',') }.orEmpty())
        }
        var categoryId by remember(existing, categories) {
            mutableStateOf(existing?.categoryId ?: categories.firstOrNull { !it.isArchived }?.id.orEmpty())
        }
        var frequency by remember(existing) { mutableStateOf(existing?.frequency ?: RecurringSchedule.MONTHLY) }
        var startDate by remember(existing) { mutableStateOf(existing?.startDate ?: today.toString()) }
        var endDate by remember(existing) { mutableStateOf(existing?.endDate.orEmpty()) }
        var paymentMethod by remember(existing) { mutableStateOf(existing?.paymentMethod ?: ExpensePaymentMethod.UNKNOWN) }
        var installmentCount by remember(existing) { mutableStateOf(existing?.installmentCount?.toString() ?: "1") }
        var paymentMenu by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (existing == null) "Nova despesa recorrente" else "Editar recorrência") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 480.dp)) {
                    item { OutlinedTextField(title, { title = it; error = null }, label = { Text("Nome da despesa *") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                    item { OutlinedTextField(amount, { amount = sanitizeMoneyInput(it); error = null }, label = { Text("Valor *") }, prefix = { Text("R$") }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true) }
                    item { Text("Categoria *", style = MaterialTheme.typography.labelMedium) }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(categories.filter { !it.isArchived || it.id == existing?.categoryId }) { category ->
                                FilterChip(selected = categoryId == category.id, onClick = { categoryId = category.id }, label = { Text(category.name) })
                            }
                        }
                    }
                    item { Text("Frequência", style = MaterialTheme.typography.labelMedium) }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RecurringSchedule.frequencies.forEach { option ->
                                item {
                                    FilterChip(
                                        selected = frequency == option,
                                        onClick = { frequency = option },
                                        label = { Text(RecurringSchedule.label(option)) }
                                    )
                                }
                            }
                        }
                    }
                    item { DatePickerField(startDate, "Data inicial *") { startDate = it; error = null } }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Data final (opcional)", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = { endDate = "" }) { Text("Sem término") }
                        }
                    }
                    if (endDate.isNotBlank()) item { DatePickerField(endDate, "Data final") { endDate = it; error = null } }
                    else item { OutlinedButton(onClick = { endDate = today.toString() }, modifier = Modifier.fillMaxWidth()) { Text("Definir data final") } }
                    item { OutlinedTextField(description, { description = it }, label = { Text("Descrição") }, modifier = Modifier.fillMaxWidth(), minLines = 2) }
                    item {
                        ExposedDropdownMenuBox(expanded = paymentMenu, onExpandedChange = { paymentMenu = it }) {
                            OutlinedTextField(
                                value = ExpensePaymentMethod.label(paymentMethod),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Forma de pagamento") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(paymentMenu) },
                                modifier = Modifier.fillMaxWidth().menuAnchor()
                            )
                            ExposedDropdownMenu(expanded = paymentMenu, onDismissRequest = { paymentMenu = false }) {
                                (ExpensePaymentMethod.options + ExpensePaymentMethod.UNKNOWN).forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(ExpensePaymentMethod.label(option)) },
                                        onClick = {
                                            paymentMethod = option
                                            installmentCount = if (option == ExpensePaymentMethod.CREDIT_INSTALLMENTS) "2" else "1"
                                            paymentMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (paymentMethod == ExpensePaymentMethod.CREDIT_INSTALLMENTS) item {
                        OutlinedTextField(
                            value = installmentCount,
                            onValueChange = { installmentCount = it.filter(Char::isDigit).take(2) },
                            label = { Text("Parcelas") },
                            supportingText = { Text("De 2 a 36") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    error?.let { message -> item { Text(message, color = Color(0xFFB42318), style = MaterialTheme.typography.bodySmall) } }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cents = amountToCents(amount)
                    when {
                        title.isBlank() -> error = "Informe o nome da despesa."
                        categoryId.isBlank() -> error = "Selecione uma categoria."
                        cents == null || cents <= 0 -> error = "Informe um valor válido."
                        else -> scope.launch {
                            error = viewModel.saveRecurringExpense(
                                existing?.id, categoryId, title, description, cents, paymentMethod,
                                installmentCount.toIntOrNull() ?: 1, frequency, startDate, endDate.ifBlank { null }
                            )
                            if (error == null) {
                                viewModel.generateDueRecurringOccurrences(today)
                                showEditor = false
                            }
                        }
                    }
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun BudgetSection(
    expenses: List<ExpenseEntity>,
    categories: List<CategoryEntity>,
    viewModel: FinanceViewModel
) {
    val budgets by viewModel.monthlyBudgets.collectAsState(initial = emptyList())
    var month by remember { mutableStateOf(YearMonth.now()) }
    var editingBudget by remember { mutableStateOf<MonthlyBudgetEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    val monthKey = month.toString()
    val monthBudgets = budgets.filter { it.month == monthKey }
    val monthExpenses = expenses.filter { it.expenseDate.startsWith(monthKey) }
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Orçamentos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Default.ChevronLeft, "Mês anterior") }
            Text(month.format(DateTimeFormatter.ofPattern("MM/yyyy")), style = MaterialTheme.typography.labelLarge)
            IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Default.ChevronRight, "Próximo mês") }
        }
        OutlinedButton(
            onClick = { editingBudget = null; showEditor = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(6.dp))
            Text("Definir orçamento para ${month.month.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("pt-BR")).replaceFirstChar { it.uppercase() }}")
        }
        if (monthBudgets.isEmpty()) {
            Text("Ainda não há limites definidos para este mês.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085))
        } else {
            monthBudgets.sortedBy { it.categoryId != null }.forEach { budget ->
                val spend = if (budget.categoryId == null) {
                    monthExpenses.sumOf { it.amountCents }
                } else {
                    monthExpenses.filter { it.categoryId == budget.categoryId }.sumOf { it.amountCents }
                }
                val fraction = spend.toFloat() / budget.limitCents.toFloat()
                val percent = (fraction * 100).toInt()
                val alertColor = when {
                    fraction >= 1f -> Color(0xFFB42318)
                    fraction >= 0.8f -> Color(0xFFC2410C)
                    fraction >= 0.5f -> Color(0xFFB7791F)
                    else -> Color(0xFF15803D)
                }
                val title = budget.categoryId?.let { id -> categories.firstOrNull { it.id == id }?.name ?: "Categoria arquivada" } ?: "Orçamento geral"
                Surface(shape = RoundedCornerShape(16.dp), color = Color.White) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { editingBudget = budget; showEditor = true }) { Text("Editar") }
                            IconButton(onClick = { viewModel.deleteMonthlyBudget(budget.id) }) {
                                Icon(Icons.Default.DeleteOutline, "Excluir orçamento", tint = Color(0xFF667085))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${brl(spend)} / ${brl(budget.limitCents)}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            Text("$percent%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = alertColor)
                        }
                        Box(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(Color(0xFFE8EEF7))) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(CircleShape).background(alertColor))
                        }
                        val remaining = budget.limitCents - spend
                        Text(
                            when {
                                remaining < 0 -> "Limite ultrapassado em ${brl(-remaining)}"
                                fraction >= 1f -> "Orçamento atingido"
                                fraction >= 0.8f -> "Atenção: restam ${brl(remaining)} do limite"
                                fraction >= 0.5f -> "Mais da metade utilizada • restam ${brl(remaining)}"
                                else -> "Restam ${brl(remaining)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = alertColor
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        val existing = editingBudget
        var selectedCategory by remember(existing) { mutableStateOf(existing?.categoryId ?: "GENERAL") }
        var amount by remember(existing) {
            mutableStateOf(existing?.let { BigDecimal.valueOf(it.limitCents, 2).toPlainString().replace('.', ',') }.orEmpty())
        }
        var categoryMenu by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (existing == null) "Novo orçamento" else "Editar orçamento") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box {
                        OutlinedButton(onClick = { categoryMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (selectedCategory == "GENERAL") "Orçamento geral"
                                else categories.firstOrNull { it.id == selectedCategory }?.name ?: "Categoria"
                            )
                        }
                        DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                            DropdownMenuItem(text = { Text("Orçamento geral") }, onClick = { selectedCategory = "GENERAL"; categoryMenu = false })
                            categories.filter { !it.isArchived }.forEach { category ->
                                DropdownMenuItem(text = { Text(category.name) }, onClick = { selectedCategory = category.id; categoryMenu = false })
                            }
                        }
                    }
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = sanitizeMoneyInput(it); error = null },
                        label = { Text("Limite mensal") },
                        prefix = { Text("R$") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    error?.let { Text(it, color = Color(0xFFB42318), style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cents = amountToCents(amount)
                    if (cents == null || cents <= 0L) {
                        error = "Informe um limite válido maior que zero."
                    } else {
                        scope.launch {
                            error = viewModel.saveMonthlyBudget(monthKey, selectedCategory.takeUnless { it == "GENERAL" }, cents)
                            if (error == null) showEditor = false
                        }
                    }
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
fun CategoryDonut(categories: List<CategoryEntity>, totals: Map<String, Long>) {
    val total = totals.values.sum().coerceAtLeast(1)
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(132.dp).padding(8.dp)) {
                var start = -90f
                totals.forEach { (id, value) ->
                    val sweep = value.toFloat() / total * 360f
                    drawArc(categoryColor(categories.firstOrNull { it.id == id }?.colorHex ?: "#94A3B8"), start, sweep, false, style = Stroke(28.dp.toPx(), cap = StrokeCap.Butt)); start += sweep
                }
            }
            Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                totals.entries.sortedByDescending { it.value }.take(6).forEach { entry ->
                    val category = categories.firstOrNull { it.id == entry.key }
                    val percent = entry.value.toFloat() / total * 100
                    Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(9.dp).clip(CircleShape).background(categoryColor(category?.colorHex ?: "#94A3B8"))); Spacer(Modifier.width(8.dp)); Text(category?.name ?: "Sem categoria", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall); Text("${String.format(Locale.US, "%.0f", percent)}%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

@Composable
fun ExpenseRow(expense: ExpenseEntity, categories: List<CategoryEntity>, viewModel: FinanceViewModel, onEdit: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    val category = categories.firstOrNull { it.id == expense.categoryId }
    Surface(shape = RoundedCornerShape(16.dp), color = Color.White) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(categoryColor(category?.colorHex ?: "#94A3B8")), contentAlignment = Alignment.Center) { Icon(categoryIcon(category?.iconKey.orEmpty()), null, tint = Color.White) }
            Spacer(Modifier.width(12.dp));             Column(Modifier.weight(1f)) {
                Text(expense.title, fontWeight = FontWeight.SemiBold)
                Text("${expense.expenseDate} • ${category?.name ?: "Sem categoria"}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085))
                val paymentDescription = ExpensePaymentMethod.label(expense.paymentMethod) +
                    if (expense.paymentMethod == ExpensePaymentMethod.CREDIT_INSTALLMENTS) " • ${expense.installmentCount}x" else ""
                Text(paymentDescription, style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085))
            }
            Text(brl(expense.amountCents), fontWeight = FontWeight.Bold); IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, null, tint = Color(0xFF98A2B3)) }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Excluir gasto?") }, text = { Text("Esta despesa será removida do histórico e das somas.") }, confirmButton = { TextButton(onClick = { viewModel.deleteExpense(expense.id); confirmDelete = false }) { Text("Excluir") } }, dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } })
}

@Composable
fun EmptyState(title: String, subtitle: String, icon: ImageVector) {
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White) { Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, null, tint = Primary, modifier = Modifier.size(36.dp)); Spacer(Modifier.height(8.dp)); Text(title, fontWeight = FontWeight.Bold); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085), textAlign = TextAlign.Center) } }
}

@Composable
fun HistoryScreen(
    expenses: List<ExpenseEntity>,
    categories: List<CategoryEntity>,
    viewModel: FinanceViewModel,
    onEdit: (ExpenseEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf("") }
    var toDate by remember { mutableStateOf("") }
    var minimum by remember { mutableStateOf("") }
    var maximum by remember { mutableStateOf("") }
    var selectedCategories by remember { mutableStateOf(emptySet<String>()) }
    var sort by remember { mutableStateOf("Mais recentes") }
    var sortMenu by remember { mutableStateOf(false) }

    val minCents = amountToCents(minimum)
    val maxCents = amountToCents(maximum)
    val dateError = listOf(fromDate, toDate).any { value ->
        value.isNotBlank() && runCatching { LocalDate.parse(value) }.isFailure
    }
    val filterError = when {
        dateError -> "Use datas válidas no formato AAAA-MM-DD."
        minimum.isNotBlank() && minCents == null -> "Valor mínimo inválido."
        maximum.isNotBlank() && maxCents == null -> "Valor máximo inválido."
        minCents != null && maxCents != null && minCents > maxCents -> "O valor mínimo não pode superar o máximo."
        fromDate.isNotBlank() && toDate.isNotBlank() && fromDate > toDate -> "A data inicial não pode ser posterior à final."
        else -> null
    }
    val filtered = if (filterError != null) emptyList() else expenses.asSequence()
        .filter { query.isBlank() || it.title.contains(query, true) || it.description.contains(query, true) }
        .filter { fromDate.isBlank() || it.expenseDate >= fromDate }
        .filter { toDate.isBlank() || it.expenseDate <= toDate }
        .filter { selectedCategories.isEmpty() || it.categoryId in selectedCategories }
        .filter { minCents == null || it.amountCents >= minCents }
        .filter { maxCents == null || it.amountCents <= maxCents }
        .toList()
        .let { list ->
            when (sort) {
                "Maior valor" -> list.sortedByDescending { it.amountCents }
                "Menor valor" -> list.sortedBy { it.amountCents }
                "Título" -> list.sortedBy { it.title.lowercase(Locale.ROOT) }
                else -> list.sortedWith(compareByDescending<ExpenseEntity> { it.expenseDate }.thenByDescending { it.updatedAt })
            }
        }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            OutlinedTextField(
                query, { query = it }, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Buscar por título ou descrição") },
                leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true,
                shape = RoundedCornerShape(24.dp)
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    AssistChip(onClick = {
                        val today = LocalDate.now()
                        fromDate = today.toString()
                        toDate = today.toString()
                    }, label = { Text("Hoje") })
                }
                item {
                    AssistChip(onClick = {
                        val today = LocalDate.now()
                        fromDate = today.minusDays(6).toString()
                        toDate = today.toString()
                    }, label = { Text("Últimos 7 dias") })
                }
                item {
                    AssistChip(onClick = {
                        val today = LocalDate.now()
                        fromDate = today.withDayOfMonth(1).toString()
                        toDate = today.toString()
                    }, label = { Text("Este mês") })
                }
                item {
                    AssistChip(onClick = {
                        val today = LocalDate.now()
                        fromDate = today.withDayOfYear(1).toString()
                        toDate = today.toString()
                    }, label = { Text("Este ano") })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { DatePickerField(fromDate, "De") { fromDate = it } }
                Box(Modifier.weight(1f)) { DatePickerField(toDate, "Até") { toDate = it } }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(minimum, { minimum = sanitizeMoneyInput(it) }, label = { Text("Valor mínimo") }, prefix = { Text("R$") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(maximum, { maximum = sanitizeMoneyInput(it) }, label = { Text("Valor máximo") }, prefix = { Text("R$") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    OutlinedButton(onClick = { sortMenu = true }) { Icon(Icons.Default.Sort, null); Spacer(Modifier.width(6.dp)); Text(sort) }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        listOf("Mais recentes", "Maior valor", "Menor valor", "Título").forEach { option ->
                            DropdownMenuItem(text = { Text(option) }, onClick = { sort = option; sortMenu = false })
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("${filtered.size} despesas", style = MaterialTheme.typography.bodySmall)
            }
        }
        filterError?.let { message ->
            item { Text(message, color = Color(0xFFB42318), style = MaterialTheme.typography.bodySmall) }
        }
        item { Text("Categorias", fontWeight = FontWeight.SemiBold) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(categories.filter { !it.isArchived }) { category ->
                    FilterChip(
                        selected = category.id in selectedCategories,
                        onClick = {
                            selectedCategories = if (category.id in selectedCategories) selectedCategories - category.id else selectedCategories + category.id
                        },
                        label = { Text(category.name) }
                    )
                }
            }
        }
        item {
            TextButton(onClick = {
                query = ""; fromDate = ""; toDate = ""; minimum = ""; maximum = ""; selectedCategories = emptySet(); sort = "Mais recentes"
            }) { Text("Limpar filtros") }
        }
        if (filtered.isEmpty()) item { EmptyState("Nenhuma despesa encontrada", "Ajuste ou limpe os filtros para ver outros gastos.", Icons.Default.SearchOff) }
        else items(filtered, key = { it.id }) { expense -> ExpenseRow(expense, categories, viewModel) { onEdit(expense) } }
    }
}

@Composable
fun ReportsScreen(expenses: List<ExpenseEntity>, categories: List<CategoryEntity>) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    var fromDate by remember { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var toDate by remember { mutableStateOf(today.toString()) }
    var minimum by remember { mutableStateOf("") }
    var maximum by remember { mutableStateOf("") }
    var selectedCategories by remember { mutableStateOf(emptySet<String>()) }
    var selectedPaymentMethods by remember { mutableStateOf(emptySet<String>()) }
    var reportChart by remember { mutableStateOf("Categoria") }
    var reportChartType by remember { mutableStateOf("Rosca") }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    val minCents = amountToCents(minimum)
    val maxCents = amountToCents(maximum)
    val filterError = when {
        minimum.isNotBlank() && minCents == null -> "Valor mínimo inválido."
        maximum.isNotBlank() && maxCents == null -> "Valor máximo inválido."
        minCents != null && maxCents != null && minCents > maxCents -> "O valor mínimo não pode superar o máximo."
        fromDate.isNotBlank() && toDate.isNotBlank() && fromDate > toDate -> "A data inicial não pode ser posterior à final."
        else -> null
    }
    val reportExpenses = if (filterError != null) emptyList() else expenses.filter { expense ->
        (fromDate.isBlank() || expense.expenseDate >= fromDate) &&
            (toDate.isBlank() || expense.expenseDate <= toDate) &&
            (selectedCategories.isEmpty() || expense.categoryId in selectedCategories) &&
            (selectedPaymentMethods.isEmpty() || expense.paymentMethod in selectedPaymentMethods) &&
            (minCents == null || expense.amountCents >= minCents) &&
            (maxCents == null || expense.amountCents <= maxCents)
    }
    val totals = reportExpenses.groupBy { it.categoryId }.mapValues { it.value.sumOf { expense -> expense.amountCents } }
    val paymentTotals = reportExpenses.groupBy { it.paymentMethod }.mapValues { it.value.sumOf { expense -> expense.amountCents } }
    val paymentCounts = reportExpenses.groupBy { it.paymentMethod }.mapValues { it.value.size }
    val dailyTotals = reportExpenses.groupBy { it.expenseDate }.mapValues { it.value.sumOf { expense -> expense.amountCents } }
    val dayOfMonthTotals = reportExpenses.groupBy { it.expenseDate.takeLast(2) }.mapValues { it.value.sumOf { expense -> expense.amountCents } }
    val reportMonth = toDate.takeIf { it.isNotBlank() }
        ?.let { runCatching { YearMonth.from(LocalDate.parse(it)) }.getOrNull() }
        ?: YearMonth.now()
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                val csv = buildString {
                    appendLine("data;titulo;descricao;categoria;forma_pagamento;parcelas;valor")
                    reportExpenses.forEach { expense ->
                        val category = categories.firstOrNull { it.id == expense.categoryId }?.name.orEmpty()
                        val payment = ExpensePaymentMethod.label(expense.paymentMethod)
                        val installments = if (expense.paymentMethod == ExpensePaymentMethod.CREDIT_INSTALLMENTS) expense.installmentCount.toString() else ""
                        val amount = BigDecimal.valueOf(expense.amountCents, 2).toPlainString().replace('.', ',')
                        appendLine(listOf(expense.expenseDate, expense.title, expense.description, category, payment, installments, amount).joinToString(";") { csvField(it) })
                    }
                }
                context.contentResolver.openOutputStream(uri)?.use { it.write(("\uFEFF" + csv).toByteArray(Charsets.UTF_8)) }
                    ?: error("Não foi possível abrir o arquivo escolhido.")
            }.onSuccess { exportStatus = "CSV exportado." }
                .onFailure { exportStatus = "Falha ao exportar CSV: ${it.localizedMessage ?: "erro de arquivo"}" }
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            runCatching {
                val pdf = createReportPdf(reportMonth, reportExpenses, categories)
                try {
                    context.contentResolver.openOutputStream(uri)?.use { pdf.writeTo(it) }
                        ?: error("Não foi possível abrir o arquivo escolhido.")
                } finally {
                    pdf.close()
                }
            }.onSuccess { exportStatus = "PDF exportado." }
                .onFailure { exportStatus = "Falha ao exportar PDF: ${it.localizedMessage ?: "erro de arquivo"}" }
        }
    }
    val currentTotal = reportExpenses.sumOf { it.amountCents }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle("Filtros do relatório") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    AssistChip(onClick = {
                        val month = YearMonth.now()
                        fromDate = month.atDay(1).toString()
                        toDate = LocalDate.now().toString()
                    }, label = { Text("Este mês") })
                }
                item {
                    AssistChip(onClick = {
                        val month = YearMonth.now().minusMonths(1)
                        fromDate = month.atDay(1).toString()
                        toDate = month.atEndOfMonth().toString()
                    }, label = { Text("Mês anterior") })
                }
                item {
                    AssistChip(onClick = { fromDate = ""; toDate = "" }, label = { Text("Todo o período") })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { DatePickerField(fromDate, "De") { fromDate = it } }
                Box(Modifier.weight(1f)) { DatePickerField(toDate, "Até") { toDate = it } }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(minimum, { minimum = sanitizeMoneyInput(it) }, label = { Text("Valor mínimo") }, prefix = { Text("R$") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(maximum, { maximum = sanitizeMoneyInput(it) }, label = { Text("Valor máximo") }, prefix = { Text("R$") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        }
        item { Text("Categorias", fontWeight = FontWeight.SemiBold) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(categories.filter { !it.isArchived }) { category ->
                    FilterChip(
                        selected = category.id in selectedCategories,
                        onClick = {
                            selectedCategories = if (category.id in selectedCategories) selectedCategories - category.id
                            else selectedCategories + category.id
                        },
                        label = { Text(category.name) }
                    )
                }
            }
        }
        item { Text("Forma de pagamento", fontWeight = FontWeight.SemiBold) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf(ExpensePaymentMethod.UNKNOWN) + ExpensePaymentMethod.options) { method ->
                    FilterChip(
                        selected = method in selectedPaymentMethods,
                        onClick = {
                            selectedPaymentMethods = if (method in selectedPaymentMethods) selectedPaymentMethods - method
                            else selectedPaymentMethods + method
                        },
                        label = { Text(ExpensePaymentMethod.label(method)) }
                    )
                }
            }
        }
        item {
            TextButton(onClick = {
                fromDate = ""
                toDate = ""
                minimum = ""
                maximum = ""
                selectedCategories = emptySet()
                selectedPaymentMethods = emptySet()
            }) { Text("Limpar filtros") }
        }
        filterError?.let { message ->
            item { Text(message, color = Color(0xFFB42318), style = MaterialTheme.typography.bodySmall) }
        }
        item { Text("${reportExpenses.size} despesas no período", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085)) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { csvLauncher.launch("meu-financeiro-${reportMonth}.csv") }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.TableView, null); Spacer(Modifier.width(6.dp)); Text("Exportar CSV") }
                OutlinedButton(onClick = { pdfLauncher.launch("relatorio-${reportMonth}.pdf") }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text("Exportar PDF") }
            }
        }
        exportStatus?.let { status -> item { Text(status, style = MaterialTheme.typography.bodySmall, color = if (status.startsWith("Falha")) Color(0xFFB42318) else Color(0xFF15803D)) } }
        item { Surface(shape = RoundedCornerShape(18.dp), color = Navy) { Column(Modifier.fillMaxWidth().padding(20.dp)) { Text("Total do período", color = Color.White.copy(alpha = 0.75f)); Text(brl(currentTotal), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White); Text(if (fromDate.isBlank() && toDate.isBlank()) "Todo o período" else "${fromDate.ifBlank { "Início" }} até ${toDate.ifBlank { "Hoje" }}", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall) } } }
        item { SectionTitle("Gráficos do relatório") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Agrupar por", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Evolução mensal", "Categoria", "Forma de pagamento", "Dia do mês").forEach { option ->
                        item { FilterChip(selected = reportChart == option, onClick = { reportChart = option }, label = { Text(option) }) }
                    }
                }
                Text("Tipo de gráfico", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Rosca", "Pizza", "Barras", "Linha", "Área", "Pareto").forEach { option ->
                        item { FilterChip(selected = reportChartType == option, onClick = { reportChartType = option }, label = { Text(option) }) }
                    }
                }
            }
        }
        item {
            if (reportExpenses.isEmpty()) {
                EmptyState("Sem dados", "Não há despesas no período selecionado.", Icons.Default.BarChart)
            } else {
                val data = when (reportChart) {
                    "Evolução mensal" -> (5 downTo 0).map { offset ->
                        val month = reportMonth.minusMonths(offset.toLong())
                        ChartDatum(month.month.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("pt-BR")).replace(".", ""), reportExpenses.filter { it.expenseDate.take(7) == month.toString() }.sumOf { it.amountCents }, chartColors[(5 - offset) % chartColors.size])
                    }
                    "Forma de pagamento" -> paymentTotals.entries.sortedByDescending { it.value }.mapIndexed { index, entry -> ChartDatum(ExpensePaymentMethod.label(entry.key), entry.value, chartColors[index % chartColors.size]) }
                    "Dia do mês" -> dayOfMonthTotals.entries.sortedBy { it.key }.mapIndexed { index, entry -> ChartDatum(entry.key, entry.value, chartColors[index % chartColors.size]) }
                    else -> totals.entries.sortedByDescending { it.value }.mapIndexed { index, entry ->
                        val category = categories.firstOrNull { it.id == entry.key }
                        ChartDatum(category?.name ?: "Sem categoria", entry.value, category?.let { categoryColor(it.colorHex) } ?: chartColors[index % chartColors.size])
                    }
                }
                ExpenseChart(chartType = reportChartType, data = data)
            }
        }
        item { SectionTitle("Por forma de pagamento") }
        if (paymentTotals.isEmpty()) {
            item { EmptyState("Sem dados", "Não há formas de pagamento no período selecionado.", Icons.Default.CreditCard) }
        } else {
            val mostUsed = paymentCounts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { paymentTotals[it.key] ?: 0L }).first()
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFEAF2FF)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text("Forma mais utilizada", style = MaterialTheme.typography.bodySmall, color = Primary)
                        Text(ExpensePaymentMethod.label(mostUsed.key), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${mostUsed.value} despesas • ${brl(paymentTotals[mostUsed.key] ?: 0L)}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085))
                    }
                }
            }
            paymentTotals.entries.sortedByDescending { it.value }.forEach { entry ->
                item {
                    Surface(shape = RoundedCornerShape(14.dp), color = Color.White) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Payments, null, tint = Primary)
                            Spacer(Modifier.width(12.dp))
                            Text(ExpensePaymentMethod.label(entry.key), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Column(horizontalAlignment = Alignment.End) {
                                Text(brl(entry.value), fontWeight = FontWeight.Bold)
                                Text("${paymentCounts[entry.key] ?: 0} lançamentos", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085))
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("Dias que mais gastei") }
        if (dailyTotals.isEmpty()) {
            item { EmptyState("Sem dados", "Não há despesas no período selecionado.", Icons.Default.CalendarMonth) }
        } else {
            val busiestDays = dailyTotals.entries.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenByDescending { it.key }).take(10)
            busiestDays.forEachIndexed { index, entry ->
                item {
                    Surface(shape = RoundedCornerShape(14.dp), color = Color.White) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(if (index == 0) Primary else Color(0xFFB7D0F8)), contentAlignment = Alignment.Center) {
                                Text("${index + 1}", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(entry.key, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text(brl(entry.value), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item { SectionTitle("Por categoria") }
        if (totals.isEmpty()) {
            item { EmptyState("Sem dados", "Não há despesas no período selecionado.", Icons.Default.BarChart) }
        } else {
            totals.entries.sortedByDescending { it.value }.forEach { entry ->
                val category = categories.firstOrNull { it.id == entry.key }
                item {
                    Surface(shape = RoundedCornerShape(14.dp), color = Color.White) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(38.dp).clip(CircleShape).background(categoryColor(category?.colorHex ?: "#94A3B8")))
                            Spacer(Modifier.width(12.dp))
                            Text(category?.name ?: "Sem categoria", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text(brl(entry.value), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyBarChart(expenses: List<ExpenseEntity>, selectedMonth: YearMonth) {
    val months = (5 downTo 0).map { selectedMonth.minusMonths(it.toLong()) }
    val totals = months.associateWith { month ->
        expenses.filter { it.expenseDate.take(7) == month.toString() }.sumOf { it.amountCents }
    }
    val max = (totals.values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White) {
        Row(
            Modifier.fillMaxWidth().height(148.dp).padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            months.forEach { month ->
                val value = totals[month] ?: 0L
                val fraction = value.toFloat() / max
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Box(
                        Modifier.width(22.dp).height((4f + 84f * fraction).dp)
                            .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                            .background(if (month == selectedMonth) Primary else Color(0xFFB7D0F8))
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(month.month.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("pt-BR")).replace(".", ""), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun DayOfMonthChart(totals: Map<String, Long>) {
    val entries = totals.entries.sortedBy { it.key }.take(31)
    val max = (entries.maxOfOrNull { it.value } ?: 1L).coerceAtLeast(1L)
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White) {
        Row(Modifier.fillMaxWidth().height(148.dp).padding(horizontal = 12.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            entries.forEach { entry ->
                val fraction = entry.value.toFloat() / max
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Box(Modifier.width(10.dp).height((4f + 84f * fraction).dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(Primary))
                    Spacer(Modifier.height(6.dp))
                    if (entries.size <= 16 || entry.key.toIntOrNull()?.rem(5) == 0) {
                        Text(entry.key, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentMethodChart(totals: Map<String, Long>) {
    val entries = totals.entries.sortedByDescending { it.value }.take(7)
    val max = (entries.maxOfOrNull { it.value } ?: 1L).coerceAtLeast(1L)
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            entries.forEach { entry ->
                val fraction = entry.value.toFloat() / max
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(ExpensePaymentMethod.label(entry.key), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(brl(entry.value), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Color(0xFFE8EEF7)) ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape).background(Primary))
                    }
                }
            }
        }
    }
}

@Composable
private fun DailySpendChart(totals: Map<String, Long>) {
    val entries = totals.entries.sortedByDescending { it.value }.take(7)
    val max = (entries.maxOfOrNull { it.value } ?: 1L).coerceAtLeast(1L)
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White) {
        Row(Modifier.fillMaxWidth().height(148.dp).padding(horizontal = 12.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            entries.sortedBy { it.key }.forEach { entry ->
                val fraction = entry.value.toFloat() / max
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Box(Modifier.width(22.dp).height((4f + 84f * fraction).dp).clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)).background(Primary))
                    Spacer(Modifier.height(6.dp))
                    Text(runCatching { LocalDate.parse(entry.key).format(DateTimeFormatter.ofPattern("dd/MM")) }.getOrElse { entry.key }, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun CategoriesScreen(categories: List<CategoryEntity>, expenses: List<ExpenseEntity>, viewModel: FinanceViewModel, onAdd: () -> Unit, onEdit: (CategoryEntity) -> Unit) {
    var pendingArchive by remember { mutableStateOf<CategoryEntity?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFEAF2FF)) { Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Category, null, tint = Primary); Spacer(Modifier.width(10.dp)); Column { Text("Suas categorias", fontWeight = FontWeight.Bold); Text("Crie categorias de acordo com o seu dia a dia.", style = MaterialTheme.typography.bodySmall) } } } }
        if (categories.isEmpty()) item { EmptyState("Nenhuma categoria", "Crie sua primeira categoria. Ela será usada nos novos gastos.", Icons.Default.Category) }
        items(categories) { category ->
            val categoryExpenses = expenses.filter { it.categoryId == category.id }
            val monthTotal = categoryExpenses.filter { it.expenseDate.take(7) == YearMonth.now().toString() }.sumOf { it.amountCents }
            Surface(shape = RoundedCornerShape(16.dp), color = Color.White) {
                Row(Modifier.fillMaxWidth().clickable { onEdit(category) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(categoryColor(category.colorHex)), contentAlignment = Alignment.Center) { Icon(categoryIcon(category.iconKey), null, tint = Color.White) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(category.name, fontWeight = FontWeight.SemiBold)
                        Text("${categoryExpenses.size} gastos • ${brl(monthTotal)} neste mês", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085))
                        if (category.isArchived) Text("Arquivada", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB54708))
                    }
                    IconButton(onClick = { onEdit(category) }) { Icon(Icons.Default.Edit, null) }
                    TextButton(onClick = {
                        if (category.isArchived) viewModel.restoreCategory(category.id)
                        else pendingArchive = category
                    }) { Text(if (category.isArchived) "Reativar" else "Arquivar") }
                }
            }
        }
    }
    pendingArchive?.let { category ->
        AlertDialog(
            onDismissRequest = { pendingArchive = null },
            title = { Text("Arquivar ${category.name}?") },
            text = { Text("Ela não poderá ser escolhida em novos gastos. O histórico e os relatórios existentes serão preservados.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.archiveCategory(category.id)
                    pendingArchive = null
                }) { Text("Arquivar") }
            },
            dismissButton = { TextButton(onClick = { pendingArchive = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
fun SettingsScreen(
    viewModel: FinanceViewModel,
    credentials: SavedCredentials,
    syncing: Boolean,
    result: String?,
    onSync: () -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = Color.White) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Conta conectada", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(credentials.username, style = MaterialTheme.typography.bodyLarge, color = Navy)
                    Text(
                        "A sincronização é executada automaticamente ao abrir ou retornar ao app. Você também pode iniciá-la manualmente. As credenciais ficam salvas criptografadas neste aparelho.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF667085)
                    )
                    Button(
                        enabled = !syncing,
                        onClick = onSync,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (syncing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.CloudSync, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (syncing) "Sincronizando em lotes..." else "Sincronizar agora")
                    }
                    result?.let { Text(it, color = if (it.startsWith("Sincronizado")) Color(0xFF15803D) else Color(0xFFB42318), style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFFFFF7ED)) {
                Row(Modifier.padding(16.dp)) {
                    Icon(Icons.Default.CloudOff, null, tint = Color(0xFFC2410C))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Modo local / offline", fontWeight = FontWeight.Bold, color = Color(0xFF9A3412))
                        Text("Despesas, categorias e faturas são salvas primeiro no Room. Os dados remotos são importados em lotes de até 250 registros.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF9A3412))
                    }
                }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Minhas Finanças", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF667085))
                Text("Versão ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF98A2B3))
            }
        }
    }
}

@Composable
fun CreditCardsScreen(
    cards: List<CreditCardEntity>,
    payments: List<CreditCardPaymentEntity>,
    viewModel: FinanceViewModel
) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var showAll by remember { mutableStateOf(false) }
    var cardDialog by remember { mutableStateOf(false) }
    var editedCard by remember { mutableStateOf<CreditCardEntity?>(null) }
    var paymentDialog by remember { mutableStateOf(false) }
    var editedPayment by remember { mutableStateOf<CreditCardPaymentEntity?>(null) }
    val visiblePayments = payments.filter { showAll || it.paidDate.startsWith(month.toString()) }
        .sortedWith(compareByDescending<CreditCardPaymentEntity> { it.paidDate }.thenByDescending { it.updatedAt })
    val total = visiblePayments.sumOf { it.amountCents }
    val activeCards = cards.filterNot { it.isArchived }
    val paymentCards = (activeCards + cards.filter { it.id == editedPayment?.cardId }).distinctBy { it.id }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = Navy) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("Faturas pagas", color = Color.White.copy(alpha = 0.78f))
                    Text(brl(total), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("${visiblePayments.size} pagamentos ${if (showAll) "em todo o período" else "em ${month.month.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("pt-BR")).replaceFirstChar { it.uppercase() }} ${month.year}"}", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Relatório de faturas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Por mês" else "Todo período") }
            }
        }
        if (!showAll) item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Default.ChevronLeft, "Mês anterior") }
                Text("${month.month.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("pt-BR")).replaceFirstChar { it.uppercase() }} ${month.year}", fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Default.ChevronRight, "Próximo mês") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { editedCard = null; cardDialog = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Novo cartão")
                }
                Button(onClick = { editedPayment = null; paymentDialog = true }, enabled = activeCards.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ReceiptLong, null); Spacer(Modifier.width(6.dp)); Text("Registrar fatura")
                }
            }
        }
        item { SectionTitle("Meus cartões") }
        if (cards.isEmpty()) item {
            EmptyState("Nenhum cartão cadastrado", "Cadastre o nome do cartão para começar a registrar faturas pagas.", Icons.Default.CreditCard)
        } else items(cards, key = { "card-${it.id}" }) { card ->
            val cardTotal = visiblePayments.filter { it.cardId == card.id }.sumOf { it.amountCents }
            Surface(shape = RoundedCornerShape(16.dp), color = Color.White) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CreditCard, null, tint = Primary, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(card.name, fontWeight = FontWeight.SemiBold)
                        Text("${visiblePayments.count { it.cardId == card.id }} faturas • ${brl(cardTotal)}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085))
                        if (card.isArchived) Text("Arquivado", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB54708))
                    }
                    IconButton(onClick = { editedCard = card; cardDialog = true }) { Icon(Icons.Default.Edit, "Editar cartão") }
                    TextButton(onClick = {
                        if (card.isArchived) viewModel.restoreCreditCard(card.id) else viewModel.archiveCreditCard(card.id)
                    }) { Text(if (card.isArchived) "Reativar" else "Arquivar") }
                }
            }
        }
        item { SectionTitle("Histórico de pagamentos") }
        if (visiblePayments.isEmpty()) item {
            EmptyState("Nenhuma fatura paga no período", "Registre o valor e a data de pagamento de uma fatura.", Icons.Default.ReceiptLong)
        } else items(visiblePayments, key = { "payment-${it.id}" }) { payment ->
            val card = cards.firstOrNull { it.id == payment.cardId }
            Surface(shape = RoundedCornerShape(14.dp), color = Color.White, modifier = Modifier.clickable {
                editedPayment = payment
                paymentDialog = true
            }) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ReceiptLong, null, tint = Primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(card?.name ?: "Cartão arquivado", fontWeight = FontWeight.SemiBold)
                        Text(payment.paidDate, style = MaterialTheme.typography.bodySmall, color = Color(0xFF667085))
                    }
                    Text(brl(payment.amountCents), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (cardDialog) CreditCardDialog(editedCard, viewModel) { cardDialog = false }
    if (paymentDialog) CreditCardPaymentDialog(paymentCards, editedPayment, viewModel) { paymentDialog = false }
}

@Composable
private fun CreditCardDialog(card: CreditCardEntity?, viewModel: FinanceViewModel, onClose: () -> Unit) {
    var name by remember(card) { mutableStateOf(card?.name.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (card == null) "Novo cartão" else "Editar cartão") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Informe apenas o nome. Os dados da fatura serão registrados separadamente.")
                OutlinedTextField(name, { name = it }, label = { Text("Nome do cartão") }, singleLine = true)
                error?.let { Text(it, color = Color(0xFFB42318)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val result = if (card == null) viewModel.addCreditCard(name)
                    else viewModel.updateCreditCard(card.id, name)
                    if (result == null) onClose() else error = result
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CreditCardPaymentDialog(
    cards: List<CreditCardEntity>,
    payment: CreditCardPaymentEntity?,
    viewModel: FinanceViewModel,
    onClose: () -> Unit
) {
    var amount by remember(payment) { mutableStateOf(payment?.let { BigDecimal.valueOf(it.amountCents, 2).toPlainString().replace('.', ',') }.orEmpty()) }
    var paidDate by remember(payment) { mutableStateOf(payment?.paidDate ?: LocalDate.now().toString()) }
    var cardId by remember(payment, cards) { mutableStateOf(payment?.cardId ?: cards.firstOrNull()?.id.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (payment == null) "Registrar fatura paga" else "Editar fatura paga") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 360.dp)) {
                item {
                    var expanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                        OutlinedTextField(
                            value = cards.firstOrNull { it.id == cardId }?.name.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Cartão") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            cards.forEach { card ->
                                DropdownMenuItem(text = { Text(card.name) }, onClick = { cardId = card.id; expanded = false })
                            }
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        amount, { amount = sanitizeMoneyInput(it) },
                        label = { Text("Valor pago *") }, prefix = { Text("R$") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item { DatePickerField(paidDate, "Data do pagamento *") { paidDate = it } }
                error?.let { message -> item { Text(message, color = Color(0xFFB42318)) } }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = amountToCents(amount)
                if (cents == null || cents <= 0) error = "Informe um valor válido e positivo."
                else scope.launch {
                    val result = if (payment == null) viewModel.addCardPayment(cardId, cents, paidDate)
                    else viewModel.updateCardPayment(payment.id, cents, paidDate)
                    if (result == null) onClose() else error = result
                }
            }, enabled = cards.isNotEmpty()) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ExpenseDialog(categories: List<CategoryEntity>, expense: ExpenseEntity?, viewModel: FinanceViewModel, onClose: () -> Unit, onCreateCategory: () -> Unit, voiceDraft: ParsedVoiceExpense? = null) {
    var amount by remember(expense, voiceDraft) { mutableStateOf(expense?.let { BigDecimal.valueOf(it.amountCents, 2).toPlainString().replace('.', ',') } ?: voiceDraft?.amountCents?.let { BigDecimal.valueOf(it, 2).toPlainString().replace('.', ',') }.orEmpty()) }
    var title by remember(expense, voiceDraft) { mutableStateOf(expense?.title ?: voiceDraft?.title.orEmpty()) }
    var description by remember(expense) { mutableStateOf(expense?.description ?: "") }
    var date by remember(expense, voiceDraft) { mutableStateOf(expense?.expenseDate ?: voiceDraft?.date ?: LocalDate.now().toString()) }
    var paymentMethod by remember(expense) { mutableStateOf(expense?.paymentMethod.orEmpty()) }
    var installmentCount by remember(expense) { mutableStateOf(expense?.installmentCount?.toString() ?: "2") }
    var categoryId by remember(expense, categories, voiceDraft) {
        mutableStateOf(
            expense?.categoryId ?: if (voiceDraft != null) voiceDraft.categoryId.orEmpty()
            else categories.firstOrNull { !it.isArchived }?.id.orEmpty()
        )
    }
    var validation by remember { mutableStateOf("") }; val scope = rememberCoroutineScope()
    AlertDialog(onDismissRequest = onClose, title = { Text(if (expense != null) "Editar gasto" else if (voiceDraft != null) "Revise o gasto por voz" else "Novo gasto") }, text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 430.dp)) {
            item { OutlinedTextField(amount, { amount = sanitizeMoneyInput(it) }, label = { Text("Valor *") }, prefix = { Text("R$") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(title, { title = it }, label = { Text("Título *") }, modifier = Modifier.fillMaxWidth()) }
            item { Text("Categoria *", style = MaterialTheme.typography.labelMedium) }
            if (categories.none { !it.isArchived }) item { OutlinedButton(onClick = onCreateCategory, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Criar primeira categoria") } }
            else item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (voiceDraft != null && voiceDraft.categoryId == null) {
                        Text("Não identifiquei a categoria. Escolha uma para continuar.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFB54708))
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories.filter { !it.isArchived || it.id == expense?.categoryId }) {
                            category -> FilterChip(categoryId == category.id, { categoryId = category.id }, label = { Text(category.name + if (category.isArchived) " (arquivada)" else "") })
                        }
                    }
                }
            }
            item { DatePickerField(date, "Data *") { date = it } }
            item {
                var expanded by remember { mutableStateOf(false) }
                val paymentOptions = ExpensePaymentMethod.options +
                    if (expense?.paymentMethod == ExpensePaymentMethod.UNKNOWN) listOf(ExpensePaymentMethod.UNKNOWN) else emptyList()
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = if (paymentMethod.isBlank()) "" else ExpensePaymentMethod.label(paymentMethod),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Forma de pagamento *") },
                        placeholder = { Text("Selecione") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        paymentOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(ExpensePaymentMethod.label(option)) },
                                onClick = {
                                    paymentMethod = option
                                    if (option == ExpensePaymentMethod.CREDIT_INSTALLMENTS && installmentCount.toIntOrNull() !in 2..36) {
                                        installmentCount = "2"
                                    } else if (option != ExpensePaymentMethod.CREDIT_INSTALLMENTS) {
                                        installmentCount = "1"
                                    }
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
            if (paymentMethod == ExpensePaymentMethod.CREDIT_INSTALLMENTS) {
                item {
                    OutlinedTextField(
                        value = installmentCount,
                        onValueChange = { installmentCount = it.filter(Char::isDigit).take(2) },
                        label = { Text("Quantidade de parcelas *") },
                        supportingText = { Text("De 2 a 36 parcelas") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
            item { OutlinedTextField(description, { description = it }, label = { Text("Descrição") }, modifier = Modifier.fillMaxWidth(), minLines = 2) }
            if (validation.isNotBlank()) item { Text(validation, color = Color(0xFFB42318), style = MaterialTheme.typography.bodySmall) }
        }
    }, confirmButton = { TextButton(onClick = {
        val cents = amountToCents(amount)
        if (cents == null || cents <= 0) validation = "Informe um valor válido, positivo e com até duas casas decimais."
        else if (title.isBlank()) validation = "Informe o título da despesa."
        else if (categoryId.isBlank()) validation = "Selecione uma categoria."
        else if (paymentMethod.isBlank()) validation = "Selecione uma forma de pagamento."
        else if (paymentMethod == ExpensePaymentMethod.CREDIT_INSTALLMENTS && installmentCount.toIntOrNull() !in 2..36) validation = "Informe entre 2 e 36 parcelas."
        else scope.launch {
            val installments = if (paymentMethod == ExpensePaymentMethod.CREDIT_INSTALLMENTS) installmentCount.toInt() else 1
            val error = if (expense == null) viewModel.addExpense(categoryId, title, description, cents, date, paymentMethod, installments)
                else viewModel.updateExpense(expense.id, categoryId, title, description, cents, date, paymentMethod, installments)
            if (error == null) onClose() else validation = error
        }
    }) { Text(if (expense == null) "Salvar gasto" else "Salvar alterações") } }, dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } })
}

@Composable
fun CategoryDialog(category: CategoryEntity?, categories: List<CategoryEntity>, viewModel: FinanceViewModel, onClose: () -> Unit) {
    var name by remember(category) { mutableStateOf(category?.name ?: "") }
    val colors = listOf(
        "#00796B", "#D84315", "#5E35B1", "#1565C0", "#AD1457", "#558B2F",
        "#EF6C00", "#00838F", "#6D4C41", "#3949AB", "#C62828", "#2E7D32",
        "#7B1FA2", "#0277BD", "#9E6D00", "#455A64", "#00ACC1", "#F4511E",
        "#8E24AA", "#43A047", "#FB8C00", "#1E88E5", "#D81B60", "#546E7A"
    )
    var color by remember(category, categories) {
        mutableStateOf(
            category?.colorHex ?: colors.firstOrNull { candidate -> categories.none { it.colorHex.equals(candidate, true) } }
                ?: colors.first()
        )
    }
    var iconKey by remember(category) { mutableStateOf(category?.iconKey ?: "category") }
    var validation by remember { mutableStateOf("") }; val scope = rememberCoroutineScope()
    val icons = listOf(
        "category", "restaurant", "groceries", "fast_food", "coffee", "shopping",
        "transport", "bus", "fuel", "travel", "motorcycle", "home", "utilities",
        "repair", "health", "fitness", "pets", "leisure", "movies", "music",
        "education", "books", "phone", "internet", "work", "family", "clothing", "savings"
    )
    AlertDialog(onDismissRequest = onClose, title = { Text(if (category == null) "Nova categoria" else "Editar categoria") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Nome da categoria") }, modifier = Modifier.fillMaxWidth())
            Text("Ícone", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(icons) { key ->
                    IconButton(onClick = { iconKey = key }) {
                        Icon(categoryIcon(key), contentDescription = key, tint = if (iconKey == key) Primary else Color(0xFF667085))
                    }
                }
            }
            Text("Cor", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(colors) { hex -> Box(Modifier.size(42.dp).clip(CircleShape).background(categoryColor(hex)).clickable { color = hex }, contentAlignment = Alignment.Center) { if (color == hex) Icon(Icons.Default.Check, null, tint = Color.White) } } }
            if (validation.isNotBlank()) Text(validation, color = Color(0xFFB42318), style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = {
        if (name.isBlank()) validation = "Informe o nome da categoria."
        else scope.launch {
            val error = if (category == null) viewModel.addCategory(name, color, iconKey)
                else viewModel.updateCategory(category.id, name, color, iconKey)
            if (error == null) onClose() else validation = error
        }
    }) { Text("Salvar") } }, dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } })
}

private fun csvField(value: String): String = "\"${value.replace("\"", "\"\"")}\""

private fun createReportPdf(month: YearMonth, expenses: List<ExpenseEntity>, categories: List<CategoryEntity>): PdfDocument {
    val document = PdfDocument()
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; isFakeBoldText = true; color = android.graphics.Color.rgb(24, 58, 100) }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = android.graphics.Color.DKGRAY }
    val lines = buildList {
        add("Total de despesas: ${brl(expenses.sumOf { it.amountCents })}")
        add("Lançamentos: ${expenses.size}")
        val paymentTotals = expenses.groupBy { it.paymentMethod }.mapValues { it.value.sumOf { expense -> expense.amountCents } }
        val paymentCounts = expenses.groupBy { it.paymentMethod }.mapValues { it.value.size }
        val mostUsed = paymentCounts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { paymentTotals[it.key] ?: 0L }).firstOrNull()
        if (mostUsed != null) {
            add("Forma mais utilizada: ${ExpensePaymentMethod.label(mostUsed.key)} (${mostUsed.value} lançamentos)")
        }
        val busiestDays = expenses.groupBy { it.expenseDate }.mapValues { it.value.sumOf { expense -> expense.amountCents } }
            .entries.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenByDescending { it.key }).take(5)
        add("Dias que mais gastei:")
        busiestDays.forEach { add("${it.key}: ${brl(it.value)}") }
        add("")
        add("Por forma de pagamento:")
        paymentTotals.entries.sortedByDescending { it.value }.forEach {
            add("${ExpensePaymentMethod.label(it.key)}: ${brl(it.value)} (${paymentCounts[it.key] ?: 0} lançamentos)")
        }
        add("")
        add("Data | Título | Categoria | Forma | Valor")
        expenses.forEach { expense ->
            val category = categories.firstOrNull { it.id == expense.categoryId }?.name ?: "Sem categoria"
            val payment = ExpensePaymentMethod.label(expense.paymentMethod)
            val installments = if (expense.paymentMethod == ExpensePaymentMethod.CREDIT_INSTALLMENTS) " (${expense.installmentCount}x)" else ""
            add("${expense.expenseDate} | ${expense.title.take(48)} | ${category.take(24)} | ${payment}${installments} | ${brl(expense.amountCents)}")
        }
    }

    lines.chunked(48).ifEmpty { listOf(emptyList()) }.forEachIndexed { index, pageLines ->
        val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
        val canvas = page.canvas
        if (index == 0) {
            canvas.drawText("Relatório de despesas", 40f, 48f, titlePaint)
            canvas.drawText("${month.month.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("pt-BR"))} ${month.year}", 40f, 70f, bodyPaint)
        } else {
            canvas.drawText("Relatório de despesas (continuação)", 40f, 48f, titlePaint)
        }
        var y = 104f
        pageLines.forEach { line ->
            canvas.drawText(line.take(100), 40f, y, bodyPaint)
            y += 14f
        }
        document.finishPage(page)
    }
    return document
}
