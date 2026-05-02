package com.example.expenseapp

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.*

enum class NavScreen(val label: String, val icon: ImageVector) {
    PANEL("Panel", Icons.Default.Dashboard),
    TRANSACTIONS("İşlemler", Icons.Default.SwapVert),
    REPORTS("Raporlar", Icons.Default.PieChart),
    GRAPHS("Grafikler", Icons.Default.BarChart)
}

enum class ChartType {
    DONUT,
    PIE,
    BAR
}

data class Expense(val date: LocalDate, val place: String, val amount: Double)

enum class FilterType(val label: String) {
    DAILY("Bugün"),
    WEEKLY("Bu Hafta"),
    MONTHLY("Bu Ay"),
    YEARLY("Bu Yıl"),
    ALL("Tüm Zamanlar"),
    CUSTOM("Özel Tarih")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let { controller ->
            controller.hide(WindowInsetsCompat.Type.navigationBars())
            controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            val darkColors =
                    darkColorScheme(
                            primary = Color(0xFF6366F1),
                            secondary = Color(0xFF10B981),
                            tertiary = Color(0xFFF43F5E),
                            background = Color(0xFF0F172A),
                            surface = Color(0xFF1E293B),
                            onBackground = Color.White,
                            onSurface = Color.White,
                            primaryContainer = Color(0xFF312E81),
                            onPrimaryContainer = Color.White
                    )

            MaterialTheme(colorScheme = darkColors) { ExpenseAppScreen() }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun ExpenseAppScreen() {
        var expenses by remember { mutableStateOf<List<Expense>>(emptyList()) }
        var selectedFilter by remember { mutableStateOf(FilterType.ALL) }
        var referenceDate by remember { mutableStateOf(LocalDate.now()) }
        var currentScreen by remember { mutableStateOf(NavScreen.PANEL) }
        var searchQuery by remember { mutableStateOf("") }
        var reportsSearchQuery by remember { mutableStateOf("") }
        var selectedCategoryDetail by remember { mutableStateOf<String?>(null) }
        var showAllCategoriesSheet by remember { mutableStateOf(false) }
        var customDateRange by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
        var showCustomDateDialog by remember { mutableStateOf(false) }

        val filteredExpenses =
                remember(expenses, selectedFilter, referenceDate, customDateRange) {
                    when (selectedFilter) {
                        FilterType.DAILY -> expenses.filter { it.date == referenceDate }
                        FilterType.WEEKLY -> {
                            val startOfWeek =
                                    referenceDate.with(
                                            TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
                                    )
                            val endOfWeek = startOfWeek.plusDays(6)
                            expenses.filter {
                                !it.date.isBefore(startOfWeek) && !it.date.isAfter(endOfWeek)
                            }
                        }
                        FilterType.MONTHLY ->
                                expenses.filter {
                                    it.date.month == referenceDate.month &&
                                            it.date.year == referenceDate.year
                                }
                        FilterType.YEARLY -> expenses.filter { it.date.year == referenceDate.year }
                        FilterType.ALL -> expenses
                        FilterType.CUSTOM -> {
                            customDateRange?.let { (start, end) ->
                                expenses.filter {
                                    !it.date.isBefore(start) && !it.date.isAfter(end)
                                }
                            }
                                    ?: expenses
                        }
                    }
                }

        val topPlaces =
                remember(filteredExpenses) {
                    filteredExpenses
                            .groupBy { it.place }
                            .mapValues { it.value.sumOf { it.amount } }
                            .toList()
                            .sortedBy { it.second }
                }

        val launcher =
                rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.GetContent()
                ) { uri: Uri? ->
                    uri?.let {
                        val parsedExpenses = parseCsv(it)
                        expenses = parsedExpenses
                    }
                }

        Scaffold(
                modifier = Modifier.fillMaxSize().statusBarsPadding().imePadding(),
                floatingActionButton = {
                    FloatingActionButton(
                            onClick = { launcher.launch("*/*") },
                            containerColor = Color(0xFF6366F1),
                            contentColor = Color.White
                    ) { Icon(Icons.Default.UploadFile, contentDescription = null) }
                },
                bottomBar = {
                    Column(modifier = Modifier.background(Color(0xFF1E293B))) {
                        if (currentScreen == NavScreen.TRANSACTIONS ||
                                        currentScreen == NavScreen.REPORTS
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                OutlinedTextField(
                                        value =
                                                if (currentScreen == NavScreen.TRANSACTIONS)
                                                        searchQuery
                                                else reportsSearchQuery,
                                        onValueChange = {
                                            if (currentScreen == NavScreen.TRANSACTIONS)
                                                    searchQuery = it
                                            else reportsSearchQuery = it
                                        },
                                        modifier = Modifier.fillMaxWidth().height(52.dp),
                                        placeholder = {
                                            Text(
                                                    if (currentScreen == NavScreen.TRANSACTIONS)
                                                            "İşlem ara..."
                                                    else "Raporlarda ara...",
                                                    color = Color.Gray,
                                                    style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                    Icons.Default.Search,
                                                    contentDescription = null,
                                                    tint = Color.Gray,
                                                    modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        textStyle = MaterialTheme.typography.bodyMedium,
                                        colors =
                                                TextFieldDefaults.colors(
                                                        focusedContainerColor = Color(0xFF0F172A),
                                                        unfocusedContainerColor = Color(0xFF0F172A),
                                                        focusedIndicatorColor = Color(0xFF6366F1),
                                                        unfocusedIndicatorColor = Color.Transparent,
                                                        focusedTextColor = Color.White,
                                                        unfocusedTextColor = Color.White
                                                )
                                )
                            }
                        }
                        NavigationBar(
                                containerColor = Color(0xFF1E293B),
                                contentColor = Color.White,
                                tonalElevation = 0.dp,
                                modifier = Modifier.height(64.dp)
                        ) {
                            NavScreen.values().forEach { screen ->
                                NavigationBarItem(
                                        selected = currentScreen == screen,
                                        onClick = { currentScreen = screen },
                                        icon = {
                                            Icon(
                                                    screen.icon,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                    screen.label,
                                                    style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors =
                                                NavigationBarItemDefaults.colors(
                                                        selectedIconColor = Color.White,
                                                        unselectedIconColor = Color.Gray,
                                                        indicatorColor =
                                                                Color(0xFF6366F1).copy(alpha = 0.2f)
                                                )
                                )
                            }
                        }
                    }
                }
        ) { paddingValues ->
            Surface(
                    modifier = Modifier.fillMaxSize().padding(paddingValues),
                    color = Color(0xFF0F172A)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        DropdownFilter(
                                selectedFilter = selectedFilter,
                                referenceDate = referenceDate,
                                customDateRange = customDateRange,
                                onFilterSelected = {
                                    if (it == FilterType.CUSTOM) {
                                        showCustomDateDialog = true
                                    } else {
                                        selectedFilter = it
                                    }
                                },
                                onDateChange = { referenceDate = it }
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        if (expenses.isEmpty()) {
                            EmptyState()
                        } else {
                            when (currentScreen) {
                                NavScreen.PANEL -> PanelScreen(expenses = filteredExpenses)
                                NavScreen.TRANSACTIONS ->
                                        TransactionsScreen(
                                                filteredExpenses,
                                                searchQuery,
                                                onSearchQueryChange = { searchQuery = it }
                                        )
                                NavScreen.REPORTS ->
                                        ReportsScreen(
                                                expenses = filteredExpenses,
                                                searchQuery = reportsSearchQuery,
                                                onSearchQueryChange = { reportsSearchQuery = it },
                                                onCategoryClick = { selectedCategoryDetail = it },
                                                onSeeAllClick = { showAllCategoriesSheet = true },
                                                selectedFilter = selectedFilter,
                                                referenceDate = referenceDate,
                                                customDateRange = customDateRange
                                        )
                                NavScreen.GRAPHS -> GraphsScreen(filteredExpenses, topPlaces)
                            }
                        }
                    }
                }
            }
        }

        if (showCustomDateDialog) {
            CustomDateRangePickerDialog(
                    onDismiss = { showCustomDateDialog = false },
                    onRangeSelected = {
                        customDateRange = it
                        selectedFilter = FilterType.CUSTOM
                    }
            )
        }

        if (selectedCategoryDetail != null) {
            CategoryDetailSheet(
                    category = selectedCategoryDetail!!,
                    expenses = filteredExpenses, // Use filteredExpenses instead of all expenses
                    onDismiss = { selectedCategoryDetail = null }
            )
        }

        if (showAllCategoriesSheet) {
            AllCategoriesSheet(
                    topPlaces = topPlaces,
                    onCategoryClick = {
                        selectedCategoryDetail = it
                        showAllCategoriesSheet = false
                    },
                    onDismiss = { showAllCategoriesSheet = false }
            )
        }
    }

    @Composable
    fun PanelScreen(expenses: List<Expense>) {
        LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
        ) { item { DashboardSummary(expenses) } }
    }

    @Composable
    fun TransactionsScreen(
            expenses: List<Expense>,
            searchQuery: String,
            onSearchQueryChange: (String) -> Unit
    ) {
        val sortedExpenses =
                remember(expenses, searchQuery) {
                    expenses
                            .filter { it.place.contains(searchQuery, ignoreCase = true) }
                            .sortedByDescending { it.date }
                }

        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(sortedExpenses) { exp -> ModernExpenseItem(exp) }
            }
        }
    }

    @Composable
    fun ReportsScreen(
            expenses: List<Expense>,
            searchQuery: String,
            onSearchQueryChange: (String) -> Unit,
            onCategoryClick: (String) -> Unit,
            onSeeAllClick: () -> Unit,
            selectedFilter: FilterType,
            referenceDate: LocalDate,
            customDateRange: Pair<LocalDate, LocalDate>?
    ) {
        val filteredExpenses =
                remember(expenses, searchQuery) {
                    expenses.filter { it.place.contains(searchQuery, ignoreCase = true) }
                }

        val totalSpending = filteredExpenses.filter { it.amount < 0 }.sumOf { it.amount }
        val transactionCount = filteredExpenses.size

        val daysCount =
                remember(selectedFilter, referenceDate, customDateRange, expenses) {
                    when (selectedFilter) {
                        FilterType.DAILY -> 1L
                        FilterType.WEEKLY -> 7L
                        FilterType.MONTHLY -> referenceDate.lengthOfMonth().toLong()
                        FilterType.YEARLY -> referenceDate.lengthOfYear().toLong()
                        FilterType.CUSTOM -> {
                            customDateRange?.let { (start, end) ->
                                java.time.temporal.ChronoUnit.DAYS
                                        .between(start, end)
                                        .coerceAtLeast(0) + 1
                            }
                                    ?: 30L
                        }
                        FilterType.ALL -> {
                            if (expenses.isNotEmpty()) {
                                val minDate = expenses.minOf { it.date }
                                val maxDate = expenses.maxOf { it.date }
                                java.time.temporal.ChronoUnit.DAYS
                                        .between(minDate, maxDate)
                                        .coerceAtLeast(0) + 1
                            } else 30L
                        }
                    }
                }

        val dailyAverage = if (daysCount > 0) totalSpending / daysCount else 0.0

        val topSpendingPlaces =
                remember(filteredExpenses) {
                    filteredExpenses
                            .filter { it.amount < 0 }
                            .groupBy { it.place }
                            .mapValues { it.value.sumOf { it.amount } }
                            .toList()
                            .sortedBy { it.second }
                }

        LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ReportStatCard(
                            "Toplam Harcama",
                            totalSpending,
                            Color(0xFFF43F5E),
                            Icons.Default.TrendingDown,
                            Modifier.weight(1f)
                    )
                    ReportStatCard(
                            "Günlük Ortalama",
                            dailyAverage,
                            Color(0xFFF59E0B),
                            Icons.Default.CalendarToday,
                            Modifier.weight(1f)
                    )
                }
            }
            item {
                ReportStatCard(
                        "İşlem Sayısı",
                        transactionCount.toDouble(),
                        Color(0xFF06B6D4),
                        Icons.Default.Receipt,
                        Modifier.fillMaxWidth()
                )
            }

            item {
                val maxSpending = topSpendingPlaces.maxOfOrNull { Math.abs(it.second) } ?: 1.0
                DashboardCard("En Çok Harcanan Yerler") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        topSpendingPlaces.take(5).forEachIndexed { index, (place, total) ->
                            PremiumSpendingItem(
                                    place = place,
                                    amount = total,
                                    color = getChartColor(index),
                                    percentage = (Math.abs(total) / maxSpending).toFloat(),
                                    modifier = Modifier.clickable { onCategoryClick(place) }
                            )
                        }

                        if (topSpendingPlaces.size > 5) {
                            Text(
                                    "Daha Fazla...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color(0xFF6366F1),
                                    fontWeight = FontWeight.Bold,
                                    modifier =
                                            Modifier.padding(top = 8.dp).clickable {
                                                onSeeAllClick()
                                            }
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun ReportStatCard(
            label: String,
            value: Double,
            accentColor: Color,
            icon: ImageVector,
            modifier: Modifier
    ) {
        Card(
                modifier = modifier,
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Icon(
                        icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                Text(
                        if (label == "İşlem Sayısı") "${value.toInt()}"
                        else "${"%.2f".format(value)} ₺",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                )
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun CategoryDetailSheet(category: String, expenses: List<Expense>, onDismiss: () -> Unit) {
        val categoryExpenses =
                remember(category, expenses) {
                    // Sort by date descending (newest first)
                    expenses.filter { it.place == category }.sortedByDescending { it.date }
                }
        val totalSpent = categoryExpenses.sumOf { it.amount }
        val totalOverall = expenses.filter { it.amount < 0 }.sumOf { it.amount }
        val percentage = if (totalOverall < 0) (totalSpent / totalOverall) * 100 else 0.0

        ModalBottomSheet(
                onDismissRequest = onDismiss,
                containerColor = Color(0xFF1E293B),
                dragHandle = { BottomSheetDefaults.DragHandle(color = Color.Gray) }
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(24.dp).navigationBarsPadding()) {
                Text(
                        category,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                )
                Text("Kategori Analizi", color = Color(0xFF6366F1), fontWeight = FontWeight.Bold)

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                            shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                    "Toplam",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.Gray
                            )
                            Text(
                                    "${"%.2f".format(totalSpent)} ₺",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                            )
                        }
                    }
                    Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                            shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                    "Pay",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.Gray
                            )
                            Text(
                                    "%${"%.1f".format(percentage)}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF10B981)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                Text(
                        "İşlem Geçmişi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                )
                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                    items(categoryExpenses) { exp ->
                        ModernExpenseItem(exp)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun AllCategoriesSheet(
            topPlaces: List<Pair<String, Double>>,
            onCategoryClick: (String) -> Unit,
            onDismiss: () -> Unit
    ) {
        ModalBottomSheet(
                onDismissRequest = onDismiss,
                containerColor = Color(0xFF1E293B),
                dragHandle = { BottomSheetDefaults.DragHandle(color = Color.Gray) }
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(24.dp).navigationBarsPadding()) {
                Text(
                        "Tüm Kategoriler",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                )
                Spacer(modifier = Modifier.height(16.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(topPlaces.size) { index ->
                        val (place, amount) = topPlaces[index]
                        val cleanPlace =
                                remember(place) {
                                    place.replace(Regex("[^\\p{L}\\p{N}\\s/-]"), "")
                                            .replace(Regex("\\s+"), " ")
                                            .trim()
                                }

                        Column(
                                modifier =
                                        Modifier.fillMaxWidth().clickable { onCategoryClick(place) }
                        ) {
                            Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                            modifier =
                                                    Modifier.size(8.dp)
                                                            .background(
                                                                    getChartColor(index),
                                                                    CircleShape
                                                            )
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                            text = cleanPlace,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                        text = "${"%.2f".format(amount)} ₺",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        textAlign = TextAlign.End
                                )
                            }
                            Divider(color = Color.Gray.copy(alpha = 0.1f))
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun DashboardSummary(expenses: List<Expense>) {
        val totalExpense = expenses.filter { it.amount < 0 }.sumOf { it.amount }
        val totalIncome = expenses.filter { it.amount > 0 }.sumOf { it.amount }
        val balance = totalIncome + totalExpense

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryStatCard("Toplam Gelir", totalIncome, Color(0xFF10B981), Modifier.fillMaxWidth())
            SummaryStatCard(
                    "Toplam Gider",
                    totalExpense,
                    Color(0xFFF43F5E),
                    Modifier.fillMaxWidth()
            )
            SummaryStatCard(
                    "Net Bakiye",
                    balance,
                    if (balance >= 0) Color(0xFF6366F1) else Color(0xFFF43F5E),
                    Modifier.fillMaxWidth()
            )
        }
    }

    @Composable
    fun SummaryStatCard(label: String, amount: Double, accentColor: Color, modifier: Modifier) {
        Card(
                modifier = modifier,
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Box(
                        modifier =
                                Modifier.size(32.dp)
                                        .background(
                                                accentColor.copy(alpha = 0.2f),
                                                RoundedCornerShape(8.dp)
                                        ),
                        contentAlignment = Alignment.Center
                ) {
                    Icon(
                            imageVector =
                                    if (amount >= 0) Icons.Default.Add else Icons.Default.List,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                Text(
                        "${"%.2f".format(amount)} ₺",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                )
            }
        }
    }

    @Composable
    fun DashboardCard(title: String, content: @Composable () -> Unit) {
        Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(16.dp))
                content()
            }
        }
    }

    @Composable
    fun GraphsScreen(expenses: List<Expense>, topPlaces: List<Pair<String, Double>>) {
        var chartType by remember { mutableStateOf(ChartType.DONUT) }

        LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                DashboardCard("Grafik Görünümü") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .background(
                                                        Color(0xFF0F172A),
                                                        RoundedCornerShape(12.dp)
                                                )
                                                .padding(4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            ChartTypeButton(
                                    "Halka",
                                    Icons.Default.DonutSmall,
                                    chartType == ChartType.DONUT
                            ) { chartType = ChartType.DONUT }
                            ChartTypeButton(
                                    "Pasta",
                                    Icons.Default.PieChart,
                                    chartType == ChartType.PIE
                            ) { chartType = ChartType.PIE }
                            ChartTypeButton(
                                    "Çubuk",
                                    Icons.Default.BarChart,
                                    chartType == ChartType.BAR
                            ) { chartType = ChartType.BAR }
                        }

                        Spacer(modifier = Modifier.height(32.dp))

                        Box(modifier = Modifier.size(250.dp)) {
                            when (chartType) {
                                ChartType.DONUT -> DonutChart(topPlaces, isPie = false)
                                ChartType.PIE -> DonutChart(topPlaces, isPie = true)
                                ChartType.BAR -> BarChart(topPlaces)
                            }
                        }
                    }
                }
            }

            item {
                DashboardCard("Kategori Listesi") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        topPlaces.forEachIndexed { index, (place, amount) ->
                            Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                            modifier =
                                                    Modifier.size(10.dp)
                                                            .background(
                                                                    getChartColor(index),
                                                                    CircleShape
                                                            )
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(place, color = Color.White)
                                }
                                Text(
                                        "${"%.2f".format(amount)} ₺",
                                        fontWeight = FontWeight.Bold,
                                        color = Color.LightGray
                                )
                            }
                            Divider(color = Color.Gray.copy(alpha = 0.1f))
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun ChartTypeButton(
            label: String,
            icon: ImageVector,
            isSelected: Boolean,
            onClick: () -> Unit
    ) {
        IconButton(
                onClick = onClick,
                modifier =
                        Modifier.background(
                                        if (isSelected) Color(0xFF6366F1) else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                        icon,
                        contentDescription = null,
                        tint = if (isSelected) Color.White else Color.Gray
                )
                if (isSelected) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    @Composable
    fun BarChart(data: List<Pair<String, Double>>) {
        val maxVal = data.maxOfOrNull { Math.abs(it.second) } ?: 1.0
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barWidth = size.width / (data.size * 2f)
            data.forEachIndexed { index, (_, value) ->
                val barHeight = (Math.abs(value) / maxVal).toFloat() * size.height
                drawRect(
                        color = getChartColor(index),
                        topLeft =
                                androidx.compose.ui.geometry.Offset(
                                        x = index * barWidth * 2f + barWidth / 2f,
                                        y = size.height - barHeight
                                ),
                        size = androidx.compose.ui.geometry.Size(barWidth, barHeight)
                )
            }
        }
    }

    @Composable
    fun DonutChart(data: List<Pair<String, Double>>, isPie: Boolean = false) {
        val total = data.sumOf { Math.abs(it.second) }
        Canvas(modifier = Modifier.fillMaxSize()) {
            var startAngle = -90f
            data.forEachIndexed { index, (_, value) ->
                val sweepAngle = (Math.abs(value) / total).toFloat() * 360f
                drawArc(
                        color = getChartColor(index),
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = isPie,
                        style =
                                if (isPie) androidx.compose.ui.graphics.drawscope.Fill
                                else androidx.compose.ui.graphics.drawscope.Stroke(width = 50f)
                )
                startAngle += sweepAngle
            }
        }
    }

    @Composable
    fun LegendItem(label: String, color: Color, onClick: () -> Unit = {}) {
        Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 4.dp)
        ) {
            Box(modifier = Modifier.size(12.dp).background(color, RoundedCornerShape(2.dp)))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    color = Color.LightGray
            )
        }
    }

    @Composable
    fun PremiumSpendingItem(
            place: String,
            amount: Double,
            color: Color,
            percentage: Float,
            modifier: Modifier = Modifier
    ) {
        val cleanPlace =
                remember(place) {
                    place.replace(
                                    Regex("[^\\p{L}\\p{N}\\s/-]"),
                                    ""
                            ) // Remove non-alphanumeric except / and -
                            .replace(Regex("\\s+"), " ")
                            .trim()
                }
        Column(modifier = modifier.fillMaxWidth()) {
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(6.dp).background(color, CircleShape))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                            text = cleanPlace,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                        text = "${"%.2f".format(amount)} ₺",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = color,
                        textAlign = TextAlign.End,
                        maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                    modifier =
                            Modifier.fillMaxWidth()
                                    .height(4.dp)
                                    .background(
                                            Color.Gray.copy(alpha = 0.1f),
                                            RoundedCornerShape(2.dp)
                                    )
            ) {
                Box(
                        modifier =
                                Modifier.fillMaxWidth(percentage.coerceIn(0f, 1f))
                                        .height(4.dp)
                                        .background(color, RoundedCornerShape(2.dp))
                )
            }
        }
    }

    fun getChartColor(index: Int): Color {
        val colors =
                listOf(
                        Color(0xFF6366F1),
                        Color(0xFF10B981),
                        Color(0xFFF59E0B),
                        Color(0xFFF43F5E),
                        Color(0xFF8B5CF6),
                        Color(0xFF06B6D4)
                )
        return colors[index % colors.size]
    }

    @Composable
    fun ModernExpenseItem(exp: Expense) {
        val dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("tr"))
        Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor = Color(0xFF1E293B).copy(alpha = 0.5f)
                        )
        ) {
            Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(exp.place, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(
                            exp.date.format(dateFormatter),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                    )
                }
                Text(
                        "${if (exp.amount > 0) "+" else ""}${"%.2f".format(exp.amount)} ₺",
                        fontWeight = FontWeight.Black,
                        color = if (exp.amount < 0) Color(0xFFF43F5E) else Color(0xFF10B981)
                )
            }
        }
    }

    @Composable
    fun DropdownFilter(
            selectedFilter: FilterType,
            referenceDate: LocalDate,
            customDateRange: Pair<LocalDate, LocalDate>?,
            onFilterSelected: (FilterType) -> Unit,
            onDateChange: (LocalDate) -> Unit
    ) {
        var expanded by remember { mutableStateOf(false) }

        val rangeLabel =
                when (selectedFilter) {
                    FilterType.DAILY ->
                            referenceDate.format(
                                    DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale("tr"))
                            )
                    FilterType.WEEKLY -> {
                        val start =
                                referenceDate.with(
                                        java.time.temporal.TemporalAdjusters.previousOrSame(
                                                java.time.DayOfWeek.MONDAY
                                        )
                                )
                        val end = start.plusDays(6)
                        "${start.format(DateTimeFormatter.ofPattern("dd MMM", Locale("tr")))} - ${end.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("tr")))}"
                    }
                    FilterType.MONTHLY ->
                            referenceDate.format(
                                    DateTimeFormatter.ofPattern("MMMM yyyy", Locale("tr"))
                            )
                    FilterType.YEARLY ->
                            referenceDate.format(DateTimeFormatter.ofPattern("yyyy", Locale("tr")))
                    FilterType.CUSTOM -> {
                        customDateRange?.let { (start, end) ->
                            "${start.format(DateTimeFormatter.ofPattern("dd MMM", Locale("tr")))} - ${end.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("tr")))}"
                        }
                                ?: "Tarih Seç"
                    }
                    else -> selectedFilter.label
                }

        Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
        ) {
            if (selectedFilter != FilterType.ALL && selectedFilter != FilterType.CUSTOM) {
                IconButton(
                        onClick = {
                            onDateChange(
                                    when (selectedFilter) {
                                        FilterType.DAILY -> referenceDate.minusDays(1)
                                        FilterType.WEEKLY -> referenceDate.minusWeeks(1)
                                        FilterType.MONTHLY -> referenceDate.minusMonths(1)
                                        FilterType.YEARLY -> referenceDate.minusYears(1)
                                        else -> referenceDate
                                    }
                            )
                        },
                        modifier = Modifier.background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                ) {
                    Icon(
                            Icons.Default.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
            }

            Box {
                Surface(
                        onClick = { expanded = true },
                        modifier = Modifier.height(44.dp).widthIn(min = 180.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Transparent,
                        border = BorderStroke(2.dp, Color(0xFF6366F1).copy(alpha = 0.5f))
                ) {
                    Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                                text =
                                        if (selectedFilter == FilterType.ALL ||
                                                        selectedFilter == FilterType.CUSTOM
                                        )
                                                selectedFilter.label
                                        else rangeLabel,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Color.Gray,
                                modifier = Modifier.size(20.dp)
                        )
                    }
                }

                DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.background(Color(0xFF1E293B))
                ) {
                    FilterType.values().forEach { filter ->
                        DropdownMenuItem(
                                text = {
                                    Text(
                                            filter.label,
                                            color =
                                                    if (selectedFilter == filter) Color(0xFF6366F1)
                                                    else Color.White
                                    )
                                },
                                onClick = {
                                    onFilterSelected(filter)
                                    expanded = false
                                }
                        )
                    }
                }
            }

            if (selectedFilter != FilterType.ALL && selectedFilter != FilterType.CUSTOM) {
                Spacer(modifier = Modifier.width(12.dp))
                IconButton(
                        onClick = {
                            onDateChange(
                                    when (selectedFilter) {
                                        FilterType.DAILY -> referenceDate.plusDays(1)
                                        FilterType.WEEKLY -> referenceDate.plusWeeks(1)
                                        FilterType.MONTHLY -> referenceDate.plusMonths(1)
                                        FilterType.YEARLY -> referenceDate.plusYears(1)
                                        else -> referenceDate
                                    }
                            )
                        },
                        modifier = Modifier.background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                ) {
                    Icon(
                            Icons.Default.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color.White
                    )
                }
            }
        }
    }

    @Composable
    fun EmptyState() {
        Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                    Icons.Default.UploadFile,
                    contentDescription = null,
                    modifier = Modifier.size(100.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                    "Henüz Veri Yok",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                    "Harcamalarınızı görmek için bankanızdan aldığınız CSV dosyasını yükleyin.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun CustomDateRangePickerDialog(
            onDismiss: () -> Unit,
            onRangeSelected: (Pair<LocalDate, LocalDate>) -> Unit
    ) {
        val state = rememberDateRangePickerState()
        DatePickerDialog(
                onDismissRequest = onDismiss,
                confirmButton = {
                    TextButton(
                            onClick = {
                                val start =
                                        state.selectedStartDateMillis?.let {
                                            java.time.Instant.ofEpochMilli(it)
                                                    .atZone(java.time.ZoneId.of("UTC"))
                                                    .toLocalDate()
                                        }
                                val end =
                                        state.selectedEndDateMillis?.let {
                                            java.time.Instant.ofEpochMilli(it)
                                                    .atZone(java.time.ZoneId.of("UTC"))
                                                    .toLocalDate()
                                        }
                                if (start != null && end != null) {
                                    onRangeSelected(start to end)
                                    onDismiss()
                                }
                            }
                    ) { Text("Tamam") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("İptal") } },
                colors =
                        DatePickerDefaults.colors(
                                containerColor = Color(0xFF1E293B),
                                titleContentColor = Color.White,
                                headlineContentColor = Color.White,
                                selectedDayContainerColor = Color(0xFF6366F1),
                                todayContentColor = Color(0xFF6366F1)
                        )
        ) {
            DateRangePicker(
                    state = state,
                    modifier = Modifier.weight(1f),
                    title = {
                        Text(
                                "Tarih Aralığı Seçin",
                                modifier = Modifier.padding(16.dp),
                                color = Color.White
                        )
                    },
                    headline = {
                        Text("Aralık Seçin", modifier = Modifier.padding(16.dp), color = Color.Gray)
                    },
                    showModeToggle = false,
                    colors =
                            DatePickerDefaults.colors(
                                    containerColor = Color(0xFF1E293B),
                                    titleContentColor = Color.White,
                                    headlineContentColor = Color.White,
                                    dayContentColor = Color.White,
                                    selectedDayContainerColor = Color(0xFF6366F1),
                                    todayContentColor = Color(0xFF6366F1)
                            )
            )
        }
    }

    private fun formatMerchantName(name: String): String {
        var result = name
            .replace("\uFFFD", "") // Bozuk karakterleri kaldır
            .replace(";", "")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Önce Title Case yapalım ki standart bir formatımız olsun
        result = result.split(" ").joinToString(" ") { word ->
            word.lowercase(Locale("tr")).replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale("tr")) else it.toString()
            }
        }

        // Özel düzeltmeler (Title Case sonrası)
        val corrections = mapOf(
            "Iyzco" to "Iyzico",
            "Iyzico" to "Iyzico",
            "Muhendislik" to "Mühendislik",
            "Muhendslk" to "Mühendislik",
            "Bim" to "BİM",
            "A101" to "A101",
            "Sok" to "Şok",
            "Migros" to "Migros",
            "Carrefour" to "Carrefour",
            "Shell" to "Shell",
            "Opet" to "Opet",
            "Akbank" to "Akbank"
        )

        corrections.forEach { (old, new) ->
            if (result.contains(old, ignoreCase = true)) {
                result = result.replace(Regex(old, RegexOption.IGNORE_CASE), new)
            }
        }

        return result
    }

    private fun parseCsv(uri: Uri): List<Expense> {
        val allEncodings = listOf("UTF-8", "Windows-1254", "ISO-8859-9", "ISO-8859-1")
        // Tarihle mi başlıyor diye test etmek için, örn: 2026-04-01-10... veya 2026-04-01
        val startWithDateRegex = Regex("^(\\d{4}-\\d{2}-\\d{2}|\\d{2}\\.\\d{2}\\.\\d{4})")

        for (encoding in allEncodings) {
            val list = mutableListOf<Expense>()
            try {
                val inputStream = contentResolver.openInputStream(uri) ?: continue
                val content = inputStream.bufferedReader(charset(encoding)).readText()
                inputStream.close()

                content.lines().forEach { line ->
                    val trimmedLine = line.trim()
                    
                    // Sadece tarihle başlayan (ve dolayısıyla geçerli işlem olan) satırları alıyoruz
                    // Yukarıda bahsettiğiniz gereksiz Akbank başlığı, IBAN, Kullanılabilir Bakiye, vs. hepsi otomatik eleniyor.
                    if (!startWithDateRegex.containsMatchIn(trimmedLine)) {
                        return@forEach
                    }
                    
                    val delimiter = if (trimmedLine.count { it == ';' } >= 3) ';' else if (trimmedLine.count { it == '\t' } >= 3) '\t' else ','
                    val tokens = trimmedLine.split(delimiter).map { it.trim() }
                    
                    // Eğer satırda yeterli sütun yoksa girmeyelim
                    if (tokens.size < 4) return@forEach

                    // 1. Kısım: Tarih (tokens[0]) -> Örn: 2026-04-28-09.19.16.693673
                    val dateStrMatch = startWithDateRegex.find(tokens[0])
                    val foundDate = if (dateStrMatch != null) {
                        try {
                            val ds = dateStrMatch.value // 2026-04-28
                            if (ds.contains("-")) LocalDate.parse(ds) else LocalDate.parse(ds, DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                        } catch (e: Exception) { null }
                    } else null

                    // 2. Kısım: İşlem Tutarı
                    // Eğer virgülle ayrılmışsa, tokens[1] "-1.193", tokens[2] "00 TL" şeklinde bölünmüş olabilir...
                    // Bu yüzden tutarı güvenli şekilde ayrıştıracağız.
                    val rawAmount: String
                    var placeIndex = 3
                    
                    if (delimiter == ',') {
                        // Eğer rakam virgülle bölünmüşse (örn "-1.193,00 TL"), tokens[1]="-1.193", tokens[2]="00 TL"
                        // Bakiye tokens[3]="-30.833", tokens[4]="16 TL" gibi gidiyor demektir.
                        // Açıklama ise en sağda kalır.
                        rawAmount = tokens[1] + "," + (if (tokens.size > 2) tokens[2] else "00")
                        
                        // Açıklamayı bulmak için TL vs. geçen tüm indeksleri atlayıp metni en sondan bulalım
                        placeIndex = tokens.indexOfLast { !it.contains("TL", ignoreCase = true) && !it.matches(Regex(".*[0-9.,]+.*")) }
                        if (placeIndex <= 2) {
                             placeIndex = tokens.size - 1
                        }
                    } else {
                        rawAmount = tokens[1]
                    }
                    
                    val parsedAmount = rawAmount.replace(Regex("[^0-9,-]"), "").replace(",", ".").toDoubleOrNull()
                    
                    // 3. Kısım: Bakiye -> TAMAMEN YOK SAYIYORUZ.
                    
                    // 4. Kısım: Açıklama / İşlem Başlığı
                    if (foundDate != null && parsedAmount != null) {
                        var place = if (delimiter == ',') {
                            // Virgülle parçalandıysa açıklama genelde en sağdadır
                            tokens.drop(placeIndex).joinToString(",").replace(Regex("\\s+"), " ").trim()
                        } else {
                            // Noktalı virgülle veya sekmeyle düzgün ayrılmışsa her zaman 3. indekstir
                            tokens.getOrNull(3)?.trim() ?: "İşlem"
                        }
                        
                        if (place.isEmpty() || place.contains("TL", true)) {
                            place = "İşlem"
                        } else {
                            // Cihaza ve CSV encodingine göre uymayan özel Türkçe karakterleri düzelt
                            place = formatMerchantName(place)
                        }
                            
                        list.add(Expense(foundDate, place, parsedAmount))
                    }
                }
                
                // Bu encoding ile sorunsuz ayrıştırdıysak bitir ve döndür
                if (list.isNotEmpty()) {
                    return list
                }
            } catch (e: Exception) {}
        }
        return emptyList()
    }
}
