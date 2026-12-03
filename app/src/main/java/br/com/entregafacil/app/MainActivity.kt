package br.com.entregafacil.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Green = Color(0xFF16845B)
private val Ink = Color(0xFF17231D)
private val Muted = Color(0xFF718078)

class MainActivity : ComponentActivity() {
    private val incomingText = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incomingText.value = readSharedText(intent)
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = Green, secondary = Green, background = Color(0xFFF5F7F5))) { DeliveryApp(incomingText.value) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingText.value = readSharedText(intent)
    }

    private fun readSharedText(source: Intent?): String =
        if (source?.action == Intent.ACTION_SEND && source.type == "text/plain")
            source.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        else ""
}

@Composable
private fun DeliveryApp(sharedText: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var orders by remember { mutableStateOf(OrderStore.all(context)) }
    var tab by remember { mutableStateOf(0) }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Order?>(null) }
    var query by remember { mutableStateOf("") }
    fun refresh() { orders = OrderStore.all(context) }
    val notificationAccess = remember { mutableStateOf(false) }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }

    LaunchedEffect(Unit) { refresh() }
    LaunchedEffect(sharedText) {
        if (sharedText.isNotBlank()) {
            editing = null
            showEditor = true
        }
    }
    val pending = orders.filter { !it.delivered }
    val done = orders.filter { it.delivered }
    val shown = (if (tab == 0) pending else done).filter {
        query.isBlank() || listOf(it.client, it.neighborhood, it.address, it.phone, it.product).any { s -> s.contains(query, true) }
    }

    Scaffold(
        containerColor = Color(0xFFF5F7F5),
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = null; showEditor = true }, containerColor = Green, contentColor = Color.White) {
                Icon(Icons.Default.Add, contentDescription = "Adicionar pedido")
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0; refresh() }, icon = { Icon(Icons.Default.Inventory2, null) }, label = { Text("Pendentes") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1; refresh() }, icon = { Icon(Icons.Default.CheckCircle, null) }, label = { Text("Entregues") })
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ENTREGA FÁCIL", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Text("Suas entregas,\nem ordem.", color = Ink, fontSize = 27.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold)
                }
                Surface(shape = RoundedCornerShape(16.dp), color = Color.White) {
                    IconButton(onClick = { settingsLauncher.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = "Configurar WhatsApp", tint = Green)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Pendentes", pending.size, Color(0xFFFFF1D9), Color(0xFFB97813), Modifier.weight(1f))
                StatCard("Entregues", done.size, Color(0xFFE2F4EA), Green, Modifier.weight(1f))
            }
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Buscar cliente ou bairro") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp), colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.White, focusedContainerColor = Color.White))
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (tab == 0) "Pedidos pendentes" else "Entregas concluídas", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("${shown.size} pedidos", color = Muted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            if (shown.isEmpty()) {
                Surface(color = Color.White, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(if (tab == 0) Icons.Default.Inbox else Icons.Default.TaskAlt, null, tint = Green, modifier = Modifier.size(38.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(if (tab == 0) "Nenhuma entrega pendente" else "Ainda não há entregas concluídas", fontWeight = FontWeight.SemiBold, color = Ink)
                        Text("Toque em + para cadastrar um pedido", color = Muted, fontSize = 12.sp)
                    }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 90.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(shown, key = { it.id }) { order ->
                        OrderCard(order, tab == 0,
                            onToggle = { OrderStore.save(context, order.copy(delivered = !order.delivered)); refresh() },
                            onEdit = { editing = order; showEditor = true },
                            onDelete = { OrderStore.delete(context, order.id); refresh() })
                    }
                }
            }
        }
    }
    if (showEditor) {
        OrderEditor(order = editing, initialRaw = sharedText, onDismiss = { showEditor = false }, onSave = { order -> OrderStore.save(context, order); refresh(); showEditor = false })
    }
}

@Composable
private fun StatCard(label: String, count: Int, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Surface(modifier, color = bg, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(count.toString(), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = fg)
            Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun OrderCard(order: Order, pending: Boolean, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(order.client.ifBlank { "Cliente não identificado" }, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Ink)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Place, null, tint = Green, modifier = Modifier.size(15.dp))
                        Text(order.neighborhood.ifBlank { "Bairro não informado" }, color = Green, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
                Surface(color = if (pending) Color(0xFFFFF1D9) else Color(0xFFE2F4EA), shape = RoundedCornerShape(50)) {
                    Text(if (pending) "Pendente" else "Entregue", color = if (pending) Color(0xFF9B6719) else Green, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
            if (order.address.isNotBlank()) Text(order.address, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            if (order.product.isNotBlank()) Text(order.product, color = Ink, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(listOf(order.amount, order.payment).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "Dados a confirmar" }, color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Edit, "Editar", tint = Muted, modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.DeleteOutline, "Excluir", tint = Muted, modifier = Modifier.size(18.dp)) }
            }
            if (pending) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = onToggle, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Green)) {
                    Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(7.dp)); Text("Marcar como entregue")
                }
            }
        }
    }
}

@Composable
private fun OrderEditor(order: Order?, initialRaw: String, onDismiss: () -> Unit, onSave: (Order) -> Unit) {
    var client by remember { mutableStateOf(order?.client.orEmpty()) }
    var phone by remember { mutableStateOf(order?.phone.orEmpty()) }
    var address by remember { mutableStateOf(order?.address.orEmpty()) }
    var neighborhood by remember { mutableStateOf(order?.neighborhood.orEmpty()) }
    var product by remember { mutableStateOf(order?.product.orEmpty()) }
    var amount by remember { mutableStateOf(order?.amount.orEmpty()) }
    var payment by remember { mutableStateOf(order?.payment.orEmpty()) }
    var raw by remember { mutableStateOf(initialRaw) }
    LaunchedEffect(initialRaw) {
        if (initialRaw.isNotBlank()) {
            val parsed = MessageParser.parse(initialRaw)
            if (parsed != null) {
                if (parsed.client.isNotBlank()) client = parsed.client
                if (parsed.phone.isNotBlank()) phone = parsed.phone
                if (parsed.address.isNotBlank()) address = parsed.address
                if (parsed.neighborhood.isNotBlank()) neighborhood = parsed.neighborhood
                if (parsed.product.isNotBlank()) product = parsed.product
                if (parsed.amount.isNotBlank()) amount = parsed.amount
                if (parsed.payment.isNotBlank()) payment = parsed.payment
            }
        }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (order == null) "Novo pedido" else "Editar pedido") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 520.dp)) {
            OutlinedTextField(raw, { raw = it; val p = MessageParser.parse(it); if (p != null) { if (p.client.isNotBlank()) client = p.client; if (p.phone.isNotBlank()) phone = p.phone; if (p.address.isNotBlank()) address = p.address; if (p.neighborhood.isNotBlank()) neighborhood = p.neighborhood; if (p.product.isNotBlank()) product = p.product; if (p.amount.isNotBlank()) amount = p.amount; if (p.payment.isNotBlank()) payment = p.payment } }, label = { Text("Colar mensagem do WhatsApp (opcional)") }, minLines = 2)
            Field("Cliente", client) { client = it }
            Field("Telefone", phone, KeyboardType.Phone) { phone = it }
            Field("Endereço", address) { address = it }
            Field("Bairro", neighborhood) { neighborhood = it }
            Field("Pedido / produto", product) { product = it }
            Field("Valor", amount) { amount = it }
            Field("Pagamento", payment) { payment = it }
        }
    }, confirmButton = { TextButton(onClick = { onSave(Order(id = order?.id ?: System.currentTimeMillis(), client = client, phone = phone, address = address, neighborhood = neighborhood, product = product, amount = amount, payment = payment, rawMessage = raw.ifBlank { order?.rawMessage.orEmpty() }, delivered = order?.delivered ?: false, createdAt = order?.createdAt ?: System.currentTimeMillis())) }) { Text("Salvar") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

@Composable
private fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = keyboard))
}
