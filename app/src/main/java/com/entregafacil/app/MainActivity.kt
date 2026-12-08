package com.entregafacil.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
        val incoming = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty() else ""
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
                topBar = { TopAppBar(title={ Column { Text("Entrega Fácil", fontWeight=FontWeight.Bold); Text("Gestão de entregas e vendas", style=MaterialTheme.typography.labelSmall) } }, actions={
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
                            Spacer(Modifier.height(8.dp)); Row(verticalAlignment=Alignment.CenterVertically) { Text("Pedidos",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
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
                            TextButton(onClick={openRoute(orders.filter{!it.delivered && orderDay(it)==filterDate})}) { Icon(Icons.Default.Route,null); Text("Rotas") }; TextButton(onClick={shareText(orders.filter{it.delivered==deliveredTab && orderDay(it)==filterDate},"Entregas")}) { Icon(Icons.Default.Share,null); Text("Compartilhar") } }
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
                                        val date=visibleMonth.atDay(n).toString(); val has=orders.any{orderDay(it)==date}
                                        Surface(Modifier.weight(1f).padding(2.dp).aspectRatio(1f).clickable{filterDate=date},shape=RoundedCornerShape(9.dp),color=when { filterDate==date->MaterialTheme.colorScheme.primaryContainer; date==today()->MaterialTheme.colorScheme.tertiaryContainer; has->MaterialTheme.colorScheme.secondaryContainer; else->MaterialTheme.colorScheme.surfaceVariant }) { Box(contentAlignment=Alignment.Center) { Text(n.toString(),fontWeight=if(has||filterDate==date)FontWeight.Bold else FontWeight.Normal) } }
                                    } else Spacer(Modifier.weight(1f).aspectRatio(1f))
                                } } }
                                Text("Hoje: azul • Selecionado: destaque principal • Com registros: destaque secundário",style=MaterialTheme.typography.labelSmall)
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
                                        val parsed=MessageParser.parse(importText)
                                        if(parsed!=null) {
                                            val imported=if(parsed.date.isBlank()) parsed.copy(date=filterDate) else parsed
                                            saveOrders(orders+imported)
                                            importText=""
                                            importFeedback="Pedido importado. Confira os dados e edite se necessário."
                                        } else importFeedback="Cole o texto do pedido antes de importar."
                                    },enabled=importText.isNotBlank()) { Text("Interpretar e importar") }
                                    TextButton(onClick={importText="";importFeedback=""}){Text("Limpar")}
                                }
                                if(importFeedback.isNotBlank()) Text(importFeedback,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
                            }
                            val shown=orders.filter{it.delivered==deliveredTab}.filter{orderDay(it)==filterDate}.sortedWith(compareBy<Order>{orderDay(it)}.thenBy{it.time})
                            if(shown.isEmpty()) EmptyState(if(deliveredTab)"Nenhuma entrega concluída" else "Nenhum pedido pendente")
                            LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(bottom=90.dp)) { items(shown,key={it.id}) { o -> OrderCard(o,
                                onEdit={editingOrder=o;showOrder=true}, onFinish={finalizing=o}, onReopen={saveOrders(orders.map{if(it.id==o.id)it.copy(delivered=false,deliveredAt=0L) else it})},
                                onDelete={saveOrders(orders.filterNot{it.id==o.id})}, onShare={shareText(listOf(o),"Pedido")}, onWhats={openWhatsApp(o.phone)}, onMap={openMap(o)}) } }
                        }
                        Page.SALES -> { Spacer(Modifier.height(12.dp)); Text("Nossas vendas",style=MaterialTheme.typography.titleLarge); val linkedSales=orders.filter{it.delivered && it.productId!=0L}; SummaryCard("Total vendido",money(sales.sumOf{it.price}+linkedSales.sumOf{it.salePrice}),"Comissões: ${money(sales.sumOf{it.commission}+linkedSales.sumOf{it.sellerCommission})}")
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
                                        val recorded=orders.any{orderDay(it)==date} || sales.any{it.date==date}
                                        val chosen=date in financeDates.split(",").filter{it.isNotBlank()}
                                        Surface(Modifier.weight(1f).padding(2.dp).aspectRatio(1f).clickable {
                                            val set=financeDates.split(",").filter{it.isNotBlank()}.toMutableSet()
                                            if(!set.add(date)) set.remove(date)
                                            financeDates=set.sorted().joinToString(","); financeStart="";financeEnd=""
                                        },shape=RoundedCornerShape(9.dp),color=when { chosen->MaterialTheme.colorScheme.primaryContainer; recorded->MaterialTheme.colorScheme.secondaryContainer; else->MaterialTheme.colorScheme.surfaceVariant }) { Box(contentAlignment=Alignment.Center) { Text(day.toString(),fontWeight=if(chosen||recorded)FontWeight.Bold else FontWeight.Normal) } }
                                    } else Spacer(Modifier.weight(1f).aspectRatio(1f))
                                } } }
                                Text("Toque nos dias para selecionar ou desmarcar. Dias com registros ficam destacados.",style=MaterialTheme.typography.labelSmall)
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
                            val linkedSales=periodDelivered.filter{it.productId!=0L}
                            val deliveredOtherOrders=periodDelivered.filter{it.productId==0L}
                            val bedRevenue=periodSales.sumOf{it.price}+linkedSales.sumOf{it.salePrice}
                            val otherOrderRevenue=deliveredOtherOrders.sumOf{num(it.amount)}
                            val grossRevenue=bedRevenue+otherOrderRevenue
                            val sellerCommissions=periodSales.sumOf{it.commission}+linkedSales.filter{financePeople.isEmpty() || it.sellerId in financePeople}.sumOf{it.sellerCommission}
                            val driverPayout=periodDelivered.sumOf{o->o.deliveryPeople.filter{financePeople.isEmpty() || it.id in financePeople}.sumOf{it.fee}}
                            val teamPayout=sellerCommissions+driverPayout
                            SummaryCard(if(financePeople.isEmpty())"Total geral do período" else "Total dos funcionários selecionados",money(teamPayout),"Entregas: ${money(driverPayout)} • Comissões de vendas: ${money(sellerCommissions)}")
                            SummaryCard("Faturamento das vendas e pedidos",money(grossRevenue),"Vendas/camas: ${money(bedRevenue)} • Outros pedidos: ${money(otherOrderRevenue)}")
                            Text("Resumo por pessoa",style=MaterialTheme.typography.titleMedium)
                            Column { people.filter{financePeople.isEmpty() || it.id in financePeople}.forEach { person ->
                                val driverPay=periodDelivered.sumOf{o->o.deliveryPeople.filter{it.id==person.id}.sumOf{it.fee}}
                                val sellerPay=periodSales.filter{it.sellerId==person.id}.sumOf{it.commission}+linkedSales.filter{it.sellerId==person.id}.sumOf{it.sellerCommission}
                                ListItem(headlineContent={Text(person.name)},supportingContent={Text("Entregas: ${money(driverPay)} • Vendas: ${money(sellerPay)}")},trailingContent={Text(money(driverPay+sellerPay),fontWeight=FontWeight.Bold)})
                            } }
                        }

                    }
                }
                }
            }
        }

        if(showOrder) OrderDialog(editingOrder, beds, filterDate, onDismiss={showOrder=false}, onSave={o -> saveOrders(if(editingOrder==null) orders+o else orders.map{if(it.id==o.id)o else it}); showOrder=false})
        if(finalizing!=null) FinishDialog(finalizing!!,people,beds,onDismiss={finalizing=null},onConfirm={updated -> saveOrders(orders.map{if(it.id==updated.id)updated else it}); finalizing=null})
        if(editingPerson!=null) PersonDialog(editingPerson!!,onDismiss={editingPerson=null},onSave={p -> savePeople(if(people.any{it.id==p.id})people.map{if(it.id==p.id)p else it}else people+p); editingPerson=null})
        if(editingBed!=null) BedDialog(editingBed!!,onDismiss={editingBed=null},onSave={b -> saveBeds(if(beds.any{it.id==b.id})beds.map{if(it.id==b.id)b else it}else beds+b); editingBed=null})
        if(showSale) SaleDialog(beds,people,onDismiss={showSale=false},onSave={s->saveSales(sales+s);showSale=false})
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
        val body=list.joinToString("\n\n") { o -> "CLIENTE: ${o.customer}\nTELEFONE: ${o.phone}\nENDEREÇO: ${o.address}\nBAIRRO: ${o.neighborhood}\nPEDIDO: ${o.details}\nPAGAMENTO: ${if(o.paymentMethod=="Cartão de crédito") "${o.paymentMethod} — ${o.paymentInstallments}x" else o.paymentMethod}\nDATA: ${o.date} ${o.time}\nVALOR: ${o.amount}\nSTATUS: ${if(o.delivered)"ENTREGUE" else "PENDENTE"}" }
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
        val address=listOf(o.address,o.neighborhood).filter{it.isNotBlank()}.joinToString(", ")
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
        val destinations=list.map{listOf(it.address,it.neighborhood).filter{v->v.isNotBlank()}.joinToString(", ")}.filter{it.isNotBlank()}.take(10)
        if(destinations.isEmpty()) return
        val destination=Uri.encode(destinations.last())
        val waypoints=destinations.dropLast(1).joinToString("|"){Uri.encode(it)}
        val mapsUrl="https://www.google.com/maps/dir/?api=1&destination=$destination"+(if(waypoints.isNotBlank())"&waypoints=$waypoints" else "")+"&travelmode=driving"
        val wazeUrl="https://waze.com/ul?q=$destination&navigate=yes"
        android.app.AlertDialog.Builder(this)
            .setTitle("Abrir rota de entregas")
            .setItems(arrayOf("Waze — navegar até o último destino", "Google Maps — rota com paradas")) { _, which ->
                if(which==0) launchNavigation(wazeUrl, "com.waze") else launchNavigation(mapsUrl, "com.google.android.apps.maps")
            }
            .setNegativeButton("Cancelar", null)
            .show()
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

@Composable private fun EmptyState(msg:String) { Box(Modifier.fillMaxWidth().padding(32.dp),contentAlignment=Alignment.Center) { Text(msg,color=MaterialTheme.colorScheme.onSurfaceVariant) } }
@Composable private fun SummaryCard(title:String,value:String,detail:String) { Card(Modifier.fillMaxWidth().padding(vertical=5.dp)) { Column(Modifier.padding(15.dp)) { Text(title,style=MaterialTheme.typography.labelLarge); Text(value,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary); Text(detail,style=MaterialTheme.typography.bodySmall) } } }
@Composable private fun OrderCard(o:Order,onEdit:()->Unit,onFinish:()->Unit,onReopen:()->Unit,onDelete:()->Unit,onShare:()->Unit,onWhats:()->Unit,onMap:()->Unit) { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(13.dp)) {
    Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(o.customer.ifBlank{"Cliente não identificado"},style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold); Text("${o.date} ${o.time}",style=MaterialTheme.typography.labelSmall); if(o.delivered) Text("Entregue em: ${if(o.deliveredAt>0) displayDate(orderDay(o)) else "Data antiga não registrada"}",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary) }; AssistChip(onClick={},label={Text(if(o.delivered)"Entregue" else "Pendente")},leadingIcon={Icon(if(o.delivered)Icons.Default.CheckCircle else Icons.Default.Schedule,null)}) }
    if(o.neighborhood.isNotBlank()) Text("Bairro: ${o.neighborhood}"); if(o.address.isNotBlank()) Text("Endereço: ${o.address}"); if(o.phone.isNotBlank()) Text("Telefone: ${o.phone}"); if(o.details.isNotBlank()) Text("Pedido: ${o.details}"); if(o.amount.isNotBlank()) Text("Total do pedido: ${o.amount}",fontWeight=FontWeight.Bold); if(o.paymentMethod.isNotBlank()) Text("Pagamento: ${if(o.paymentMethod=="Cartão de crédito") "${o.paymentMethod} — ${o.paymentInstallments}x" else o.paymentMethod}",style=MaterialTheme.typography.bodySmall)
    if(o.delivered && (o.deliveryPeople.isNotEmpty()||o.sellerName.isNotBlank())) { Spacer(Modifier.height(6.dp)); Row(verticalAlignment=Alignment.CenterVertically) { o.deliveryPeople.take(3).forEach { p -> if(p.photo.isNotBlank()) AsyncImage(p.photo,null,Modifier.size(30.dp).clip(CircleShape)) else Icon(Icons.Default.AccountCircle,null,Modifier.size(30.dp)) }; if(o.sellerName.isNotBlank()) { if(o.sellerPhoto.isNotBlank()) AsyncImage(o.sellerPhoto,null,Modifier.size(30.dp).clip(CircleShape)) else Icon(Icons.Default.Badge,null,Modifier.size(30.dp)) }; Text(" ${o.deliveryPeople.size} entregador(es)${if(o.sellerName.isNotBlank())" • ${o.sellerName}" else ""}",style=MaterialTheme.typography.labelSmall) } }
    Row(horizontalArrangement=Arrangement.spacedBy(2.dp),verticalAlignment=Alignment.CenterVertically) { IconButton(onClick=onEdit){Icon(Icons.Default.Edit,"Editar")}; if(o.phone.isNotBlank()) IconButton(onClick=onWhats){Icon(Icons.Default.Chat,"WhatsApp")}; if(o.address.isNotBlank()) IconButton(onClick=onMap){Icon(Icons.Default.Map,"Mapa")}; IconButton(onClick=onShare){Icon(Icons.Default.Share,"Compartilhar")}; Spacer(Modifier.weight(1f)); if(o.delivered) OutlinedButton(onClick=onReopen){Text("Reabrir")} else Button(onClick=onFinish){Text("Concluir")}; IconButton(onClick=onDelete){Icon(Icons.Default.Delete,"Excluir")} }
} } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun OrderDialog(old:Order?,beds:List<BedProduct>,defaultDate:String,onDismiss:()->Unit,onSave:(Order)->Unit) {
    var customer by remember(old?.id){mutableStateOf(old?.customer?:"")}; var phone by remember(old?.id){mutableStateOf(old?.phone?:"")}; var address by remember(old?.id){mutableStateOf(old?.address?:"")}; var neighborhood by remember(old?.id){mutableStateOf(old?.neighborhood?:"")}; var details by remember(old?.id){mutableStateOf(old?.details?:"")}; var showOrderDatePicker by remember(old?.id){mutableStateOf(false)}; var amount by remember(old?.id){ mutableStateOf(
        if(old?.bedItems?.any{it.unitPrice>0}==true) (num(old.amount)-old.bedItems.sumOf{it.quantity*it.unitPrice}).coerceAtLeast(0.0).toString()
        else if(old?.bedItems?.isEmpty()!=false) old?.amount?:"" else ""
    ) }; var date by remember(old?.id,defaultDate){mutableStateOf(old?.date?:defaultDate)}; var time by remember(old?.id){mutableStateOf(old?.time?:"")}; var payment by remember(old?.id){mutableStateOf(old?.paymentMethod?:"Pix")}; var installments by remember(old?.id){mutableIntStateOf((old?.paymentInstallments?:1).coerceIn(1,12))}
    val orderDatePickerState = rememberDatePickerState(
        initialSelectedDateMillis = runCatching {
            LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrDefault(System.currentTimeMillis())
    )
    val commissionOverrides=remember(old?.id) { mutableStateMapOf<Long,String>().apply { old?.bedItems?.forEach{put(it.productId,it.unitCommission.toString())} } }
    val priceOverrides=remember(old?.id) { mutableStateMapOf<Long,String>().apply { old?.bedItems?.filter{it.unitPrice>0}?.forEach{put(it.productId,it.unitPrice.toString())} } }
    val quantities=remember(old?.id) { mutableStateMapOf<Long,String>().apply { old?.bedItems?.forEach{put(it.productId,it.quantity.toString())}; if(isEmpty() && old!=null && old.productId!=0L) put(old.productId,"1") } }
    val selectedBeds=beds.filter{(quantities[it.id]?.toIntOrNull() ?: 0)>0}.map{b->BedLine(b.id,b.name,(quantities[b.id]?.toIntOrNull() ?: 1).coerceAtLeast(1),commissionOverrides[b.id]?.let{num(it)} ?: b.commission,priceOverrides[b.id]?.let{num(it)} ?: b.price)}
    val estimatedCommission=selectedBeds.sumOf{it.quantity*it.unitCommission}
    val bedTotal=selectedBeds.sumOf{it.quantity*it.unitPrice}
    val liveTotal=bedTotal + num(amount)
    AlertDialog(onDismissRequest=onDismiss,title={Text(if(old==null)"Novo pedido" else "Editar pedido")},text={Column(Modifier.heightIn(max=560.dp).width(340.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) { LazyColumn(Modifier.weight(1f).fillMaxWidth()) { item {
        Field("Cliente",customer){customer=it}; Field("Telefone / WhatsApp",phone){phone=it}; Field("Endereço",address){address=it}; Field("Bairro",neighborhood){neighborhood=it}; Field("Produto / observações",details){details=it}; Field("Valor adicional do pedido (R$)",amount){amount=it}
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
        
    } } } },confirmButton={Button(onClick={val first=selectedBeds.firstOrNull(); onSave((old?:Order()).copy(customer=customer,phone=phone,address=address,neighborhood=neighborhood,details=details,amount=money(liveTotal),date=date,time=time,paymentMethod=payment,paymentInstallments=if(payment=="Cartão de crédito") installments else 1,productId=first?.productId?:0L,productName=selectedBeds.joinToString(" + "){if(it.quantity>1)"${it.name} x${it.quantity}" else it.name},salePrice=liveTotal,bedItems=selectedBeds))}){Text("Salvar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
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

@Composable private fun FinishDialog(order:Order,people:List<Person>,beds:List<BedProduct>,onDismiss:()->Unit,onConfirm:(Order)->Unit) {
    var selected by remember{mutableStateOf(order.deliveryPeople.map{it.id}.toSet())}; var seller by remember{mutableLongStateOf(order.sellerId)}; val drivers=people.filter{it.isDriver}; val sellers=people.filter{it.isSeller}; val bed=beds.firstOrNull{it.id==order.productId}; val orderCommission=if(order.bedItems.isNotEmpty()) order.bedItems.sumOf{it.quantity*it.unitCommission} else bed?.commission?:0.0; val total=drivers.filter{it.id in selected}.sumOf{it.deliveryFee}; val chosenSeller=sellers.firstOrNull{it.id==seller}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Concluir entrega")},text={Column(Modifier.heightIn(max=480.dp).width(330.dp)) { Text("Quem fez a entrega? (opcional)",fontWeight=FontWeight.Bold); LazyColumn(Modifier.weight(1f,false)) { items(drivers) { p -> Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(p.id in selected,{selected=if(it)selected+p.id else selected-p.id}); if(p.photo.isNotBlank()) AsyncImage(p.photo,null,Modifier.size(34.dp).clip(CircleShape)); Column { Text(p.name); Text("${money(p.deliveryFee)} por entrega",style=MaterialTheme.typography.labelSmall) } } } }; Text("Quem vendeu? (opcional)",fontWeight=FontWeight.Bold); Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(seller==0L,{seller=0L}); Text("Não informar vendedor") }; sellers.forEach{p->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(seller==p.id,{seller=p.id});Text(p.name)}}; Divider(); Text("Total dos entregadores: ${money(total)}"); Text("Comissão do vendedor: ${money(if(chosenSeller!=null)orderCommission else 0.0)}") } },confirmButton={Button(onClick={ val crew=drivers.filter{it.id in selected}.map{AssignedPerson(it.id,it.name,it.photo,it.deliveryFee)}; onConfirm(order.copy(delivered=true,deliveredAt=deliveryTimestampForOrderDate(order.date),deliveryPeople=crew,sellerId=chosenSeller?.id?:0L,sellerName=chosenSeller?.name?:"",sellerPhoto=chosenSeller?.photo?:"",sellerCommission=if(chosenSeller!=null)orderCommission else 0.0)) }){Text("Confirmar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun PersonDialog(old:Person,onDismiss:()->Unit,onSave:(Person)->Unit) {
    var name by remember{mutableStateOf(old.name)}; var phone by remember{mutableStateOf(old.phone)}; var photo by remember{mutableStateOf(old.photo)}; var driver by remember{mutableStateOf(old.isDriver)}; var seller by remember{mutableStateOf(old.isSeller)}; var fee by remember{mutableStateOf(if(old.deliveryFee==0.0)"" else old.deliveryFee.toString())}
    val context= LocalContext.current
    val picker= rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if(uri!=null){ try { context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_:Exception) {}; photo=uri.toString()} }
    AlertDialog(onDismissRequest=onDismiss,title={Text("Cadastro de integrante da equipe")},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)) { Field("Nome",name){name=it}; Field("Telefone",phone){phone=it}; Field("Foto (URI ou link)",photo){photo=it}; OutlinedButton(onClick={picker.launch(arrayOf("image/*"))}){Icon(Icons.Default.Photo,null);Text("Escolher foto")}; Row(verticalAlignment=Alignment.CenterVertically){Checkbox(driver,{driver=it});Text("Entregador")}; Row(verticalAlignment=Alignment.CenterVertically){Checkbox(seller,{seller=it});Text("Vendedor")}; if(driver) Field("Valor por entrega (R$)",fee){fee=it} } },confirmButton={Button(onClick={onSave(old.copy(name=name,phone=phone,photo=photo,isDriver=driver,isSeller=seller,deliveryFee=num(fee)))},enabled=name.isNotBlank()){Text("Salvar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun BedDialog(old:BedProduct,onDismiss:()->Unit,onSave:(BedProduct)->Unit) {
    var name by remember{mutableStateOf(old.name)}
    var commission by remember{mutableStateOf(if(old.commission==0.0)"" else old.commission.toString())}
    var price by remember{mutableStateOf(if(old.price==0.0)"" else old.price.toString())}
    var photo by remember{mutableStateOf(old.photo)}
    val context=LocalContext.current
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if(uri!=null){ try{context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){};photo=uri.toString()} }
    AlertDialog(onDismissRequest=onDismiss,title={Text("Cadastro de cama")},text={Column(Modifier.heightIn(max=500.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        if(photo.isNotBlank()) AsyncImage(photo,null,Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(12.dp)))
        OutlinedButton(onClick={picker.launch(arrayOf("image/*"))}) { Icon(Icons.Default.AddPhotoAlternate,null); Text("Adicionar foto da cama") }
        Field("Nome / modelo",name){name=it}; Field("Preço padrão (R$)",price){price=it}; Field("Comissão padrão (R$)",commission){commission=it}
    }},confirmButton={Button(onClick={onSave(old.copy(name=name,price=num(price),commission=num(commission),photo=photo))},enabled=name.isNotBlank()){Text("Salvar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun SaleDialog(beds:List<BedProduct>,people:List<Person>,onDismiss:()->Unit,onSave:(Sale)->Unit) {
    var customer by remember{mutableStateOf("")}; var phone by remember{mutableStateOf("")}; var product by remember{mutableLongStateOf(beds.firstOrNull()?.id?:0L)}; var price by remember{mutableStateOf("")}; var seller by remember{mutableLongStateOf(0L)}; var date by remember{mutableStateOf(today())}; var notes by remember{mutableStateOf("")}; val chosen=beds.firstOrNull{it.id==product}; val person=people.firstOrNull{it.id==seller}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Registrar venda")},text={Column(Modifier.heightIn(max=480.dp)) { LazyColumn { item { Field("Cliente",customer){customer=it}; Field("Telefone",phone){phone=it}; Text("Modelo da cama"); beds.forEach{b->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(product==b.id,{product=b.id});Text("${b.name} • comissão ${money(b.commission)}")}}; Text("Vendedor (opcional)"); Row(verticalAlignment=Alignment.CenterVertically){RadioButton(seller==0L,{seller=0L});Text("Sem vendedor")}; people.filter{it.isSeller}.forEach{p->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(seller==p.id,{seller=p.id});Text(p.name)}}; Field("Valor da venda (R$)",price){price=it}; Field("Data (AAAA-MM-DD)",date){date=it}; Field("Observações",notes){notes=it} } } } },confirmButton={Button(onClick={onSave(Sale(customer=customer,phone=phone,productId=chosen?.id?:0L,productName=chosen?.name?:"Produto",price=num(price),commission=chosen?.commission?:0.0,sellerId=person?.id?:0L,sellerName=person?.name?:"",sellerPhoto=person?.photo?:"",date=date,notes=notes))},enabled=chosen!=null){Text("Salvar venda")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun Field(label:String,value:String,onChange:(String)->Unit) { OutlinedTextField(value,onChange,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true) }
