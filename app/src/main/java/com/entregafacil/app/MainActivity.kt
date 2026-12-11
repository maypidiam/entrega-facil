package com.entregafacil.app

import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import java.time.LocalDate
import java.time.YearMonth
import java.time.DayOfWeek
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

private enum class Page { ORDERS, SALES, PEOPLE, PRODUCTS, FINANCE }
private fun money(v: Double) = NumberFormat.getCurrencyInstance(Locale("pt","BR")).format(v)
private fun num(s: String): Double {
    val raw=s.trim().replace("R$","").replace(" ","")
    val normalized=if(raw.contains(",")) raw.replace(".","").replace(",",".") else raw
    return normalized.toDoubleOrNull() ?: 0.0
}
private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
private fun orderDay(o: Order): String = if(o.delivered && o.deliveredAt>0L) SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(o.deliveredAt)) else o.date
// Registra a conclusão na data do pedido selecionado, e não automaticamente no dia do celular.
private fun deliveryTimestampForOrderDate(value: String): Long = try {
    LocalDate.parse(value).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
} catch (_: Exception) {
    System.currentTimeMillis()
}
private fun displayDate(value:String):String = try { LocalDate.parse(value).format(java.time.format.DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM 'de' yyyy",Locale("pt","BR"))).replaceFirstChar{it.uppercase()} } catch (_:Exception) { value }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState)
        val incoming = when(intent?.action) {
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> when (val extra=intent?.extras?.get(Intent.EXTRA_TEXT)) {
                is CharSequence -> extra.toString()
                is ArrayList<*> -> extra.filterIsInstance<CharSequence>().joinToString("\n\n") { it.toString() }
                else -> ""
            }
            else -> ""
        }
        setContent { EntregaFacil(incoming) }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun EntregaFacil(sharedText: String) {
        val ctx = LocalContext.current
        val coroutineScope = rememberCoroutineScope()
        var orders by remember { mutableStateOf(OrderStore.loadOrders(ctx)) }
        var people by remember { mutableStateOf(OrderStore.loadPeople(ctx)) }
        var beds by remember { mutableStateOf(OrderStore.loadBeds(ctx)) }
        var sales by remember { mutableStateOf(OrderStore.loadSales(ctx)) }
        var dark by remember { mutableStateOf(OrderStore.darkMode(ctx)) }
        var accent by remember { mutableStateOf(OrderStore.accent(ctx)) }
        var fontChoice by remember { mutableStateOf(OrderStore.font(ctx)) }
        var fontScale by remember { mutableFloatStateOf(OrderStore.fontScale(ctx)) }
        var showSettings by remember { mutableStateOf(false) }
        var refreshing by remember { mutableStateOf(false) }
        var refreshKey by remember { mutableIntStateOf(0) }
        var visibleMonth by remember { mutableStateOf(YearMonth.now()) }
        var page by remember { mutableStateOf(Page.ORDERS) }
        var deliveredTab by remember { mutableStateOf(false) }
        var showOrder by remember { mutableStateOf(false) }
        var editingOrder by remember { mutableStateOf<Order?>(null) }
        var finalizing by remember { mutableStateOf<Order?>(null) }
        var editingPerson by remember { mutableStateOf<Person?>(null) }
        var editingBed by remember { mutableStateOf<BedProduct?>(null) }
        var showSale by remember { mutableStateOf(false) }
        var filterDate by remember { mutableStateOf(today()) }
        var autoDay by remember { mutableStateOf(today()) }
        var financeFilter by remember { mutableStateOf("") }
        var financeStart by remember { mutableStateOf("") }
        var financeEnd by remember { mutableStateOf("") }
        var financeDates by remember { mutableStateOf("") }
        var financePeople by remember { mutableStateOf(setOf<Long>()) }
        var financeCalendar by remember { mutableStateOf(false) }
        var financeMonth by remember { mutableStateOf(YearMonth.now()) }
        var calendarMode by remember { mutableStateOf(false) }
        var importText by remember { mutableStateOf(sharedText) }
        var importFeedback by remember { mutableStateOf("") }
        var shareQueue by remember { mutableStateOf<List<Order>>(emptyList()) }
        var importPreview by remember { mutableStateOf<List<Order>>(emptyList()) }
        var showRegions by remember { mutableStateOf(false) }
        var ordersMenuExpanded by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            while(true) {
                delay(60_000)
                val currentDay=today()
                if(autoDay!=currentDay) {
                    if(filterDate==autoDay) filterDate=currentDay
                    autoDay=currentDay
                }
            }
        }
        fun saveOrders(v: List<Order>) { orders = v.toMutableList(); OrderStore.saveOrders(ctx, v) }
        fun savePeople(v: List<Person>) { people = v.toMutableList(); OrderStore.savePeople(ctx, v) }
        fun saveBeds(v: List<BedProduct>) { beds = v.toMutableList(); OrderStore.saveBeds(ctx, v) }
        fun saveSales(v: List<Sale>) { sales = v.toMutableList(); OrderStore.saveSales(ctx, v) }
        val accentColor = when(accent) { "green"->Color(0xFF159B68); "purple"->Color(0xFF873FE0); "yellow"->Color(0xFFE5AE19); else->Color(0xFF1677EA) }
        val colors = if (dark) darkColorScheme(primary=accentColor, secondary=accentColor.copy(alpha=.78f), background=Color(0xFF101318), surface=Color(0xFF1A1E25)) else lightColorScheme(primary=accentColor, secondary=accentColor.copy(alpha=.85f))
        val selectedFont=when(fontChoice) { "serif"->FontFamily.Serif; "mono"->FontFamily.Monospace; "sans"->FontFamily.SansSerif; else->FontFamily.Default }
        val baseTypography=Typography()
        val scaledTypography=Typography(
            displayLarge=baseTypography.displayLarge.copy(fontSize=baseTypography.displayLarge.fontSize*fontScale,fontFamily=selectedFont),
            displayMedium=baseTypography.displayMedium.copy(fontSize=baseTypography.displayMedium.fontSize*fontScale,fontFamily=selectedFont),
            displaySmall=baseTypography.displaySmall.copy(fontSize=baseTypography.displaySmall.fontSize*fontScale,fontFamily=selectedFont),
            headlineLarge=baseTypography.headlineLarge.copy(fontSize=baseTypography.headlineLarge.fontSize*fontScale,fontFamily=selectedFont),
            headlineMedium=baseTypography.headlineMedium.copy(fontSize=baseTypography.headlineMedium.fontSize*fontScale,fontFamily=selectedFont),
            headlineSmall=baseTypography.headlineSmall.copy(fontSize=baseTypography.headlineSmall.fontSize*fontScale,fontFamily=selectedFont),
            titleLarge=baseTypography.titleLarge.copy(fontSize=baseTypography.titleLarge.fontSize*fontScale,fontFamily=selectedFont),
            titleMedium=baseTypography.titleMedium.copy(fontSize=baseTypography.titleMedium.fontSize*fontScale,fontFamily=selectedFont),
            titleSmall=baseTypography.titleSmall.copy(fontSize=baseTypography.titleSmall.fontSize*fontScale,fontFamily=selectedFont),
            bodyLarge=baseTypography.bodyLarge.copy(fontSize=baseTypography.bodyLarge.fontSize*fontScale,fontFamily=selectedFont),
            bodyMedium=baseTypography.bodyMedium.copy(fontSize=baseTypography.bodyMedium.fontSize*fontScale,fontFamily=selectedFont),
            bodySmall=baseTypography.bodySmall.copy(fontSize=baseTypography.bodySmall.fontSize*fontScale,fontFamily=selectedFont),
            labelLarge=baseTypography.labelLarge.copy(fontSize=baseTypography.labelLarge.fontSize*fontScale,fontFamily=selectedFont),
            labelMedium=baseTypography.labelMedium.copy(fontSize=baseTypography.labelMedium.fontSize*fontScale,fontFamily=selectedFont),
            labelSmall=baseTypography.labelSmall.copy(fontSize=baseTypography.labelSmall.fontSize*fontScale,fontFamily=selectedFont)
        )
        MaterialTheme(colorScheme=colors, typography=scaledTypography) {
            Scaffold(
                topBar = { TopAppBar(title={ Text("Entrega Fácil", fontWeight=FontWeight.Bold) }, actions={
                    IconButton(onClick={ dark=!dark; OrderStore.setDarkMode(ctx,dark) }) { Icon(if(dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Tema") }
                    IconButton(onClick={showSettings=true}) { Icon(Icons.Default.Settings, "Configurações") }
                    IconButton(onClick={ startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Icon(Icons.Default.Notifications, "Captura WhatsApp") }
                }) },
                floatingActionButton = { if(page==Page.ORDERS) FloatingActionButton(onClick={ editingOrder=null; showOrder=true }) { Icon(Icons.Default.Add,"Novo pedido") } else if(page==Page.SALES) FloatingActionButton(onClick={showSale=true}) { Icon(Icons.Default.Add,"Nova venda") } else if(page==Page.PEOPLE || page==Page.PRODUCTS) FloatingActionButton(onClick={ if(page==Page.PEOPLE) editingPerson=Person(isDriver=true) else editingBed=BedProduct() }) { Icon(Icons.Default.Add,"Adicionar") } },
                bottomBar = { NavigationBar { listOf(Page.ORDERS,Page.SALES,Page.PEOPLE,Page.PRODUCTS,Page.FINANCE).forEach { p ->
                    val (label,icon)=when(p){ Page.ORDERS->"Pedidos" to Icons.Default.LocalShipping; Page.SALES->"Vendas" to Icons.Default.ShoppingBag; Page.PEOPLE->"Equipe" to Icons.Default.Groups; Page.PRODUCTS->"Camas" to Icons.Default.Inventory2; Page.FINANCE->"Financeiro" to Icons.Default.AccountBalanceWallet }
                    NavigationBarItem(selected=page==p,onClick={page=p},icon={Icon(icon,label)},label={Text(label,maxLines=1)})
                } } }
            ) { pad ->
                PullToRefreshBox(
                    isRefreshing=refreshing,
                    onRefresh={
                        coroutineScope.launch {
                            refreshing=true
                            delay(250)
                            val freshOrders=OrderStore.loadOrders(ctx)
                            // Uma leitura vazia inesperada não apaga a lista que já está na tela.
                            if(freshOrders.isNotEmpty() || orders.isEmpty()) orders=freshOrders
                            people=OrderStore.loadPeople(ctx)
                            beds=OrderStore.loadBeds(ctx)
                            sales=OrderStore.loadSales(ctx)
                            if(filterDate.isNotBlank() && filterDate!=today() && runCatching{LocalDate.parse(filterDate)}.isFailure) filterDate=today()
                            refreshing=false
                        }
                    },
                    modifier=Modifier.padding(pad).fillMaxSize()
                ) {
                Column(Modifier.fillMaxSize().padding(horizontal=14.dp).then(if(page==Page.FINANCE) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                    when(page) {
                        Page.ORDERS -> {
                            Spacer(Modifier.height(4.dp)); Row(verticalAlignment=Alignment.CenterVertically) { Text("Pedidos",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                            IconButton(onClick={calendarMode=!calendarMode}) { Icon(Icons.Default.CalendarMonth,"Filtrar por data") }
                            IconButton(onClick={
                                coroutineScope.launch {
                                    refreshing=true
                                    delay(250)
                                    val fresh=OrderStore.loadOrders(ctx)
                                    if(fresh.isNotEmpty() || orders.isEmpty()) orders=fresh
                                    people=OrderStore.loadPeople(ctx); beds=OrderStore.loadBeds(ctx); sales=OrderStore.loadSales(ctx)
                                    refreshing=false
                                }
                            }) { Icon(Icons.Default.Refresh,"Atualizar pedidos") }
                            Box { IconButton(onClick={ordersMenuExpanded=true}) { Icon(Icons.Default.MoreVert,"Mais opções") }
                                DropdownMenu(expanded=ordersMenuExpanded,onDismissRequest={ordersMenuExpanded=false}) {
                                    DropdownMenuItem(text={Text("Regiões")},leadingIcon={Icon(Icons.Default.Explore,null)},onClick={ordersMenuExpanded=false;showRegions=true})
                                    DropdownMenuItem(text={Text("Compartilhar pedidos")},leadingIcon={Icon(Icons.Default.Share,null)},onClick={ordersMenuExpanded=false;shareQueue=orders.filter{it.delivered==deliveredTab && orderDay(it)==filterDate}.sortedBy{it.sortOrder}})
                                }
                            } }
                            TabRow(selectedTabIndex=if(deliveredTab)1 else 0) { Tab(!deliveredTab,{deliveredTab=false},text={Text("Pendentes (${orders.count{!it.delivered && orderDay(it)==filterDate}})")}); Tab(deliveredTab,{deliveredTab=true},text={Text("Entregues (${orders.count{it.delivered && orderDay(it)==filterDate}})")}) }
                            if(calendarMode) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    IconButton(onClick={visibleMonth=visibleMonth.minusMonths(1)}) { Icon(Icons.Default.ChevronLeft,"Mês anterior") }
                                    Text("${visibleMonth.month.getDisplayName(java.time.format.TextStyle.FULL,Locale("pt","BR")).replaceFirstChar{it.uppercase()}} ${visibleMonth.year}",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                                    IconButton(onClick={visibleMonth=visibleMonth.plusMonths(1)}) { Icon(Icons.Default.ChevronRight,"Próximo mês") }
                                }
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) { listOf("D","S","T","Q","Q","S","S").forEach { Text(it,Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center) } }
                                val offset=visibleMonth.atDay(1).dayOfWeek.value%7
                                val count=((offset+visibleMonth.lengthOfMonth()+6)/7)*7
                                (0 until count/7).forEach { w -> Row(Modifier.fillMaxWidth()) { (0..6).forEach { d ->
                                    val n=w*7+d-offset+1
                                    if(n in 1..visibleMonth.lengthOfMonth()) {
                                        val date=visibleMonth.atDay(n).toString()
                                        val hasDelivered=orders.any{it.delivered && orderDay(it)==date}
                                        val hasPending=orders.any{!it.delivered && orderDay(it)==date}
                                        val has=hasDelivered||hasPending
                                        val tileColor=when { filterDate==date->Color(0xFF1769E0); hasDelivered&&hasPending->Color(0xFF7C3AED); hasDelivered->Color(0xFF16A34A); hasPending->Color(0xFFF59E0B); date==today()->Color(0xFF334155); else->MaterialTheme.colorScheme.surfaceVariant }
                                        val tileText=if(has||filterDate==date||date==today()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        Surface(Modifier.weight(1f).padding(2.dp).aspectRatio(1f).clickable{filterDate=date},shape=RoundedCornerShape(9.dp),color=tileColor) { Box(contentAlignment=Alignment.Center) { Text(n.toString(),color=tileText,fontWeight=if(has||filterDate==date)FontWeight.ExtraBold else FontWeight.Normal) } }
                                    } else Spacer(Modifier.weight(1f).aspectRatio(1f))
                                } } }
                                Text("Verde: entregues • Laranja: pendentes • Roxo: os dois • Azul: selecionado",style=MaterialTheme.typography.labelSmall)
                                TextButton(onClick={filterDate=today();visibleMonth=YearMonth.now();calendarMode=false}) { Text("Voltar para hoje") }
                            }
                            Text("${if(filterDate==today()) "Hoje, " else "Data selecionada: "}${displayDate(filterDate)}",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                            if(filterDate!=today()) TextButton(onClick={filterDate=today();visibleMonth=YearMonth.now()}) { Text("Voltar para hoje") }
                            if(!deliveredTab) {
                                Text("Colar pedido do WhatsApp",style=MaterialTheme.typography.titleSmall)
                                OutlinedTextField(
                                    value=importText,
                                    onValueChange={importText=it; importFeedback=""},
                                    label={Text("Cole aqui a mensagem copiada do WhatsApp")},
                                    modifier=Modifier.fillMaxWidth(),
                                    minLines=2,
                                    maxLines=4
                                )
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                    Button(onClick={
                                        val parsed=MessageParser.parseMany(importText)
                                        if(parsed.isNotEmpty()) {
                                            val prepared=parsed.map { parsedOrder ->
                                                val haystack=normalizeForMatch(parsedOrder.details+" "+parsedOrder.productName)
                                                val bed=beds.firstOrNull { b ->
                                                    val name=normalizeForMatch(b.name)
                                                    name.isNotBlank() && (haystack.contains(name) || name.split(" ").filter{it.length>3}.count{haystack.contains(it)}>=2)
                                                }
                                                val base=if(parsedOrder.date.isBlank()) parsedOrder.copy(date=filterDate) else parsedOrder
                                                if(bed!=null) base.copy(productId=bed.id,productName=bed.name,salePrice=if(base.salePrice>0)base.salePrice else bed.price,
                                                    bedItems=listOf(BedLine(bed.id,bed.name,1,bed.commission,if(base.salePrice>0)base.salePrice else bed.price)),amount=base.amount.ifBlank{money((if(base.salePrice>0)base.salePrice else bed.price)+base.freight)})
                                                else base
                                            }
                                            val seenImports=mutableSetOf<String>()
                                            val unique=prepared.filter { candidate ->
                                                if(candidate.phone.isBlank()) true else {
                                                    val key="${candidate.phone.filter{it.isDigit()}}|${candidate.date}|${normalizeForMatch(candidate.details)}"
                                                    val repeatedInBatch=!seenImports.add(key)
                                                    val alreadySaved=orders.any { existing ->
                                                        existing.phone.filter{it.isDigit()}==candidate.phone.filter{it.isDigit()} &&
                                                            existing.date==candidate.date && normalizeForMatch(existing.details)==normalizeForMatch(candidate.details)
                                                    }
                                                    !repeatedInBatch && !alreadySaved
                                                }
                                            }
                                            importPreview=unique
                                            importFeedback=if(unique.size<prepared.size) "${prepared.size-unique.size} possível(is) duplicado(s) ignorado(s). ${unique.size} pedido(s) para conferir." else "${unique.size} pedido(s) identificado(s). Confira os campos antes de salvar."
                                        } else importFeedback="Não consegui identificar um pedido. Confira o texto e tente novamente."
                                    },enabled=importText.isNotBlank()) { Text("Interpretar e conferir") }
                                    TextButton(onClick={importText="";importFeedback=""}){Text("Limpar")}
                                }
                                if(importFeedback.isNotBlank()) Text(importFeedback,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
                            }
                            val shown=orders.filter{it.delivered==deliveredTab}.filter{orderDay(it)==filterDate}.sortedWith(compareBy<Order>{it.sortOrder}.thenBy{it.time})
                            if(shown.isEmpty()) EmptyState(if(deliveredTab)"Nenhuma entrega concluída" else "Nenhum pedido pendente")
                            else Text("Segure e arraste para reorganizar. Toque para abrir o pedido em tela ampliada.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=90.dp)) { itemsIndexed(shown,key={_,it->it.id}) { index, o ->
                                var dragDistance by remember(o.id) { mutableFloatStateOf(0f) }
                                val currentShown by rememberUpdatedState(shown)
                                val currentOrders by rememberUpdatedState(orders)
                                val reorderModifier=Modifier.pointerInput(o.id) {
                                    detectDragGesturesAfterLongPress(onDragEnd={dragDistance=0f},onDragCancel={dragDistance=0f}) { change, amount ->
                                        change.consume(); dragDistance += amount.y
                                        val threshold=48.dp.toPx()
                                        val currentIndex=currentShown.indexOfFirst { it.id==o.id }
                                        if(dragDistance > threshold && currentIndex in 0 until currentShown.lastIndex) {
                                            val reordered=currentShown.toMutableList(); val item=reordered.removeAt(currentIndex); reordered.add(currentIndex+1,item)
                                            val orderMap=reordered.mapIndexed { i, value -> value.id to (i+1) }.toMap()
                                            saveOrders(currentOrders.map { value -> orderMap[value.id]?.let { value.copy(sortOrder=it) } ?: value })
                                            dragDistance=0f
                                        } else if(dragDistance < -threshold && currentIndex > 0) {
                                            val reordered=currentShown.toMutableList(); val item=reordered.removeAt(currentIndex); reordered.add(currentIndex-1,item)
                                            val orderMap=reordered.mapIndexed { i, value -> value.id to (i+1) }.toMap()
                                            saveOrders(currentOrders.map { value -> orderMap[value.id]?.let { value.copy(sortOrder=it) } ?: value })
                                            dragDistance=0f
                                        }
                                    }
                                }
                                OrderCard(o,reorderModifier,
                                onEdit={editingOrder=o;showOrder=true}, onFinish={finalizing=o}, onReopen={saveOrders(orders.map{if(it.id==o.id)it.copy(delivered=false,deliveredAt=0L) else it})},
                                onDelete={saveOrders(orders.filterNot{it.id==o.id})}, onShare={shareText(listOf(o),"Pedido")}, onWhats={openWhatsApp(o.phone)}, onMap={openMap(o)})
                            } }
                        }
                        Page.SALES -> { Spacer(Modifier.height(12.dp)); Text("Nossas vendas",style=MaterialTheme.typography.titleLarge); val linkedSales=orders.filter{it.delivered && (it.productId!=0L || it.sellerName.isNotBlank() || it.sellerCommission>0 || it.salePrice>0)}; SummaryCard("Total vendido",money(sales.sumOf{it.price}+linkedSales.sumOf{it.salePrice}),"Comissões: ${money(sales.sumOf{it.commission}+linkedSales.sumOf{it.sellerCommission})}")
                            LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=90.dp)) { items(sales.sortedByDescending{it.date},key={"sale-${it.id}"}) { s -> Card { Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) { if(s.sellerPhoto.isNotBlank()) AsyncImage(s.sellerPhoto,null,Modifier.size(42.dp).clip(CircleShape)) else Icon(Icons.Default.ShoppingBag,null,Modifier.size(42.dp)); Column(Modifier.weight(1f).padding(start=10.dp)) { Text(s.customer.ifBlank{"Venda sem cliente"},fontWeight=FontWeight.Bold); Text("${s.productName} • ${s.date}",style=MaterialTheme.typography.bodySmall); Text("Vendedor: ${s.sellerName.ifBlank{"Não informado"}}",style=MaterialTheme.typography.bodySmall) }; Column(horizontalAlignment=Alignment.End) { Text(money(s.price),fontWeight=FontWeight.Bold); Text("Comissão ${money(s.commission)}",style=MaterialTheme.typography.labelSmall) }; IconButton(onClick={saveSales(sales.filterNot{it.id==s.id})}){Icon(Icons.Default.Delete,"Excluir")} } } }; items(linkedSales,key={"order-sale-${it.id}"}) { o -> Card { Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.LocalShipping,null,Modifier.size(42.dp)); Column(Modifier.weight(1f).padding(start=10.dp)) { Text(o.customer.ifBlank{"Venda vinculada a pedido"},fontWeight=FontWeight.Bold); Text("${o.productName} • ${o.date}",style=MaterialTheme.typography.bodySmall); Text("Vendedor: ${o.sellerName.ifBlank{"Não informado"}}",style=MaterialTheme.typography.bodySmall) }; Column(horizontalAlignment=Alignment.End) { Text(money(o.salePrice),fontWeight=FontWeight.Bold); Text("Comissão ${money(o.sellerCommission)}",style=MaterialTheme.typography.labelSmall) } } } } }
                        }
                        Page.PEOPLE -> { Spacer(Modifier.height(12.dp)); Text("Equipe",style=MaterialTheme.typography.titleLarge); LazyColumn(contentPadding=PaddingValues(bottom=90.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { items(people) { p -> Card { Row(Modifier.fillMaxWidth().clickable{editingPerson=p}.padding(12.dp),verticalAlignment=Alignment.CenterVertically) { if(p.photo.isNotBlank()) AsyncImage(p.photo,null,Modifier.size(52.dp).clip(CircleShape)) else Icon(Icons.Default.AccountCircle,null,Modifier.size(52.dp)); Column(Modifier.weight(1f).padding(start=10.dp)) { Text(p.name,fontWeight=FontWeight.Bold); Text(listOfNotNull(if(p.isDriver)"Entregador ${money(p.deliveryFee)}/entrega" else null,if(p.isSeller)"Vendedor" else null).joinToString(" • "),style=MaterialTheme.typography.bodySmall); Text(p.phone,style=MaterialTheme.typography.labelSmall) }; IconButton(onClick={editingPerson=p}){Icon(Icons.Default.Edit,"Editar")}; IconButton(onClick={savePeople(people.filterNot{it.id==p.id})}){Icon(Icons.Default.Delete,"Excluir")} } } } } }
                        Page.PRODUCTS -> { Spacer(Modifier.height(12.dp)); Text("Cadastro de camas",style=MaterialTheme.typography.titleLarge); LazyColumn(contentPadding=PaddingValues(bottom=90.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { items(beds) { b -> Card { Row(Modifier.fillMaxWidth().clickable{editingBed=b}.padding(14.dp),verticalAlignment=Alignment.CenterVertically) { if(b.photo.isNotBlank()) AsyncImage(b.photo,null,Modifier.size(64.dp).clip(RoundedCornerShape(10.dp))) else Icon(Icons.Default.Inventory2,null,Modifier.size(48.dp)); Column(Modifier.weight(1f).padding(start=12.dp)) { Text(b.name,fontWeight=FontWeight.Bold); Text("Preço: ${money(b.price)}",style=MaterialTheme.typography.bodySmall); Text("Comissão: ${money(b.commission)}",style=MaterialTheme.typography.bodySmall) }; IconButton(onClick={editingBed=b}){Icon(Icons.Default.Edit,"Editar")}; IconButton(onClick={saveBeds(beds.filterNot{it.id==b.id})}){Icon(Icons.Default.Delete,"Excluir")} } } } } }
                        Page.FINANCE -> {
                            Spacer(Modifier.height(12.dp)); Text("Financeiro",style=MaterialTheme.typography.titleLarge)
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text("Período",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                                IconButton(onClick={financeCalendar=!financeCalendar}) { Icon(Icons.Default.CalendarMonth,"Selecionar dias no calendário") }
                            }
                            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick={financeStart=today();financeEnd=today();financeDates=""}) { Text("Dia") }
                                TextButton(onClick={val d=LocalDate.now();financeStart=d.with(DayOfWeek.MONDAY).toString();financeEnd=d.with(DayOfWeek.SUNDAY).toString();financeDates=""}) { Text("Semana") }
                                TextButton(onClick={val d=YearMonth.now();financeStart=d.atDay(1).toString();financeEnd=d.atEndOfMonth().toString();financeDates=""}) { Text("Mês") }
                            }
                            if(financeDates.isNotBlank()) Text("Dias selecionados: ${financeDates.split(",").filter{it.isNotBlank()}.joinToString(", ") { displayDate(it) }}",style=MaterialTheme.typography.bodySmall)
                            else Text(if(financeStart.isBlank() && financeEnd.isBlank()) "Todos os períodos" else "De ${financeStart.ifBlank{"…"}} até ${financeEnd.ifBlank{"…"}}",style=MaterialTheme.typography.bodySmall)
                            if(financeCalendar) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    IconButton(onClick={financeMonth=financeMonth.minusMonths(1)}) { Icon(Icons.Default.ChevronLeft,"Mês anterior") }
                                    Text("${financeMonth.month.getDisplayName(java.time.format.TextStyle.FULL,Locale("pt","BR")).replaceFirstChar{it.uppercase()}} ${financeMonth.year}",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                                    IconButton(onClick={financeMonth=financeMonth.plusMonths(1)}) { Icon(Icons.Default.ChevronRight,"Próximo mês") }
                                }
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) { listOf("D","S","T","Q","Q","S","S").forEach { Text(it,Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center) } }
                                val offset=financeMonth.atDay(1).dayOfWeek.value%7
                                val cells=((offset+financeMonth.lengthOfMonth()+6)/7)*7
                                (0 until cells/7).forEach { week -> Row(Modifier.fillMaxWidth()) { (0..6).forEach { col ->
                                    val day=week*7+col-offset+1
                                    if(day in 1..financeMonth.lengthOfMonth()) {
                                        val date=financeMonth.atDay(day).toString()
                                        val hasDelivered=orders.any{it.delivered && orderDay(it)==date}
                                        val hasPending=orders.any{!it.delivered && orderDay(it)==date}
                                        val hasSales=sales.any{it.date==date}
                                        val recorded=hasDelivered||hasPending||hasSales
                                        val chosen=date in financeDates.split(",").filter{it.isNotBlank()}
                                        val tileColor=when { chosen->Color(0xFF1769E0); hasDelivered&&hasPending->Color(0xFF7C3AED); hasDelivered->Color(0xFF16A34A); hasPending->Color(0xFFF59E0B); hasSales->Color(0xFF0891B2); else->MaterialTheme.colorScheme.surfaceVariant }
                                        val tileText=if(recorded||chosen) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        Surface(Modifier.weight(1f).padding(2.dp).aspectRatio(1f).clickable {
                                            val set=financeDates.split(",").filter{it.isNotBlank()}.toMutableSet()
                                            if(!set.add(date)) set.remove(date)
                                            financeDates=set.sorted().joinToString(","); financeStart="";financeEnd=""
                                        },shape=RoundedCornerShape(9.dp),color=tileColor) { Box(contentAlignment=Alignment.Center) { Text(day.toString(),color=tileText,fontWeight=if(chosen||recorded)FontWeight.ExtraBold else FontWeight.Normal) } }
                                    } else Spacer(Modifier.weight(1f).aspectRatio(1f))
                                } } }
                                Text("Verde: entregues • Laranja: pendentes • Roxo: ambos • Azul: selecionado • Ciano: vendas",style=MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick={financeStart="";financeEnd="";financeDates="";financePeople=emptySet()}) { Text("Limpar filtros") }
                            Text("Filtrar por funcionário (nenhum selecionado = todos)",style=MaterialTheme.typography.titleSmall)
                            people.forEach { person ->
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Checkbox(person.id in financePeople,{financePeople=if(it)financePeople+person.id else financePeople-person.id})
                                    Text(person.name)
                                }
                            }
                            val selectedDates=financeDates.split(",").map{it.trim()}.filter{it.isNotBlank()}.toSet()
                            fun inFinancePeriod(date:String):Boolean {
                                if(selectedDates.isNotEmpty()) return date in selectedDates
                                return (financeStart.isBlank() || date>=financeStart) && (financeEnd.isBlank() || date<=financeEnd)
                            }
                            val allPeriodSales=sales.filter{inFinancePeriod(it.date)}
                            val allPeriodDelivered=orders.filter{it.delivered && inFinancePeriod(orderDay(it))}
                            val periodSales=allPeriodSales.filter{financePeople.isEmpty() || it.sellerId in financePeople}
                            val periodDelivered=allPeriodDelivered.filter{o->financePeople.isEmpty() || o.deliveryPeople.any{it.id in financePeople} || o.sellerId in financePeople}
                            val linkedSales=periodDelivered.filter{it.productId!=0L || it.sellerName.isNotBlank() || it.sellerCommission>0 || it.salePrice>0}
                            val deliveredOtherOrders=periodDelivered.filter{it.productId==0L && it.sellerName.isBlank() && it.sellerCommission<=0 && it.salePrice<=0}
                            val bedRevenue=periodSales.sumOf{it.price}+linkedSales.sumOf{it.salePrice}
                            val freightRevenue=periodDelivered.sumOf{it.freight}
                            val otherOrderRevenue=deliveredOtherOrders.sumOf{num(it.amount)}
                            val grossRevenue=bedRevenue+freightRevenue+otherOrderRevenue
                            val sellerCommissions=periodSales.sumOf{it.commission}+linkedSales.filter{financePeople.isEmpty() || it.sellerId in financePeople}.sumOf{it.sellerCommission}
                            val driverPayout=periodDelivered.sumOf{o->o.deliveryPeople.filter{financePeople.isEmpty() || it.id in financePeople}.sumOf{it.fee}}
                            val teamPayout=sellerCommissions+driverPayout
                            SummaryCard("Faturamento dos pedidos",money(grossRevenue),"Vendas de produtos + fretes cobrados")
                            SummaryCard("Vendas de camas/produtos",money(bedRevenue),"Valor bruto dos produtos vendidos")
                            SummaryCard("Frete cobrado",money(freightRevenue),"Valor de frete registrado nos pedidos entregues")
                            SummaryCard("A pagar aos entregadores",money(driverPayout),"Soma dos valores configurados por entrega")
                            SummaryCard("Comissões dos vendedores",money(sellerCommissions),"Comissões registradas nas vendas")
                            SummaryCard("Total a pagar à equipe",money(teamPayout),"Entregadores + comissões dos vendedores")
                            Text("Resumo por pessoa",style=MaterialTheme.typography.titleMedium)
                            Column { people.filter{financePeople.isEmpty() || it.id in financePeople}.forEach { person ->
                                val driverPay=periodDelivered.sumOf{o->o.deliveryPeople.filter{it.id==person.id}.sumOf{it.fee}}
                                val sellerPay=periodSales.filter{it.sellerId==person.id}.sumOf{it.commission}+linkedSales.filter{it.sellerId==person.id}.sumOf{it.sellerCommission}
                                val sellerSales=periodSales.filter{it.sellerId==person.id}.sumOf{it.price}+linkedSales.filter{it.sellerId==person.id}.sumOf{it.salePrice}
                                ListItem(headlineContent={Text(person.name)},supportingContent={Text("Entregas: ${money(driverPay)} • Vendas: ${money(sellerSales)} • Comissão: ${money(sellerPay)}")},trailingContent={Text(money(driverPay+sellerPay),fontWeight=FontWeight.Bold)})
                            }
                                linkedSales.filter{it.sellerId==0L && it.sellerName.isNotBlank()}.groupBy{it.sellerName}.forEach { (sellerName, sellerOrders) ->
                                    val manualSales=sellerOrders.sumOf{it.salePrice}
                                    val manualCommission=sellerOrders.sumOf{it.sellerCommission}
                                    ListItem(headlineContent={Text(sellerName)},supportingContent={Text("Vendas: ${money(manualSales)} • Comissão: ${money(manualCommission)} • vendedor informado manualmente")},trailingContent={Text(money(manualCommission),fontWeight=FontWeight.Bold)})
                                }
                            }
                        }

                    }
                }
                }
            }
        }

        if(showOrder) OrderDialog(editingOrder, beds, filterDate, onDismiss={showOrder=false}, onSave={o -> saveOrders(if(editingOrder==null) orders+o else orders.map{if(it.id==o.id)o else it}); showOrder=false})
        if(importPreview.isNotEmpty()) ImportReviewDialog(importPreview,onDismiss={importPreview=emptyList()},onConfirm={reviewed ->
            val baseId=System.currentTimeMillis()*1000L
            val newOrders=reviewed.mapIndexed { index, item -> item.copy(id=baseId+index) }
            saveOrders(orders+newOrders); importPreview=emptyList(); importText=""
            importFeedback="${newOrders.size} pedido(s) salvo(s). Confira a lista antes de concluir as entregas."
        })
        if(showRegions) RegionSummaryDialog(orders.filter { !it.delivered && orderDay(it)==filterDate },onDismiss={showRegions=false},onMap={selected ->
            showRegions=false
            if(selected.isNotEmpty()) openRoute(selected)
        })
        if(finalizing!=null) FinishDialog(finalizing!!,people,beds,onDismiss={finalizing=null},onConfirm={updated -> saveOrders(orders.map{if(it.id==updated.id)updated else it}); finalizing=null})
        if(editingPerson!=null) PersonDialog(editingPerson!!,onDismiss={editingPerson=null},onSave={p -> savePeople(if(people.any{it.id==p.id})people.map{if(it.id==p.id)p else it}else people+p); editingPerson=null})
        if(editingBed!=null) BedDialog(editingBed!!,onDismiss={editingBed=null},onSave={b -> saveBeds(if(beds.any{it.id==b.id})beds.map{if(it.id==b.id)b else it}else beds+b); editingBed=null})
        if(showSale) SaleDialog(beds,people,onDismiss={showSale=false},onSave={s->saveSales(sales+s);showSale=false})
        if(shareQueue.isNotEmpty()) AlertDialog(
            onDismissRequest={shareQueue=emptyList()}, title={Text("Compartilhar pedidos individualmente")},
            text={Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Cada botão abre o compartilhamento de apenas um pedido.",style=MaterialTheme.typography.bodySmall)
                shareQueue.forEach { item ->
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(item.customer.ifBlank{"Cliente sem nome"},fontWeight=FontWeight.Bold); Text(item.neighborhood.ifBlank{"Bairro não informado"},style=MaterialTheme.typography.bodySmall) }
                        TextButton(onClick={shareText(listOf(item),"Pedido");shareQueue=shareQueue.filterNot{it.id==item.id}}){Text("Compartilhar")}
                    }
                    Divider()
                }
            }}, confirmButton={TextButton(onClick={shareQueue=emptyList()}){Text("Fechar")}}
        )
        if(showSettings) AlertDialog(
            onDismissRequest={showSettings=false}, title={Text("Configurações de aparência")},
            text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("Cor principal",fontWeight=FontWeight.Bold)
                listOf("blue" to "Azul (padrão)","green" to "Verde","purple" to "Roxo","yellow" to "Amarelo").forEach { (key,label) ->
                    Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(accent==key,{accent=key;OrderStore.setAccent(ctx,key)}); Text(label) }
                }
                Divider()
                Row(verticalAlignment=Alignment.CenterVertically) { Text("Modo escuro",Modifier.weight(1f)); Switch(dark,{dark=it;OrderStore.setDarkMode(ctx,it)}) }
                Divider()
                Text("Fonte",fontWeight=FontWeight.Bold)
                listOf("system" to "Padrão","sans" to "Moderna","serif" to "Clássica","mono" to "Monoespaçada").forEach { (key,label) ->
                    Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(fontChoice==key,{fontChoice=key;OrderStore.setFont(ctx,key)}); Text(label) }
                }
                Text("Tamanho das letras: ${when {fontScale<0.95f->"Pequeno";fontScale>1.05f->"Grande";else->"Normal"}}")
                Slider(value=fontScale,onValueChange={fontScale=it},onValueChangeFinished={OrderStore.setFontScale(ctx,fontScale)},valueRange=0.85f..1.25f)
            }}, confirmButton={TextButton(onClick={OrderStore.setFontScale(ctx,fontScale);showSettings=false}){Text("Concluir")}}
        )
    }

    private fun shareText(list: List<Order>, title: String) {
        if(list.isEmpty()) return
        val body=list.joinToString("\n\n") { o -> "CLIENTE: ${o.customer}\nCONTATO 1: ${o.phone}\nCONTATO 2: ${o.contact2}\nENDEREÇO: ${o.address}\nBAIRRO: ${o.neighborhood}\nCIDADE: ${o.city}\nREFERÊNCIA: ${o.reference}\nPEDIDO: ${o.details}\nVALOR DA CAMA: ${money(o.salePrice)}\nPAGAMENTO: ${if(o.paymentMethod=="Cartão de crédito") "${o.paymentMethod} — ${o.paymentInstallments}x" else o.paymentMethod}\nDATA: ${o.date} ${o.time}\nFRETE: ${money(o.freight)}\nVALOR TOTAL: ${o.amount}\nSTATUS: ${if(o.delivered)"ENTREGUE" else "PENDENTE"}" }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type="text/plain";putExtra(Intent.EXTRA_SUBJECT,"$title - Entrega Fácil");putExtra(Intent.EXTRA_TEXT,body)},"Compartilhar por"))
    }
    private fun openWhatsApp(phone: String) {
        var digits=phone.filter{it.isDigit()}
        // Remove o zero de operadora/DDD (ex.: 085...) e normaliza para o padrão internacional.
        if(digits.startsWith("0") && digits.length in 11..13) digits=digits.drop(1)
        val number=when {
            digits.startsWith("55") && digits.length in 12..13 -> digits
            digits.length in 10..11 -> "55$digits"
            else -> ""
        }
        if(number.isBlank()) {
            android.widget.Toast.makeText(this,"Confira o telefone do cliente com DDD e código do país.",android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val uri=Uri.parse("https://wa.me/$number")
        val packages=listOf("com.whatsapp","com.whatsapp.w4b")
        for(pkg in packages) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW,uri).setPackage(pkg))
                return
            } catch (_: android.content.ActivityNotFoundException) { /* tenta o próximo app */ }
        }
        try { startActivity(Intent(Intent.ACTION_VIEW,uri)) }
        catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(this,"Não foi possível abrir o WhatsApp ou o navegador.",android.widget.Toast.LENGTH_LONG).show()
        }
    }
    private fun openMap(o: Order) {
        val address=listOf(o.address,o.neighborhood,o.city.ifBlank{NeighborhoodCatalog.city(o.neighborhood,o.address)},o.reference,"Ceará","Brasil").filter{it.isNotBlank()}.distinct().joinToString(", ")
        if(address.isBlank()) return
        val encoded=Uri.encode(address)
        val wazeUrl="https://waze.com/ul?q=$encoded&navigate=yes"
        val mapsUrl="https://www.google.com/maps/dir/?api=1&destination=$encoded&travelmode=driving"
        android.app.AlertDialog.Builder(this)
            .setTitle("Como deseja navegar?")
            .setItems(arrayOf("Abrir no Waze", "Abrir no Google Maps")) { _, which ->
                if(which==0) launchNavigation(wazeUrl, "com.waze") else launchNavigation(mapsUrl, "com.google.android.apps.maps")
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun openRoute(list: List<Order>) {
        val destinations=list.distinctBy{it.id}.map { order ->
            listOf(order.address,order.neighborhood,order.city.ifBlank{NeighborhoodCatalog.city(order.neighborhood,order.address)},order.reference,"Ceará","Brasil")
                .filter{it.isNotBlank()}.distinct().joinToString(", ")
        }.filter{it.isNotBlank()}.take(10)
        if(destinations.isEmpty()) {
            android.widget.Toast.makeText(this,"Os pedidos desta região não têm endereço suficiente para abrir o mapa.",android.widget.Toast.LENGTH_LONG).show()
            return
        }
        // Sem origem explícita: o Maps usa a localização atual e inclui todos os pedidos como paradas.
        val destination=Uri.encode(destinations.last())
        val waypoints=destinations.dropLast(1).joinToString("|") { Uri.encode(it) }
        val mapsUrl="https://www.google.com/maps/dir/?api=1&destination=$destination"+
            (if(waypoints.isNotBlank()) "&waypoints=$waypoints" else "")+"&travelmode=driving&dir_action=navigate"
        launchNavigation(mapsUrl,"com.google.android.apps.maps")
    }

    private fun launchNavigation(url: String, packageName: String) {
        val uri=Uri.parse(url)
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(packageName))
        } catch (_: android.content.ActivityNotFoundException) {
            try { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            catch (_: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(this, "Não foi possível abrir o aplicativo de mapas.", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
}

private fun inWeek(dateText:String, anchorText:String):Boolean {
    return try { val date=LocalDate.parse(dateText); val anchor=LocalDate.parse(anchorText); val monday=anchor.with(DayOfWeek.MONDAY); !date.isBefore(monday) && !date.isAfter(monday.plusDays(6)) } catch (_:DateTimeParseException) { false }
}

@Composable private fun ImportReviewDialog(initial:List<Order>,onDismiss:()->Unit,onConfirm:(List<Order>)->Unit) {
    val reviewed=remember(initial) { mutableStateListOf<Order>().apply { addAll(initial) } }
    AlertDialog(
        onDismissRequest=onDismiss,
        title={Text("Conferir pedidos importados (${reviewed.size})")},
        text={
            Column(Modifier.heightIn(max=560.dp).width(360.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Confira os dados reconhecidos. Campos vazios ou duvidosos podem ser corrigidos antes de salvar.",style=MaterialTheme.typography.bodySmall)
                LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(reviewed,key={index,item->"${item.id}-$index"}) { index, order ->
                        Card {
                            Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Text("Pedido ${index+1}",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                                    IconButton(onClick={reviewed.removeAt(index)}) { Icon(Icons.Default.Delete,"Remover pedido") }
                                }
                                ImportReviewField("Cliente",order.customer){reviewed[index]=reviewed[index].copy(customer=it)}
                                ImportReviewField("Contato 1",order.phone){reviewed[index]=reviewed[index].copy(phone=it)}
                                ImportReviewField("Contato 2",order.contact2){reviewed[index]=reviewed[index].copy(contact2=it)}
                                ImportReviewField("Endereço",order.address){reviewed[index]=reviewed[index].copy(address=it)}
                                ImportReviewField("Bairro",order.neighborhood){reviewed[index]=reviewed[index].copy(neighborhood=it)}
                                ImportReviewField("Cidade",order.city){reviewed[index]=reviewed[index].copy(city=it)}
                                ImportReviewField("Referência",order.reference){reviewed[index]=reviewed[index].copy(reference=it)}
                                ImportReviewField("Produto / pedido",order.details){reviewed[index]=reviewed[index].copy(details=it)}
                                ImportReviewField("Valor da cama",if(order.salePrice>0)order.salePrice.toString() else ""){reviewed[index]=reviewed[index].copy(salePrice=num(it),amount=(num(it)+reviewed[index].freight).toString(),bedItems=reviewed[index].bedItems.mapIndexed{bi,b->if(bi==0)b.copy(unitPrice=num(it)) else b})}
                                ImportReviewField("Frete",order.freight.toString()){reviewed[index]=reviewed[index].copy(freight=num(it),amount=(reviewed[index].salePrice+num(it)).toString())}
                                ImportReviewField("Valor total",order.amount){reviewed[index]=reviewed[index].copy(amount=it)}
                                ImportReviewField("Forma de pagamento",order.paymentMethod){reviewed[index]=reviewed[index].copy(paymentMethod=it)}
                                if(order.paymentMethod.contains("crédito",true) || order.paymentMethod.contains("credito",true)) {
                                    ImportReviewField("Parcelas (1 a 12)",order.paymentInstallments.toString()){reviewed[index]=reviewed[index].copy(paymentInstallments=it.toIntOrNull()?.coerceIn(1,12)?:1)}
                                }
                                val missing=listOf(order.customer,order.phone,order.neighborhood,order.details).count{it.isBlank()}
                                if(missing>0) Text("Atenção: $missing informação(ões) principal(is) não identificada(s).",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.labelSmall)
                                else Text("Informações principais identificadas",color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton={Button(onClick={onConfirm(reviewed.toList())},enabled=reviewed.isNotEmpty()){Text("Salvar pedidos")}},
        dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}}
    )
}

private suspend fun resolveOrderRegion(context: android.content.Context, order: Order): String = withContext(Dispatchers.IO) {
    val known=NeighborhoodCatalog.find(order.neighborhood,order.address+" "+order.city)
    if (known?.zone == NeighborhoodCatalog.Zone.METRO) return@withContext "${known.city} • Região Metropolitana"
    val query=listOf(order.address,order.neighborhood,order.city,order.reference,"Ceará","Brasil").filter{it.isNotBlank()}.distinct().joinToString(", ")
    if (query.isBlank() || !Geocoder.isPresent()) return@withContext NeighborhoodCatalog.zoneLabel(order.neighborhood,order.address)
    try {
        @Suppress("DEPRECATION")
        val found=Geocoder(context,Locale("pt","BR")).getFromLocationName(query,1)?.firstOrNull()
        if (found==null) return@withContext NeighborhoodCatalog.zoneLabel(order.neighborhood,order.address)
        val latDelta=found.latitude-(-3.7319)
        val lonDelta=(found.longitude-(-38.5267))*cos(Math.toRadians(-3.7319))
        val zone=when {
            abs(latDelta)<0.012 && abs(lonDelta)<0.012 -> "Centro de Fortaleza"
            abs(latDelta)>=abs(lonDelta) && latDelta>0 -> "Norte de Fortaleza"
            abs(latDelta)>=abs(lonDelta) -> "Sul de Fortaleza"
            lonDelta>0 -> "Leste de Fortaleza"
            else -> "Oeste de Fortaleza"
        }
        zone
    } catch (_: Exception) { NeighborhoodCatalog.zoneLabel(order.neighborhood,order.address) }
}

@Composable private fun RegionSummaryDialog(orders:List<Order>,onDismiss:()->Unit,onMap:(List<Order>)->Unit) {
    val context=LocalContext.current
    var resolved by remember(orders) { mutableStateOf<Map<Long,String>>(emptyMap()) }
    var resolving by remember(orders) { mutableStateOf(true) }
    LaunchedEffect(orders) {
        resolved=withContext(Dispatchers.IO) { orders.associate { it.id to resolveOrderRegion(context,it) } }
        resolving=false
    }
    val groups=orders.groupBy { resolved[it.id] ?: NeighborhoodCatalog.zoneLabel(it.neighborhood,it.address) }.toSortedMap()
    AlertDialog(
        onDismissRequest=onDismiss,
        title={Text("Entregas por região")},
        text={
            Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("O app tenta localizar cada endereço para classificar Norte, Sul, Leste ou Oeste em relação ao centro de Fortaleza. Se não houver geocodificação disponível, usa o catálogo offline de bairros como referência.",style=MaterialTheme.typography.bodySmall)
                if(resolving) Row(verticalAlignment=Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp); Spacer(Modifier.width(8.dp)); Text("Conferindo posições dos endereços…",style=MaterialTheme.typography.bodySmall) }
                if(groups.isEmpty()) Text("Não há entregas pendentes nesta data.")
                groups.forEach { (zone,items) ->
                    Card {
                        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text("$zone • ${items.size} pedido(s)",fontWeight=FontWeight.Bold)
                            items.forEach { order ->
                                Text("${order.neighborhood.ifBlank{"Bairro não identificado"}} — ${order.customer.ifBlank{"Cliente sem nome"}}",style=MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick={onMap(items)}) { Icon(Icons.Default.Map,null); Spacer(Modifier.width(5.dp)); Text("Abrir esta região no mapa") }
                        }
                    }
                }
            }
        },
        confirmButton={TextButton(onClick=onDismiss){Text("Fechar")}}
    )
}

@Composable private fun ImportReviewField(label:String,value:String,onChange:(String)->Unit) { OutlinedTextField(value=value,onValueChange=onChange,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true) }

@Composable private fun EmptyState(msg:String) { Box(Modifier.fillMaxWidth().padding(32.dp),contentAlignment=Alignment.Center) { Text(msg,color=MaterialTheme.colorScheme.onSurfaceVariant) } }
@Composable private fun SummaryCard(title:String,value:String,detail:String) { Card(Modifier.fillMaxWidth().padding(vertical=5.dp)) { Column(Modifier.padding(15.dp)) { Text(title,style=MaterialTheme.typography.labelLarge); Text(value,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary); Text(detail,style=MaterialTheme.typography.bodySmall) } } }
@Composable private fun OrderCard(o:Order,modifier:Modifier=Modifier,onEdit:()->Unit,onFinish:()->Unit,onReopen:()->Unit,onDelete:()->Unit,onShare:()->Unit,onWhats:()->Unit,onMap:()->Unit) {
    var expanded by remember(o.id) { mutableStateOf(false) }
    Card(modifier.fillMaxWidth().animateContentSize().clickable { expanded=!expanded }) {
        Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Text(o.customer.ifBlank{"Cliente não identificado"},style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.ExtraBold)
                    Text(o.neighborhood.ifBlank{"Bairro não informado"},style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                    if(o.city.isNotBlank()) Text(o.city,style=MaterialTheme.typography.bodySmall)
                    Text("${o.date} ${o.time}",style=MaterialTheme.typography.labelSmall)
                }
                AssistChip(onClick={expanded=!expanded},label={Text(if(o.delivered)"Entregue" else "Pendente")},leadingIcon={Icon(if(o.delivered)Icons.Default.CheckCircle else Icons.Default.Schedule,null)})
            }
            if(expanded) {
                if(o.delivered) Text("Entregue em: ${if(o.deliveredAt>0) displayDate(orderDay(o)) else "Data antiga não registrada"}",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                if(o.address.isNotBlank()) Text("Endereço: ${o.address}")
                if(o.phone.isNotBlank()) Text("Contato 1: ${o.phone}")
                if(o.contact2.isNotBlank()) Text("Contato 2: ${o.contact2}")
                if(o.productName.isNotBlank()) Text("Produto: ${o.productName}",fontWeight=FontWeight.Medium)
                if(o.details.isNotBlank() && normalizeForMatch(o.details)!=normalizeForMatch(o.productName)) Text("Detalhes: ${o.details}")
                if(o.neighborhood.isNotBlank()) Text("Região: ${NeighborhoodCatalog.zoneLabel(o.neighborhood,o.address)}",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.secondary)
                if(o.reference.isNotBlank()) Text("Referência: ${o.reference}")
                if(o.amount.isNotBlank()) Text("Total do pedido: ${o.amount}",fontWeight=FontWeight.Bold)
                if(o.paymentMethod.isNotBlank()) Text("Pagamento: ${if(o.paymentMethod=="Cartão de crédito") "${o.paymentMethod} — ${o.paymentInstallments}x" else o.paymentMethod}",style=MaterialTheme.typography.bodySmall)
                if(o.delivered && (o.deliveryPeople.isNotEmpty()||o.sellerName.isNotBlank())) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        o.deliveryPeople.take(4).forEach { person ->
                            if(person.photo.isNotBlank()) AsyncImage(person.photo,null,Modifier.size(36.dp).clip(CircleShape))
                            else Icon(Icons.Default.AccountCircle,null,Modifier.size(36.dp))
                        }
                        if(o.sellerName.isNotBlank()) {
                            if(o.sellerPhoto.isNotBlank()) AsyncImage(o.sellerPhoto,null,Modifier.size(36.dp).clip(CircleShape))
                            else Icon(Icons.Default.Badge,null,Modifier.size(36.dp))
                        }
                        Text("${o.deliveryPeople.joinToString(", "){it.name}}${if(o.sellerName.isNotBlank()) " • ${o.sellerName}" else ""}",style=MaterialTheme.typography.labelSmall)
                    }
                }
            } else {
                Text("Toque para ver os detalhes",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement=Arrangement.spacedBy(2.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onEdit){Icon(Icons.Default.Edit,"Editar")}
                if(o.phone.isNotBlank()) IconButton(onClick=onWhats){Icon(Icons.Default.Chat,"WhatsApp")}
                if(o.address.isNotBlank() || o.neighborhood.isNotBlank() || o.city.isNotBlank()) IconButton(onClick=onMap){Icon(Icons.Default.Map,"Mapa")}
                IconButton(onClick=onShare){Icon(Icons.Default.Share,"Compartilhar")}
                Spacer(Modifier.weight(1f))
                if(o.delivered) OutlinedButton(onClick=onReopen){Text("Reabrir")} else Button(onClick=onFinish){Text("Concluir")}
                IconButton(onClick=onDelete){Icon(Icons.Default.Delete,"Excluir")}
            }
        }
    }
}

@Composable private fun OrderDetailDialog(order:Order,onDismiss:()->Unit,onEdit:()->Unit,onFinish:()->Unit,onMap:()->Unit,onWhats:()->Unit,onShare:()->Unit,onReopen:()->Unit) {
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxWidth().fillMaxHeight(.94f).padding(8.dp),shape=RoundedCornerShape(22.dp),color=MaterialTheme.colorScheme.surface,tonalElevation=6.dp) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Detalhes do pedido",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    IconButton(onClick=onDismiss){Icon(Icons.Default.Close,"Fechar")}
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text(order.customer.ifBlank{"Cliente não identificado"},style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.ExtraBold)
                    Text(if(order.delivered)"ENTREGUE" else "PENDENTE",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
                    DetailLine("Produto / pedido",order.productName.ifBlank{order.details})
                    DetailLine("Contato 1",order.phone); DetailLine("Contato 2",order.contact2)
                    DetailLine("Endereço",order.address); DetailLine("Bairro",order.neighborhood); DetailLine("Cidade",order.city); DetailLine("Referência",order.reference)
                    DetailLine("Pagamento",if(order.paymentMethod=="Cartão de crédito")"${order.paymentMethod} • ${order.paymentInstallments}x" else order.paymentMethod)
                    if(order.salePrice>0) DetailLine("Valor da cama",money(order.salePrice))
                    DetailLine("Frete",money(order.freight)); DetailLine("Total do pedido",if(order.amount.isBlank())money(order.salePrice+order.freight) else money(num(order.amount)))
                    DetailLine("Data",displayDate(order.date)); DetailLine("Horário",order.time)
                    if(order.sellerName.isNotBlank()) DetailLine("Vendedor",order.sellerName)
                    if(order.sellerCommission>0) DetailLine("Comissão do vendedor",money(order.sellerCommission))
                    if(order.deliveryPeople.isNotEmpty()) DetailLine("Entregadores",order.deliveryPeople.joinToString(", "){it.name})
                }
                Divider()
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick=onEdit){Icon(Icons.Default.Edit,"Editar")}
                    if(order.phone.isNotBlank()) IconButton(onClick=onWhats){Icon(Icons.Default.Chat,"WhatsApp")}
                    IconButton(onClick=onMap){Icon(Icons.Default.Map,"Mapa")}
                    IconButton(onClick=onShare){Icon(Icons.Default.Share,"Compartilhar")}
                    Spacer(Modifier.weight(1f))
                    if(order.delivered) OutlinedButton(onClick=onReopen){Text("Reabrir")} else Button(onClick=onFinish){Text("Concluir")}
                }
            }
        }
    }
}

@Composable private fun DetailLine(label:String,value:String) {
    if(value.isNotBlank()) Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
        Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
        Text(value,style=MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun OrderDialog(old:Order?,beds:List<BedProduct>,defaultDate:String,onDismiss:()->Unit,onSave:(Order)->Unit) {
    var customer by remember(old?.id){mutableStateOf(old?.customer?:"")}; var phone by remember(old?.id){mutableStateOf(old?.phone?:"")}; var contact2 by remember(old?.id){mutableStateOf(old?.contact2?:"")}; var address by remember(old?.id){mutableStateOf(old?.address?:"")}; var neighborhood by remember(old?.id){mutableStateOf(old?.neighborhood?:"")}; var city by remember(old?.id){mutableStateOf(old?.city?:"")}; var reference by remember(old?.id){mutableStateOf(old?.reference?:"")}; var details by remember(old?.id){mutableStateOf(old?.details?.takeIf{it.isNotBlank()} ?: old?.productName.orEmpty())}; var showOrderDatePicker by remember(old?.id){mutableStateOf(false)}; var freight by remember(old?.id){ mutableStateOf(
        if(old!=null && old.freight>0) old.freight.toString()
        else if(old?.bedItems?.any{it.unitPrice>0}==true) (num(old.amount)-old.bedItems.sumOf{it.quantity*it.unitPrice}).coerceAtLeast(0.0).toString()
        else if(old!=null && old.bedItems.isEmpty() && old.salePrice>0 && beds.none { b ->
            val oldText=normalizeForMatch(old.productName+" "+old.details)
            val bedName=normalizeForMatch(b.name)
            bedName.isNotBlank() && (oldText.contains(bedName) || bedName.split(" ").filter{it.length>3}.count{oldText.contains(it)}>=2)
        }) (num(old.amount)-old.salePrice).coerceAtLeast(0.0).toString()
        else if(old?.bedItems?.isEmpty()!=false) {
            val oldText=normalizeForMatch((old?.productName.orEmpty())+" "+(old?.details.orEmpty()))
            val inferredBed=beds.firstOrNull { it.name.isNotBlank() && oldText.contains(normalizeForMatch(it.name)) }
            if(inferredBed!=null) (num(old?.amount.orEmpty())-inferredBed.price).coerceAtLeast(0.0).toString() else old?.amount?:""
        } else ""
    ) }; var date by remember(old?.id,defaultDate){mutableStateOf(old?.date?:defaultDate)}; var time by remember(old?.id){mutableStateOf(old?.time?:"")}; var payment by remember(old?.id){mutableStateOf(old?.paymentMethod?.ifBlank{""} ?: "Pix")}; var installments by remember(old?.id){mutableIntStateOf((old?.paymentInstallments?:1).coerceIn(1,12))}
    val orderDatePickerState = rememberDatePickerState(
        initialSelectedDateMillis = runCatching {
            LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrDefault(System.currentTimeMillis())
    )
    val commissionOverrides=remember(old?.id) { mutableStateMapOf<Long,String>().apply { old?.bedItems?.forEach{put(it.productId,it.unitCommission.toString())} } }
    val priceOverrides=remember(old?.id) { mutableStateMapOf<Long,String>().apply { old?.bedItems?.filter{it.unitPrice>0}?.forEach{put(it.productId,it.unitPrice.toString())} } }
    val oldTextForBedMatch=normalizeForMatch((old?.productName.orEmpty())+" "+(old?.details.orEmpty()))
    val detectedOldBed=beds.firstOrNull { it.name.isNotBlank() && oldTextForBedMatch.contains(normalizeForMatch(it.name)) }
    val quantities=remember(old?.id) { mutableStateMapOf<Long,String>().apply {
        old?.bedItems?.forEach{put(it.productId,it.quantity.toString())}
        if(isEmpty() && old!=null && old.productId!=0L) put(old.productId,"1")
        else if(isEmpty() && detectedOldBed!=null) put(detectedOldBed.id,"1")
    } }
    var manualBedAmount by remember(old?.id) { mutableStateOf(if(old!=null && old.bedItems.isEmpty() && detectedOldBed==null && old.salePrice>0) old.salePrice.toString() else "") }
    val selectedBeds=beds.filter{(quantities[it.id]?.toIntOrNull() ?: 0)>0}.map{b->BedLine(b.id,b.name,(quantities[b.id]?.toIntOrNull() ?: 1).coerceAtLeast(1),commissionOverrides[b.id]?.let{num(it)} ?: b.commission,priceOverrides[b.id]?.let{num(it)} ?: b.price)}
    val estimatedCommission=selectedBeds.sumOf{it.quantity*it.unitCommission}
    val bedTotal=selectedBeds.sumOf{it.quantity*it.unitPrice}
    val manualProductValue=if(selectedBeds.isEmpty()) num(manualBedAmount) else 0.0
    val freightValue=num(freight)
    val liveTotal=bedTotal + manualProductValue + freightValue
    AlertDialog(onDismissRequest=onDismiss,title={Text(if(old==null)"Novo pedido" else "Editar pedido")},text={Column(Modifier.heightIn(max=560.dp).width(340.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) { LazyColumn(Modifier.weight(1f).fillMaxWidth()) { item {
        Field("Cliente",customer){customer=it}; Field("Contato 1",phone){phone=it}; Field("Contato 2",contact2){contact2=it}; Field("Endereço",address){address=it}; Field("Bairro",neighborhood){neighborhood=it}; Field("Cidade",city){city=it}; Field("Referência",reference){reference=it}; Field("Produto / observações",details){details=it}
        if(selectedBeds.isEmpty()) Field("Valor da cama / produto (R$)",manualBedAmount){manualBedAmount=it}
        Field("Frete (R$)",freight){freight=it}
        Text("Forma de pagamento",fontWeight=FontWeight.Bold)
        var paymentExpanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(expanded=paymentExpanded,onExpandedChange={paymentExpanded=it}) {
            OutlinedTextField(payment,{},Modifier.menuAnchor().fillMaxWidth(),readOnly=true,label={Text("Pagamento")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(paymentExpanded)})
            ExposedDropdownMenu(expanded=paymentExpanded,onDismissRequest={paymentExpanded=false}) { listOf("Cartão de crédito","Cartão de débito","Pix","Dinheiro").forEach { opt -> DropdownMenuItem(text={Text(opt)},onClick={payment=opt;paymentExpanded=false}) } }
        }
        if(payment=="Cartão de crédito") {
            Text("Número de parcelas",fontWeight=FontWeight.Bold)
            var installmentsExpanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded=installmentsExpanded,onExpandedChange={installmentsExpanded=it}) {
                OutlinedTextField("${installments}x",{},Modifier.menuAnchor().fillMaxWidth(),readOnly=true,label={Text("Parcelamento")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(installmentsExpanded)})
                ExposedDropdownMenu(expanded=installmentsExpanded,onDismissRequest={installmentsExpanded=false}) {
                    (1..12).forEach { n -> DropdownMenuItem(text={Text(if(n==1) "À vista (1x)" else "${n}x")},onClick={installments=n;installmentsExpanded=false}) }
                }
            }
        }
        Text("Valor das camas/produtos: ${money(bedTotal+manualProductValue)}",fontWeight=FontWeight.Medium)
        Text("Frete: ${money(freightValue)}",fontWeight=FontWeight.Medium)
        Text("Total do pedido: ${money(liveTotal)}",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
        Text("Comissão estimada (informação interna): ${money(estimatedCommission)}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.secondary)
        Text("Data do pedido",fontWeight=FontWeight.Bold)
        OutlinedButton(onClick={showOrderDatePicker=true},modifier=Modifier.fillMaxWidth()) {
            Icon(Icons.Default.CalendarMonth,contentDescription=null)
            Spacer(Modifier.width(8.dp))
            Text(displayDate(date))
        }
        Text("Você pode escolher uma data passada, hoje ou futura.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Field("Horário",time){time=it}
        Text("Camas neste pedido",style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Bold)
        beds.forEach { bed -> Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(checked=quantities.containsKey(bed.id),onCheckedChange={checked->if(checked) quantities[bed.id]="1" else quantities.remove(bed.id)})
                if(bed.photo.isNotBlank()) AsyncImage(bed.photo,null,Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)))
                Column(Modifier.weight(1f).padding(start=8.dp)) {
                    Text(bed.name,fontWeight=FontWeight.Medium)
                    Text("Preço ${money(bed.price)} • Comissão ${money(bed.commission)}",style=MaterialTheme.typography.labelSmall)
                }
            }
            if(quantities.containsKey(bed.id)) {
                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    OutlinedTextField(value=quantities[bed.id]?:"1",onValueChange={v->quantities[bed.id]=v.filter{it.isDigit()}.take(3)},label={Text("Qtd.")},modifier=Modifier.weight(.75f),singleLine=true)
                    OutlinedTextField(value=priceOverrides[bed.id]?:bed.price.toString(),onValueChange={priceOverrides[bed.id]=it.filter{c->c.isDigit()||c==','||c=='.'}},label={Text("Preço unit.")},modifier=Modifier.weight(1.2f),singleLine=true)
                    OutlinedTextField(value=commissionOverrides[bed.id]?:bed.commission.toString(),onValueChange={commissionOverrides[bed.id]=it.filter{c->c.isDigit()||c==','||c=='.'}},label={Text("Comissão")},modifier=Modifier.weight(1.2f),singleLine=true)
                }
            }
        } }
        Text("Comissão estimada: ${money(estimatedCommission)}",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
        
    } } } },confirmButton={Button(onClick={val first=selectedBeds.firstOrNull(); onSave((old?:Order()).copy(customer=customer,phone=phone,contact2=contact2,address=address,neighborhood=neighborhood,city=city,reference=reference,freight=freightValue,details=details.ifBlank{selectedBeds.joinToString(" + "){it.name}},amount=money(liveTotal),date=date,time=time,paymentMethod=payment,paymentInstallments=if(payment=="Cartão de crédito") installments else 1,productId=first?.productId?:0L,productName=selectedBeds.joinToString(" + "){if(it.quantity>1)"${it.name} x${it.quantity}" else it.name},salePrice=bedTotal+manualProductValue,bedItems=selectedBeds))}){Text("Salvar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
    if(showOrderDatePicker) {
        DatePickerDialog(
            onDismissRequest={showOrderDatePicker=false},
            confirmButton={TextButton(onClick={
                orderDatePickerState.selectedDateMillis?.let { millis ->
                    date=java.time.Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                }
                showOrderDatePicker=false
            }){Text("Confirmar")}},
            dismissButton={TextButton(onClick={showOrderDatePicker=false}){Text("Cancelar")}}
        ) { DatePicker(state=orderDatePickerState,showModeToggle=true) }
    }
}

private fun normalizeForMatch(value:String)=java.text.Normalizer.normalize(value,java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"),"").lowercase(Locale.ROOT).trim()

@Composable private fun FinishDialog(order:Order,people:List<Person>,beds:List<BedProduct>,onDismiss:()->Unit,onConfirm:(Order)->Unit) {
    var selected by remember{mutableStateOf(order.deliveryPeople.map{it.id}.toSet())}
    var seller by remember{mutableLongStateOf(order.sellerId)}
    var manualSellerName by remember(order.id){mutableStateOf(order.sellerName.takeIf{it.isNotBlank() && order.sellerId==0L}.orEmpty())}
    val drivers=people.filter{it.isDriver}; val sellers=people.filter{it.isSeller}
    val matchedBed=beds.firstOrNull{it.id==order.productId} ?: beds.firstOrNull { b ->
        val haystack=normalizeForMatch(order.productName+" "+order.details)
        val name=normalizeForMatch(b.name)
        b.name.isNotBlank() && (haystack.contains(name) || name.split(" ").filter{it.length>3}.count{haystack.contains(it)}>=2)
    }
    val orderCommission=if(order.bedItems.isNotEmpty()) order.bedItems.sumOf{it.quantity*it.unitCommission} else matchedBed?.commission?:0.0
    var commissionInput by remember(order.id) { mutableStateOf(if(order.sellerCommission>0) order.sellerCommission.toString() else if(orderCommission>0) orderCommission.toString() else "") }
    val total=drivers.filter{it.id in selected}.sumOf{it.deliveryFee}; val chosenSeller=sellers.firstOrNull{it.id==seller}; val effectiveSellerName=chosenSeller?.name ?: manualSellerName.trim()
    AlertDialog(onDismissRequest=onDismiss,title={Text("Concluir entrega")},text={Column(Modifier.heightIn(max=500.dp).width(330.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Text("Quem fez a entrega? (opcional)",fontWeight=FontWeight.Bold)
        LazyColumn(Modifier.weight(1f,false)) { items(drivers) { p -> Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(p.id in selected,{selected=if(it)selected+p.id else selected-p.id}); if(p.photo.isNotBlank()) AsyncImage(p.photo,null,Modifier.size(34.dp).clip(CircleShape)); Column { Text(p.name); Text("${money(p.deliveryFee)} por entrega",style=MaterialTheme.typography.labelSmall) } } } }
        Text("Quem vendeu? (opcional)",fontWeight=FontWeight.Bold)
        Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(seller==0L,{seller=0L}); Text("Não informar vendedor") }
        sellers.forEach{p->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(seller==p.id,{seller=p.id;manualSellerName="";commissionInput=orderCommission.toString()});Text(p.name)}}
        OutlinedTextField(value=manualSellerName,onValueChange={manualSellerName=it;if(it.isNotBlank())seller=0L},label={Text("Ou informe o nome do vendedor")},singleLine=true,modifier=Modifier.fillMaxWidth())
        if(effectiveSellerName.isNotBlank()) OutlinedTextField(value=commissionInput,onValueChange={commissionInput=it.filter{c->c.isDigit()||c==','||c=='.'}},label={Text("Comissão deste vendedor (R$)")},singleLine=true,modifier=Modifier.fillMaxWidth())
        Divider(); Text("Total dos entregadores: ${money(total)}"); Text("Comissão do vendedor: ${money(if(effectiveSellerName.isNotBlank())num(commissionInput) else 0.0)}")
    } },confirmButton={Button(onClick={ val crew=drivers.filter{it.id in selected}.map{AssignedPerson(it.id,it.name,it.photo,it.deliveryFee)}; onConfirm(order.copy(delivered=true,deliveredAt=deliveryTimestampForOrderDate(order.date),deliveryPeople=crew,sellerId=chosenSeller?.id?:0L,sellerName=effectiveSellerName,sellerPhoto=chosenSeller?.photo?:"",sellerCommission=if(effectiveSellerName.isNotBlank())num(commissionInput) else 0.0)) }){Text("Confirmar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun PersonDialog(old:Person,onDismiss:()->Unit,onSave:(Person)->Unit) {
    var name by remember{mutableStateOf(old.name)}; var phone by remember{mutableStateOf(old.phone)}; var photo by remember{mutableStateOf(old.photo)}; var driver by remember{mutableStateOf(old.isDriver)}; var seller by remember{mutableStateOf(old.isSeller)}; var fee by remember{mutableStateOf(if(old.deliveryFee==0.0)"" else old.deliveryFee.toString())}
    val context= LocalContext.current
    val picker= rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if(uri!=null){ try { context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_:Exception) {}; photo=uri.toString()} }
    AlertDialog(onDismissRequest=onDismiss,title={Text("Cadastro de integrante da equipe")},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)) { Field("Nome",name){name=it}; Field("Telefone",phone){phone=it}; Field("Foto (URI ou link)",photo){photo=it}; OutlinedButton(onClick={picker.launch(arrayOf("image/*"))}){Icon(Icons.Default.Photo,null);Text("Escolher foto")}; Row(verticalAlignment=Alignment.CenterVertically){Checkbox(driver,{driver=it});Text("Entregador")}; Row(verticalAlignment=Alignment.CenterVertically){Checkbox(seller,{seller=it});Text("Vendedor")}; if(driver) Field("Valor por entrega (R$)",fee){fee=it} } },confirmButton={Button(onClick={onSave(old.copy(name=name,phone=phone,photo=photo,isDriver=driver,isSeller=seller,deliveryFee=num(fee)))},enabled=name.isNotBlank()){Text("Salvar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun BedDialog(old:BedProduct,onDismiss:()->Unit,onSave:(BedProduct)->Unit) {
    var name by remember(old.id){mutableStateOf(old.name)}
    var commission by remember(old.id){mutableStateOf(if(old.commission==0.0)"" else old.commission.toString())}
    var price by remember(old.id){mutableStateOf(if(old.price==0.0)"" else old.price.toString())}
    var photo by remember(old.id){mutableStateOf(old.photo)}
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if(uri!=null){
        scope.launch {
            val saved=withContext(Dispatchers.IO) { persistBedImage(context,uri,old.id) }
            if(saved!=null) photo=saved else android.widget.Toast.makeText(context,"Não foi possível salvar essa foto. Tente escolher outra imagem.",android.widget.Toast.LENGTH_LONG).show()
        }
    } }
    AlertDialog(onDismissRequest=onDismiss,title={Text("Cadastro de cama")},text={Column(Modifier.heightIn(max=500.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        if(photo.isNotBlank()) Text("Foto selecionada. Ela será armazenada no aplicativo.",style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick={picker.launch(arrayOf("image/*"))},enabled=!saving) { Icon(Icons.Default.AddPhotoAlternate,null); Text("Adicionar foto da cama") }
        Field("Nome / modelo",name){name=it}; Field("Preço padrão (R$)",price){price=it}; Field("Comissão padrão (R$)",commission){commission=it}
    }},confirmButton={Button(onClick={
        saving=true
        scope.launch {
            val finalPhoto=withContext(Dispatchers.IO) {
                if(photo.startsWith("content://")) persistBedImage(context,Uri.parse(photo),old.id) else photo
            }
            if(finalPhoto==null) {
                saving=false
                android.widget.Toast.makeText(context,"Não foi possível acessar a foto. Escolha novamente ou remova a foto antes de salvar.",android.widget.Toast.LENGTH_LONG).show()
            } else {
                onSave(old.copy(name=name.trim(),price=num(price),commission=num(commission),photo=finalPhoto))
                saving=false
            }
        }
    },enabled=name.isNotBlank()&&!saving){Text(if(saving)"Salvando…" else "Salvar")}},dismissButton={TextButton(onClick=onDismiss,enabled=!saving){Text("Cancelar")}})
}

private fun persistBedImage(context: android.content.Context, source: Uri, bedId: Long): String? {
    return try {
        val resolver=context.contentResolver
        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it,null,bounds) }
        if(bounds.outWidth<=0 || bounds.outHeight<=0) return null
        var sample=1
        while(bounds.outWidth/sample>1400 || bounds.outHeight/sample>1400) sample*=2
        val options=BitmapFactory.Options().apply { inSampleSize=sample; inPreferredConfig=Bitmap.Config.RGB_565 }
        val bitmap=resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it,null,options) } ?: return null
        val target=File(context.filesDir,"bed_${bedId}.jpg")
        FileOutputStream(target).use { output ->
            if(!bitmap.compress(Bitmap.CompressFormat.JPEG,82,output)) return null
            output.flush()
        }
        bitmap.recycle()
        Uri.fromFile(target).toString()
    } catch (_: Exception) { null }
}

@Composable private fun SaleDialog(beds:List<BedProduct>,people:List<Person>,onDismiss:()->Unit,onSave:(Sale)->Unit) {
    var customer by remember{mutableStateOf("")}; var phone by remember{mutableStateOf("")}; var product by remember{mutableLongStateOf(beds.firstOrNull()?.id?:0L)}; var price by remember{mutableStateOf("")}; var seller by remember{mutableLongStateOf(0L)}; var date by remember{mutableStateOf(today())}; var notes by remember{mutableStateOf("")}; val chosen=beds.firstOrNull{it.id==product}; val person=people.firstOrNull{it.id==seller}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Registrar venda")},text={Column(Modifier.heightIn(max=480.dp)) { LazyColumn { item { Field("Cliente",customer){customer=it}; Field("Telefone",phone){phone=it}; Text("Modelo da cama"); beds.forEach{b->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(product==b.id,{product=b.id});Text("${b.name} • comissão ${money(b.commission)}")}}; Text("Vendedor (opcional)"); Row(verticalAlignment=Alignment.CenterVertically){RadioButton(seller==0L,{seller=0L});Text("Sem vendedor")}; people.filter{it.isSeller}.forEach{p->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(seller==p.id,{seller=p.id});Text(p.name)}}; Field("Valor da venda (R$)",price){price=it}; Field("Data (AAAA-MM-DD)",date){date=it}; Field("Observações",notes){notes=it} } } } },confirmButton={Button(onClick={onSave(Sale(customer=customer,phone=phone,productId=chosen?.id?:0L,productName=chosen?.name?:"Produto",price=num(price),commission=chosen?.commission?:0.0,sellerId=person?.id?:0L,sellerName=person?.name?:"",sellerPhoto=person?.photo?:"",date=date,notes=notes))},enabled=chosen!=null){Text("Salvar venda")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun Field(label:String,value:String,onChange:(String)->Unit) { OutlinedTextField(value,onChange,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true) }
