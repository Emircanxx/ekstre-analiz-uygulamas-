package com.example.expenseapp

import android.content.Intent
import androidx.lifecycle.lifecycleScope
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
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.isSystemInDarkTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.*

// Alt gezinme çubuğundaki (Bottom Navigation) sekmeleri tanımladığımız yapı
enum class NavScreen(val label: String, val icon: ImageVector) {
    PANEL("Panel", Icons.Default.Dashboard),
    TRANSACTIONS("İşlemler", Icons.Default.SwapVert),
    REPORTS("Raporlar", Icons.Default.PieChart)
}

// Veritabanındaki 'expenses' (harcamalar) tablosunu temsil eden Veri Sınıfı (Entity)
@Entity(tableName = "expenses")
data class Expense(
        @PrimaryKey(autoGenerate = true) val id: Int = 0, // Otomatik artan benzersiz kimlik
        val date: LocalDateTime, // İşlemin yapıldığı tarih ve saat
        val place: String, // İşlemin yapıldığı yer/açıklama
        val amount: Double // Harcama veya gelir miktarı
)

// Room veritabanının tarihleri (LocalDateTime) String olarak kaydedip, okurken tekrar tarihe çevirebilmesi için dönüştürücü
class Converters {
    @TypeConverter
    fun fromTimestamp(value: String?): LocalDateTime? {
        return value?.let { LocalDateTime.parse(it) }
    }

    @TypeConverter
    fun dateToTimestamp(date: LocalDateTime?): String? {
        return date?.toString()
    }
}

// Veritabanı işlemleri (Okuma, Ekleme, Silme, Güncelleme) için Veri Erişim Nesnesi (Data Access Object - DAO)
@Dao
interface ExpenseDao {
    // Tüm harcamaları tarihe göre azalan (en yeni en üstte) şekilde getirir
    @Query("SELECT * FROM expenses ORDER BY date DESC")
    fun getAll(): Flow<List<Expense>>

    // Birden fazla harcama kaydını aynı anda veritabanına ekler
    @Insert
    suspend fun insertAll(expenses: List<Expense>)

    // Veritabanındaki tüm harcamaları siler
    @Query("DELETE FROM expenses")
    suspend fun deleteAll()

    // Belirli bir ID'ye sahip harcamayı siler
    @Query("DELETE FROM expenses WHERE id = :expenseId")
    suspend fun deleteById(expenseId: Int)

    // Var olan bir harcamayı günceller
    @Update
    suspend fun update(expense: Expense)
}

// Uygulamamızın Room Veritabanı Sınıfı
@Database(entities = [Expense::class], version = 2)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao

    companion object {
        // Veritabanı örneğinin sadece bir kere oluşturulmasını (Singleton) sağlar
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: android.content.Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                        context.applicationContext,
                        AppDatabase::class.java,
                        "expense_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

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

        handleSharedIntent(intent)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let { controller ->
            controller.hide(WindowInsetsCompat.Type.navigationBars())
            controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            val isDarkTheme = isSystemInDarkTheme()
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
                            onPrimaryContainer = Color.White,
                            surfaceVariant = Color(0xFF1E293B).copy(alpha = 0.5f),
                            onSurfaceVariant = Color.Gray
                    )

            val lightColors =
                    lightColorScheme(
                            primary = Color(0xFF6366F1),
                            secondary = Color(0xFF10B981),
                            tertiary = Color(0xFFF43F5E),
                            background = Color(0xFFF8FAFC),
                            surface = Color.White,
                            onBackground = Color(0xFF0F172A),
                            onSurface = Color(0xFF0F172A),
                            primaryContainer = Color(0xFFE0E7FF),
                            onPrimaryContainer = Color(0xFF312E81),
                            surfaceVariant = Color(0xFFF1F5F9),
                            onSurfaceVariant = Color.DarkGray
                    )

            val colors = if (isDarkTheme) darkColors else lightColors

            val db = AppDatabase.getDatabase(this)
            val dao = db.expenseDao()

            MaterialTheme(colorScheme = colors) { ExpenseAppScreen(dao) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSharedIntent(intent)
    }

    // Dışarıdan paylaşılan bir dosya (örn. WhatsApp veya Banka ekstresi) uygulamaya gönderildiğinde çalışan fonksiyon
    private fun handleSharedIntent(intent: Intent?) {
        // Eğer gelen işlemin türü bir "Ekle/Gönder" (ACTION_SEND) türüyse
        if (intent?.action == Intent.ACTION_SEND) {
            val type = intent.type
            if (type != null) {
                // Tiramisu (Android 13) ve üstü için yeni, diğerleri için eski yöntemle dosya URI'sini (adresini) al
                val sharedUri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                }
                
                // Eğer geçerli bir dosya geldiyse
                if (sharedUri != null) {
                    lifecycleScope.launch {
                        val db = AppDatabase.getDatabase(this@MainActivity)
                        val dao = db.expenseDao()
                        
                        try {
                            // Gelen CSV dosyasını çözümle (parse et)
                            val parsedExpenses = parseCsv(sharedUri)
                            // Veritabanındaki eski kayıtları al
                            val existingExpenses = dao.getAll().first()
                            
                            // Yeni eklenen verilerin sadece veritabanında "olmayanlarını" al (Tekrarları önlemek için)
                            val newUniqueExpenses = parsedExpenses.filter { parsed ->
                                !existingExpenses.any { existing -> 
                                    existing.date == parsed.date && existing.amount == parsed.amount 
                                }
                            }
                            // Kendi içinde de aynı olan verileri engellemek adına ayıkla
                            val distinctNewExpenses = newUniqueExpenses.distinctBy { it.date to it.amount }

                            // Eğer eklenecek yeni ve benzersiz harcamalar varsa bunları veritabanına kaydet
                            if (distinctNewExpenses.isNotEmpty()) {
                                dao.insertAll(distinctNewExpenses)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            }
        }
    }

    // Uygulamanın ana ekranının ve durumlarının tutulduğu asıl Composable bileşen
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun ExpenseAppScreen(dao: ExpenseDao) {
        val coroutineScope = rememberCoroutineScope()
        // Veritabanındaki harcamaları "canlı" bir liste (State) olarak dinler. Değişiklik anında ekran güncellenir.
        val expenses by dao.getAll().collectAsState(initial = emptyList())
        
        // Ekrandaki anlık durumları (Filtre, seçilen tarih, metin araması vs.) hafızada (remember) tutarız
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
                        FilterType.DAILY -> expenses.filter { it.date.toLocalDate() == referenceDate }
                        FilterType.WEEKLY -> {
                            val startOfWeek =
                                    referenceDate.with(
                                            TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
                                    )
                            val endOfWeek = startOfWeek.plusDays(6)
                            expenses.filter {
                                !it.date.toLocalDate().isBefore(startOfWeek) && !it.date.toLocalDate().isAfter(endOfWeek)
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
                                    !it.date.toLocalDate().isBefore(start) && !it.date.toLocalDate().isAfter(end)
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
                        coroutineScope.launch {
                            val existingExpenses = dao.getAll().first()
                            
                            // Yeni eklenen verileri tarihe ve miktara göre filtrele (yazım düzeltmesi olsa bile aynı işlemi saat/dakika/miktardan tanır)
                            val newUniqueExpenses = parsedExpenses.filter { parsed ->
                                !existingExpenses.any { existing -> 
                                    existing.date == parsed.date && existing.amount == parsed.amount 
                                }
                            }
                            // Kendi içinde de aynı olanları (hatalı csv vb) teke düşür
                            val distinctNewExpenses = newUniqueExpenses.distinctBy { it.date to it.amount }

                            if (distinctNewExpenses.isNotEmpty()) {
                                dao.insertAll(distinctNewExpenses)
                            }
                        }
                    }
                }

        Scaffold(
                modifier = Modifier.fillMaxSize().statusBarsPadding().imePadding(),
                floatingActionButton = {
                    Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (expenses.isNotEmpty()) {
                            FloatingActionButton(
                                    onClick = {
                                        val fixedExpenses = expenses.map { it.copy(place = fixEncodingErrors(it.place)) }
                                        coroutineScope.launch {
                                            dao.deleteAll()
                                            dao.insertAll(fixedExpenses)
                                        }
                                    },
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                            ) { Icon(Icons.Default.AutoFixHigh, contentDescription = "Metinleri Düzelt") }
                        }
                        FloatingActionButton(
                                onClick = { launcher.launch("*/*") },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onSurface
                        ) { Icon(Icons.Default.UploadFile, contentDescription = "CSV Yükle") }
                    }
                },
                bottomBar = {
                    Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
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
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                    Icons.Default.Search,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        textStyle = MaterialTheme.typography.bodyMedium,
                                        colors =
                                                TextFieldDefaults.colors(
                                                        focusedContainerColor = MaterialTheme.colorScheme.background,
                                                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                                                        focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                                                        unfocusedIndicatorColor = Color.Transparent,
                                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                                )
                                )
                            }
                        }
                        NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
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
                                                        selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        indicatorColor =
                                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                                )
                                )
                            }
                        }
                    }
                }
        ) { paddingValues ->
            Surface(
                    modifier = Modifier.fillMaxSize().padding(paddingValues),
                    color = MaterialTheme.colorScheme.background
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
                                                searchQuery
                                        )
                                NavScreen.REPORTS ->
                                        ReportsScreen(
                                                expenses = filteredExpenses,
                                                searchQuery = reportsSearchQuery,
                                                onCategoryClick = { selectedCategoryDetail = it },
                                                onSeeAllClick = { showAllCategoriesSheet = true },
                                                selectedFilter = selectedFilter,
                                                referenceDate = referenceDate,
                                                customDateRange = customDateRange
                                        )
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
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
        ) { item { DashboardSummary(expenses) } }
    }

    @Composable
    fun TransactionsScreen(
            expenses: List<Expense>,
            searchQuery: String
    ) {
        val sortedExpenses =
                remember(expenses, searchQuery) {
                    expenses
                            .filter { it.place.contains(searchQuery, ignoreCase = true) }
                            .sortedByDescending { it.date }
                }

        Column(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(sortedExpenses) { exp -> ModernExpenseItem(exp) }
            }
        }
    }

    @Composable
    fun ReportsScreen(
            expenses: List<Expense>,
            searchQuery: String,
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
                                val minDate = expenses.minOf { it.date.toLocalDate() }
                                val maxDate = expenses.maxOf { it.date.toLocalDate() }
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
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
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
                            MaterialTheme.colorScheme.tertiary,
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
                val maxSpending = topSpendingPlaces.maxOfOrNull { kotlin.math.abs(it.second) } ?: 1.0
                DashboardCard("En Çok Harcanan Yerler") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        topSpendingPlaces.take(5).forEachIndexed { index, (place, total) ->
                            PremiumSpendingItem(
                                    place = place,
                                    amount = total,
                                    color = getChartColor(index),
                                    percentage = (kotlin.math.abs(total) / maxSpending).toFloat(),
                                    modifier = Modifier.clickable { onCategoryClick(place) }
                            )
                        }

                        if (topSpendingPlaces.size > 5) {
                            Text(
                                    "Daha Fazla...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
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
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Icon(
                        icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                        if (label == "İşlem Sayısı") "${value.toInt()}"
                        else "${"%.2f".format(value)} ₺",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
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
                containerColor = MaterialTheme.colorScheme.surface,
                dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.onSurfaceVariant) }
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(24.dp).navigationBarsPadding()) {
                Text(
                        category,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                )
                Text("Kategori Analizi", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
                            shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                    "Toplam",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                    "${"%.2f".format(totalSpent)} ₺",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
                            shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                    "Pay",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                    "%${"%.1f".format(percentage)}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                Text(
                        "İşlem Geçmişi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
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
                containerColor = MaterialTheme.colorScheme.surface,
                dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.onSurfaceVariant) }
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(24.dp).navigationBarsPadding()) {
                Text(
                        "Tüm Kategoriler",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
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
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                        text = "${"%.2f".format(amount)} ₺",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.End
                                )
                            }
                            Divider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f))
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
            SummaryStatCard("Toplam Gelir", totalIncome, MaterialTheme.colorScheme.secondary, Modifier.fillMaxWidth())
            SummaryStatCard(
                    "Toplam Gider",
                    totalExpense,
                    MaterialTheme.colorScheme.tertiary,
                    Modifier.fillMaxWidth()
            )
            SummaryStatCard(
                    "Net Bakiye",
                    balance,
                    if (balance >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                    Modifier.fillMaxWidth()
            )
        }
    }

    @Composable
    fun SummaryStatCard(label: String, amount: Double, accentColor: Color, modifier: Modifier) {
        Card(
                modifier = modifier,
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                            color = MaterialTheme.colorScheme.onSurface,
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
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f),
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

    @Composable
    fun getChartColor(index: Int): Color {
        val colors =
                listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary,
                        Color(0xFFF59E0B),
                        MaterialTheme.colorScheme.tertiary,
                        Color(0xFF8B5CF6),
                        Color(0xFF06B6D4)
                )
        return colors[index % colors.size]
    }

    @Composable
    fun ModernExpenseItem(exp: Expense) {
        val dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale("tr"))
        Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
        ) {
            Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(exp.place, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                            exp.date.format(dateFormatter),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                        "${if (exp.amount > 0) "+" else ""}${"%.2f".format(exp.amount)} ₺",
                        fontWeight = FontWeight.Black,
                        color = if (exp.amount < 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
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
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                ) {
                    Icon(
                            Icons.Default.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface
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
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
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
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                        )
                    }
                }

                DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    FilterType.values().forEach { filter ->
                        DropdownMenuItem(
                                text = {
                                    Text(
                                            filter.label,
                                            color =
                                                    if (selectedFilter == filter) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurface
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
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                ) {
                    Icon(
                            Icons.Default.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface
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
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface,
                                headlineContentColor = MaterialTheme.colorScheme.onSurface,
                                selectedDayContainerColor = MaterialTheme.colorScheme.primary,
                                todayContentColor = MaterialTheme.colorScheme.primary
                        )
        ) {
            DateRangePicker(
                    state = state,
                    modifier = Modifier.weight(1f),
                    title = {
                        Text(
                                "Tarih Aralığı Seçin",
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    headline = {
                        Text("Aralık Seçin", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    showModeToggle = false,
                    colors =
                            DatePickerDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                                    headlineContentColor = MaterialTheme.colorScheme.onSurface,
                                    dayContentColor = MaterialTheme.colorScheme.onSurface,
                                    selectedDayContainerColor = MaterialTheme.colorScheme.primary,
                                    todayContentColor = MaterialTheme.colorScheme.primary
                            )
            )
        }
    }

    private fun fixEncodingErrors(text: String): String {
        return text.replace("ý", "i")
            .replace("Ý", "İ")
            .replace("þ", "ş")
            .replace("Þ", "Ş")
            .replace("ð", "ğ")
            .replace("Ð", "Ğ")
            .replace("æ", "ö") 
            .replace("Æ", "Ö")
            .replace("ç", "ç")
            .replace("Ç", "Ç")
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

    // Ekstre dosyalarından (CSV) veya bankalardan gelen listelerden veriyi çözümleyen ana fonksiyon
    private fun parseCsv(uri: Uri): List<Expense> {
        // Türkiye'deki bankaların CSV'leri genellikle farklı Türkçe dil paketleri ile kaydedilir, hepsini deniyoruz
        val allEncodings = listOf("UTF-8", "Windows-1254", "ISO-8859-9", "ISO-8859-1")
        // Dosyanın bir "tarih" formatıyla mı başladığını test etmek için Regex (örn: 2026-04-01 veya 01.04.2026)
        val startWithDateRegex = Regex("^(\\d{4}-\\d{2}-\\d{2}|\\d{2}\\.\\d{2}\\.\\d{4})")

        for (encoding in allEncodings) {
            val list = mutableListOf<Expense>()
            try {
                // Eklenen dosyanın verilerini oku
                val inputStream = contentResolver.openInputStream(uri) ?: continue
                val content = inputStream.bufferedReader(charset(encoding)).readText()
                inputStream.close()

                content.lines().forEach { line ->
                    val trimmedLine = line.trim()
                    
                    // Satır gerçek bir işlem tarihi içermiyorsa (örneğin başlık satırı veya gereksiz açıklamaysa) geç
                    if (!startWithDateRegex.containsMatchIn(trimmedLine)) {
                        return@forEach
                    }
                    
                    // CSV içinde veriyi birbirinden ayıran (noktalı virgül, sekme, veya virgül) işareti tespit et
                    val delimiter = if (trimmedLine.count { it == ';' } >= 3) ';' else if (trimmedLine.count { it == '\t' } >= 3) '\t' else ','
                    val tokens = trimmedLine.split(delimiter).map { it.trim() }
                    
                    if (tokens.size < 4) return@forEach

                    // 1. Kısım: Tarih dönüştürme işlemi
                    val dateStr = tokens[0]
                    val foundDate = try {
                        if (dateStr.contains("-") && dateStr.contains(".")) {
                            // "2026-05-01-16.18.25" gibi kompleks formattaki banka tarihini LocalDateTime'a dönüştür
                            val parts = dateStr.split("-")
                            if (parts.size >= 4) {
                                val datePart = "${parts[0]}-${parts[1]}-${parts[2]}"
                                val timePart = parts[3].split(".")
                                if (timePart.size >= 3) {
                                    LocalDateTime.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt(), timePart[0].toInt(), timePart[1].toInt(), timePart[2].toInt())
                                } else {
                                    LocalDate.parse(datePart).atStartOfDay()
                                }
                            } else {
                                LocalDate.parse(dateStr).atStartOfDay()
                            }
                        } else if (dateStr.contains("-")) {
                            LocalDate.parse(dateStr).atStartOfDay()
                        } else {
                            LocalDate.parse(dateStr, DateTimeFormatter.ofPattern("dd.MM.yyyy")).atStartOfDay()
                        }
                    } catch (e: Exception) { null }

                    // 2. Kısım: Tutarın (Amount) çevrilmesi
                    val rawAmount: String
                    var placeIndex = 3
                    
                    if (delimiter == ',') {
                        // Eğer rakam virgülle bölünmüşse (örn "-1.193,00 TL"), tokens[1]="-1.193", tokens[2]="00 TL"
                        // Açıklama ise en sağda kalır.
                        rawAmount = tokens[1] + "," + (if (tokens.size > 2) tokens[2] else "00")
                        
                        // Açıklamayı bulmak için metni en sondan tarayan karmaşık arama işlemi
                        placeIndex = tokens.indexOfLast { !it.contains("TL", ignoreCase = true) && !it.matches(Regex(".*[0-9.,]+.*")) }
                        if (placeIndex <= 2) {
                             placeIndex = tokens.size - 1
                        }
                    } else {
                        // Eğer düzgün bir CSV ayırıcısı kullanılmışsa direkt olarak ikinci sütun (tutar)
                        rawAmount = tokens[1]
                    }
                    
                    // TL gibi fazlalıkları temizleyip harcamayı matematiksel Double tipe (virgüllü sayıya) dönüştür
                    val parsedAmount = rawAmount.replace(Regex("[^0-9,-]"), "").replace(",", ".").toDoubleOrNull()
                    
                    // 3. Kısım: Bakiye -> Bizim programımız sadece harcamalarla ilgilendiği için Banka Bakiyesini TAMAMEN YOK SAYIYORUZ.
                    
                    // 4. Kısım: Açıklama / İşlem Başlığı (Kimin nereden alışveriş yaptığı)
                    if (foundDate != null && parsedAmount != null) {
                        var place = if (delimiter == ',') {
                            tokens.drop(placeIndex).joinToString(",").replace(Regex("\\s+"), " ").trim()
                        } else {
                            tokens.getOrNull(3)?.trim() ?: "İşlem"
                        }
                        
                        if (place.isEmpty() || place.contains("TL", true)) {
                            place = "İşlem"
                        } else {
                            // Cihaza ve CSV encodingine göre uymayan özel Türkçe/Bozuk karakterlerden mağaza ismini kurtar
                            place = formatMerchantName(place)
                        }
                            
                        // Sonuçları listemize ekle
                        list.add(Expense(date = foundDate, place = place, amount = parsedAmount))
                    }
                }
                
                // Bu encoding dili (örneğin UTF-8) ile CSV dosyasını sorunsuz ayrıştırdıysak metodu bitir ve sonucu döndür
                if (list.isNotEmpty()) {
                    return list
                }
            } catch (e: Exception) {}
        }
        return emptyList()
    }
}
