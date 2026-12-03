package com.dolg.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.dolg.app.data.*
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val Bg = Color(0xFF101114)
private val Surface = Color(0xFF1B1D22)
private val Accent = Color(0xFFB7F36B)
private val Muted = Color(0xFF9A9DA7)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseApp.initializeApp(this)
        setContent { DOLGApp() }
    }
}

@Composable
fun DOLGApp() {
    val repo = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()
    var uid by remember { mutableStateOf(repo.currentUid()) }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var operations by remember { mutableStateOf(emptyList<Operation>()) }
    var messages by remember { mutableStateOf(emptyList<ChatMessage>()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedDate by remember { mutableStateOf(LocalDate.now().toString()) }

    LaunchedEffect(uid) {
        if (uid != null) {
            runCatching { repo.loadMemberName(uid!!) }.onSuccess { name = it }.onFailure { error = it.message ?: "Ошибка профиля" }
        }
    }
    DisposableEffect(uid) {
        if (uid == null || name.isBlank()) return@DisposableEffect onDispose { }
        val ops = repo.listenOperations({ operations = it }, { error = it })
        val chat = repo.listenMessages({ messages = it }, { error = it })
        onDispose { ops.remove(); chat.remove() }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Surface, onSurface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            if (uid == null || name.isBlank()) {
                LoginScreen(error, loading) { selectedEmployee, email, password ->
                    scope.launch {
                        loading = true; error = ""
                        runCatching {
                            repo.signIn(email, password)
                            val newUid = repo.currentUid() ?: error("Не удалось получить UID")
                            val memberName = repo.loadMemberName(newUid)
                            require(Employee.fromName(memberName) == selectedEmployee) { "Этот email привязан к сотруднику $memberName, а выбран другой профиль" }
                            name = memberName; uid = newUid
                        }.onFailure { error = it.message ?: "Не удалось войти" }
                        loading = false
                    }
                }
            } else {
                MainShell(
                    name = name, tab = selectedTab, onTab = { selectedTab = it }, operations = operations,
                    messages = messages, date = selectedDate, onDate = { selectedDate = it }, error = error,
                    onClearError = { error = "" }, onAdd = { op -> scope.launch { runCatching { repo.addOperation(op) }.onFailure { error = it.message ?: "Ошибка" } } },
                    onSend = { text -> scope.launch { runCatching { repo.sendMessage(text, name) }.onFailure { error = it.message ?: "Ошибка отправки" } } },
                    onSignOut = { repo.signOut(); uid = null; name = ""; selectedTab = 0 }
                )
            }
        }
    }
}

@Composable
private fun LoginScreen(error: String, loading: Boolean, onLogin: (Employee, String, String) -> Unit) {
    var selected by remember { mutableStateOf(Employee.KRISTINA) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("DOLG", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black, color = Accent)
        Text("Кто ты?", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 28.dp, bottom = 16.dp))
        Employee.entries.forEach { person ->
            val active = selected == person
            Surface(onClick = { selected = person }, color = if (active) Color(0xFF303A25) else Surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(person.displayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    if (active) Icon(Icons.Default.CheckCircle, null, tint = Accent)
                }
            }
        }
        OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth().padding(top = 18.dp), singleLine = true)
        OutlinedTextField(password, { password = it }, label = { Text("Пароль") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, visualTransformation = PasswordVisualTransformation())
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF7777), modifier = Modifier.padding(top = 8.dp))
        Button(onClick = { onLogin(selected, email, password) }, enabled = !loading && email.isNotBlank() && password.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Войти как ${selected.displayName}")
        }
        Text("Аккаунты создаются администратором Firebase. Выбор имени сам по себе не даёт доступ.", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun MainShell(name: String, tab: Int, onTab: (Int) -> Unit, operations: List<Operation>, messages: List<ChatMessage>, date: String, onDate: (String) -> Unit, error: String, onClearError: () -> Unit, onAdd: (Operation) -> Unit, onSend: (String) -> Unit, onSignOut: () -> Unit) {
    val titles = listOf("Главная", "Долги", "Чат", "Сотрудники", "История")
    Scaffold(containerColor = Bg, bottomBar = {
        NavigationBar(containerColor = Surface) {
            val icons = listOf(Icons.Default.Home, Icons.Default.AccountBalanceWallet, Icons.Default.Chat, Icons.Default.Groups, Icons.Default.History)
            titles.forEachIndexed { index, title -> NavigationBarItem(selected = tab == index, onClick = { onTab(index) }, icon = { Icon(icons[index], null) }, label = { Text(title) }) }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("DOLG", color = Accent, fontWeight = FontWeight.Black); Text("Привет, $name", color = Muted, style = MaterialTheme.typography.bodySmall) }
                IconButton(onClick = onSignOut) { Icon(Icons.Default.Logout, "Выйти", tint = Muted) }
            }
            when (tab) {
                0 -> HomeScreen(name, operations, date, onDate, onAdd)
                1 -> DebtsScreen(operations, date)
                2 -> ChatScreen(name, messages, onSend)
                3 -> EmployeesScreen(operations, date)
                else -> HistoryScreen(operations)
            }
        }
    }
    if (error.isNotBlank()) AlertDialog(onDismissRequest = onClearError, confirmButton = { TextButton(onClick = onClearError) { Text("ОК") } }, title = { Text("Сообщение") }, text = { Text(error) })
}

@Composable
private fun HomeScreen(name: String, operations: List<Operation>, date: String, onDate: (String) -> Unit, onAdd: (Operation) -> Unit) {
    val summary = FinanceCalculator.calculate(operations, date)
    var showDialog by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf(OperationType.CONTRIBUTION) }
    var amount by remember { mutableStateOf("") }
    var recipient by remember { mutableStateOf(Employee.KRISTINA) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item { Text("Финансы за день", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        item { OutlinedTextField(date, { onDate(it) }, label = { Text("Дата (ГГГГ-ММ-ДД)") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true) }
        item { MetricCard("Общий заработок", rubles(summary.gross), "До налога") }
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { SmallMetric("Налог 13%", rubles(summary.tax), Modifier.weight(1f)); SmallMetric("После налога", rubles(summary.net), Modifier.weight(1f)) } }
        item { MetricCard("Выплачено", rubles(summary.paid), "Осталось выплатить: ${rubles(summary.remaining)}") }
        item { Text("Доли сотрудников", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)) }
        items(summary.people) { person -> Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(person.employee.displayName, Modifier.weight(1f)); Column(horizontalAlignment = Alignment.End) { Text(rubles(person.share), fontWeight = FontWeight.Bold); Text("Получено ${rubles(person.paid)}", color = Muted, style = MaterialTheme.typography.bodySmall) } } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 16.dp)) { Button(onClick = { kind = OperationType.CONTRIBUTION; showDialog = true }, modifier = Modifier.weight(1f)) { Text("+ Взнос") }; OutlinedButton(onClick = { kind = OperationType.PAYOUT; showDialog = true }, modifier = Modifier.weight(1f)) { Text("Выплата") } } }
    }
    if (showDialog) AlertDialog(onDismissRequest = { showDialog = false }, title = { Text(if (kind == OperationType.CONTRIBUTION) "Добавить взнос" else "Зафиксировать выплату") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(amount, { amount = it }, label = { Text("Сумма в рублях") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            if (kind == OperationType.PAYOUT) { Text("Кому выплачено"); Employee.entries.forEach { RadioButton(selected = recipient == it, onClick = { recipient = it }); Text(it.displayName) } }
        }
    }, confirmButton = { TextButton(onClick = {
        val cents = amount.replace(',', '.').toBigDecimalOrNull()?.movePointRight(2)?.toLong()
        if (cents != null && cents > 0) {
            val target = if (kind == OperationType.PAYOUT) recipient.displayName else name
            onAdd(Operation(type = kind.name, fromName = name, toName = target, amountKopecks = cents, date = date))
            showDialog = false; amount = ""
        }
    }) { Text("Сохранить") } }, dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Отмена") } })
}

@Composable private fun MetricCard(title: String, value: String, subtitle: String) { Card(Modifier.fillMaxWidth().padding(top = 10.dp), colors = CardDefaults.cardColors(containerColor = Surface)) { Column(Modifier.padding(16.dp)) { Text(title, color = Muted); Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall) } } }
@Composable private fun SmallMetric(title: String, value: String, modifier: Modifier) { Card(modifier, colors = CardDefaults.cardColors(containerColor = Surface)) { Column(Modifier.padding(14.dp)) { Text(title, color = Muted, style = MaterialTheme.typography.bodySmall); Text(value, fontWeight = FontWeight.Bold) } } }

@Composable private fun DebtsScreen(operations: List<Operation>, date: String) {
    val summary = FinanceCalculator.calculate(operations, date)
    val settlements = FinanceCalculator.settlements(summary.people)
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text("Взаимные долги", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Расчётное распределение по итоговому балансу за выбранный день", color = Muted, modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
        if (settlements.isEmpty()) Text("На выбранную дату задолженностей нет")
        else settlements.forEach { (debtor, creditor, amount) -> Card(Modifier.fillMaxWidth().padding(vertical = 5.dp), colors = CardDefaults.cardColors(containerColor = Surface)) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(debtor, fontWeight = FontWeight.Bold); Text("должен → $creditor", color = Muted) }; Text(rubles(amount), color = Accent, fontWeight = FontWeight.Bold) } } }
    }
}

@Composable private fun EmployeesScreen(operations: List<Operation>, date: String) {
    val summary = FinanceCalculator.calculate(operations, date)
    LazyColumn(Modifier.fillMaxSize().padding(18.dp)) {
        item { Text("Сотрудники", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        items(summary.people) { p -> Card(Modifier.fillMaxWidth().padding(top = 10.dp), colors = CardDefaults.cardColors(containerColor = Surface)) { Column(Modifier.padding(16.dp)) { Text(p.employee.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Text("Доля: ${rubles(p.share)}"); Text("Получено: ${rubles(p.paid)}"); Text("Баланс: ${rubles(p.balance)}", color = if (p.balance >= 0) Accent else Color(0xFFFF8888)) } } }
    }
}

@Composable private fun HistoryScreen(operations: List<Operation>) {
    LazyColumn(Modifier.fillMaxSize().padding(18.dp)) {
        item { Text("История операций", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        items(operations, key = { it.id }) { op -> Card(Modifier.fillMaxWidth().padding(top = 8.dp), colors = CardDefaults.cardColors(containerColor = Surface)) { Column(Modifier.padding(14.dp)) { Text(when(op.type) { "CONTRIBUTION" -> "Взнос"; "PAYOUT" -> "Выплата"; else -> op.type }, fontWeight = FontWeight.Bold); Text("${op.fromName} → ${op.toName}"); Text(rubles(op.amountKopecks), color = Accent); Text("${op.date} • ${DateTimeFormatter.ofPattern("HH:mm").format(java.time.Instant.ofEpochMilli(op.createdAt).atZone(java.time.ZoneId.systemDefault()))}", color = Muted, style = MaterialTheme.typography.bodySmall) } } }
    }
}

@Composable private fun ChatScreen(name: String, messages: List<ChatMessage>, onSend: (String) -> Unit) {
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = false, contentPadding = PaddingValues(vertical = 8.dp)) {
            items(messages, key = { it.id }) { msg ->
                val mine = msg.senderName == name
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Card(Modifier.widthIn(max = 300.dp).padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = if (mine) Color(0xFF303A25) else Surface)) { Column(Modifier.padding(11.dp)) { if (!mine) Text(msg.senderName, color = Accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium); Text(msg.text); Text(java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(msg.createdAt)), color = Muted, style = MaterialTheme.typography.labelSmall) } }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { OutlinedTextField(draft, { draft = it }, modifier = Modifier.weight(1f), placeholder = { Text("Сообщение...") }, maxLines = 4); IconButton(onClick = { if (draft.isNotBlank()) { onSend(draft); draft = "" } }) { Icon(Icons.Default.Send, "Отправить", tint = Accent) } }
    }
}
