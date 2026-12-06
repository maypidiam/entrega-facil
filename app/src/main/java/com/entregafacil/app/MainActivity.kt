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
import java.time.format.DateTimeParseException

private enum class Page { ORDERS, SALES, PEOPLE, PRODUCTS, FINANCE, CALENDAR }
private fun money(v: Double) = NumberFormat.getCurrencyInstance(Locale("pt","BR")).format(v)
private fun num(s: String) = s.replace("R$", "").replace(" ", "").replace(".", "").replace(",", ".").trim().toDoubleOrNull() ?: 0.0
private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState)
        val incoming = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty() else ""
        setContent { EntregaFacil(incoming) }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun EntregaFacil(sharedText: String) {
        val ctx = LocalContext.current
        var orders by remember { mutableStateOf(OrderStore.loadOrders(ctx)) }
        var people by remember { mutableStateOf(OrderStore.loadPeople(ctx)) }
        var beds by remember { mutableStateOf(OrderStore.loadBeds(ctx)) }
        var sales by remember { mutableStateOf(OrderStore.loadSales(ctx)) }
        var dark by remember { mutableStateOf(OrderStore.darkMode(ctx)) }
        var page by remember { mutableStateOf(Page.ORDERS) }
        var deliveredTab by remember { mutableStateOf(false) }
        var showOrder by remember { mutableStateOf(false) }
        var editingOrder by remember { mutableStateOf<Order?>(null) }
        var finalizing by remember { mutableStateOf<Order?>(null) }
        var editingPerson by remember { mutableStateOf<Person?>(null) }
        var editingBed by remember { mutableStateOf<BedProduct?>(null) }
        var showSale by remember { mutableStateOf(false) }
        var filterDate by remember { mutableStateOf("") }
        var financeFilter by remember { mutableStateOf("") }
        var calendarMode by remember { mutableStateOf(false) }
        var importText by remember { mutableStateOf(sharedText) }
        fun saveOrders(v: List<Order>) { orders = v.toMutableList(); OrderStore.saveOrders(ctx, v) }
        fun savePeople(v: List<Person>) { people = v.toMutableList(); OrderStore.savePeople(ctx, v) }
        fun saveBeds(v: List<BedProduct>) { beds = v.toMutableList(); OrderStore.saveBeds(ctx, v) }
        fun saveSales(v: List<Sale>) { sales = v.toMutableList(); OrderStore.saveSales(ctx, v) }
        val colors = if (dark) darkColorScheme(primary=Color(0xFF55C995), secondary=Color(0xFF8BCFB0), background=Color(0xFF101714), surface=Color(0xFF19231E)) else lightColorScheme(primary=Color(0xFF147D54), secondary=Color(0xFF398A68))
        MaterialTheme(colorScheme=colors) {
            Scaffold(
                topBar = { TopAppBar(title={ Column { Text("Entrega Fácil", fontWeight=FontWeight.Bold); Text("Gestão de entregas e vendas", style=MaterialTheme.typography.labelSmall) } }, actions={
                    IconButton(onClick={ dark=!dark; OrderStore.setDarkMode(ctx,dark) }) { Icon(if(dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Tema") }
                    IconButton(onClick={ startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Icon(Icons.Default.Notifications, "Captura WhatsApp") }
                }) },
                floatingActionButton = { if(page==Page.ORDERS) FloatingActionButton(onClick={ editingOrder=null; showOrder=true }) { Icon(Icons.Default.Add,"Novo pedido") } else if(page==Page.SALES) FloatingActionButton(onClick={showSale=true}) { Icon(Icons.Default.Add,"Nova venda") } else if(page==Page.PEOPLE || page==Page.PRODUCTS) FloatingActionButton(onClick={ if(page==Page.PEOPLE) editingPerson=Person(isDriver=true) else editingBed=BedProduct() }) { Icon(Icons.Default.Add,"Adicionar") } },
                bottomBar = { NavigationBar { listOf(Page.ORDERS,Page.SALES,Page.PEOPLE,Page.PRODUCTS,Page.FINANCE,Page.CALENDAR).forEach { p ->
                    val (label,icon)=when(p){ Page.ORDERS->"Pedidos" to Icons.Default.LocalShipping; Page.SALES->"Vendas" to Icons.Default.ShoppingBag; Page.PEOPLE->"Equipe" to Icons.Default.Groups; Page.PRODUCTS->"Camas" to Icons.Default.Inventory2; Page.FINANCE->"Financeiro" to Icons.Default.AccountBalanceWallet; Page.CALENDAR->"Calendário" to Icons.Default.CalendarMonth }
                    NavigationBarItem(selected=page==p,onClick={page=p},icon={Icon(icon,label)},label={Text(label,maxLines=1)})
                } } }
            ) { pad ->
                Column(Modifier.padding(pad).fillMaxSize().padding(horizontal=14.dp)) {
                    when(page) {
                        Page.ORDERS -> {
                            Spacer(Modifier.height(8.dp)); Row(verticalAlignment=Alignment.CenterVertically) { Text("Pedidos",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f)); TextButton(onClick={openRoute(orders.filter{!it.delivered})}) { Icon(Icons.Default.Route,null); Text("Rotas") }; TextButton(onClick={shareText(orders.filter{it.delivered==deliveredTab},"Entregas")}) { Icon(Icons.Default.Share,null); Text("Compartilhar") } }
                            TabRow(selectedTabIndex=if(deliveredTab)1 else 0) { Tab(!deliveredTab,{deliveredTab=false},text={Text("Pendentes (${orders.count{!it.delivered}})")}); Tab(deliveredTab,{deliveredTab=true},text={Text("Entregues (${orders.count{it.delivered}})")}) }
                            if(!deliveredTab) { Text("Colar pedido do WhatsApp",style=MaterialTheme.typography.titleSmall); OutlinedTextField(importText,{importText=it},label={Text("Cole aqui a mensagem copiada do WhatsApp")},modifier=Modifier.fillMaxWidth(),minLines=2); Row { Button(onClick={ MessageParser.parse(importText)?.let{saveOrders(orders+it);importText=""} }) { Text("Interpretar e importar") }; TextButton(onClick={importText=""}){Text("Limpar")} } }
                            val shown=orders.filter{it.delivered==deliveredTab}.filter{filterDate.isBlank() || it.date.startsWith(filterDate)}.sortedWith(compareBy<Order>{it.date}.thenBy{it.time})
                            if(shown.isEmpty()) EmptyState(if(deliveredTab)"Nenhuma entrega concluída" else "Nenhum pedido pendente")
                            LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(bottom=90.dp)) { items(shown,key={it.id}) { o -> OrderCard(o,
                                onEdit={editingOrder=o;showOrder=true}, onFinish={finalizing=o}, onReopen={saveOrders(orders.map{if(it.id==o.id)it.copy(delivered=false,deliveredAt=0L) else it})},
                                onDelete={saveOrders(orders.filterNot{it.id==o.id})}, onShare={shareText(listOf(o),"Pedido")}, onWhats={openWhatsApp(o.phone)}, onMap={openMap(o)}) } }
                        }
                        Page.SALES -> { Spacer(Modifier.height(12.dp)); Text("Nossas vendas",style=MaterialTheme.typography.titleLarge); val linkedSales=orders.filter{it.delivered && it.productId!=0L}; SummaryCard("Total vendido",money(sales.sumOf{it.price}+linkedSales.sumOf{it.salePrice}),"Comissões: ${money(sales.sumOf{it.commission}+linkedSales.sumOf{it.sellerCommission})}")
                            LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=90.dp)) { items(sales.sortedByDescending{it.date},key={"sale-${it.id}"}) { s -> Card { Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) { if(s.sellerPhoto.isNotBlank()) AsyncImage(s.sellerPhoto,null,Modifier.size(42.dp).clip(CircleShape)) else Icon(Icons.Default.ShoppingBag,null,Modifier.size(42.dp)); Column(Modifier.weight(1f).padding(start=10.dp)) { Text(s.customer.ifBlank{"Venda sem cliente"},fontWeight=FontWeight.Bold); Text("${s.productName} • ${s.date}",style=MaterialTheme.typography.bodySmall); Text("Vendedor: ${s.sellerName.ifBlank{"Não informado"}}",style=MaterialTheme.typography.bodySmall) }; Column(horizontalAlignment=Alignment.End) { Text(money(s.price),fontWeight=FontWeight.Bold); Text("Comissão ${money(s.commission)}",style=MaterialTheme.typography.labelSmall) }; IconButton(onClick={saveSales(sales.filterNot{it.id==s.id})}){Icon(Icons.Default.Delete,"Excluir")} } } }; items(linkedSales,key={"order-sale-${it.id}"}) { o -> Card { Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.LocalShipping,null,Modifier.size(42.dp)); Column(Modifier.weight(1f).padding(start=10.dp)) { Text(o.customer.ifBlank{"Venda vinculada a pedido"},fontWeight=FontWeight.Bold); Text("${o.productName} • ${o.date}",style=MaterialTheme.typography.bodySmall); Text("Vendedor: ${o.sellerName.ifBlank{"Não informado"}}",style=MaterialTheme.typography.bodySmall) }; Column(horizontalAlignment=Alignment.End) { Text(money(o.salePrice),fontWeight=FontWeight.Bold); Text("Comissão ${money(o.sellerCommission)}",style=MaterialTheme.typography.labelSmall) } } } } }
                        }
                        Page.PEOPLE -> { Spacer(Modifier.height(12.dp)); Text("Equipe",style=MaterialTheme.typography.titleLarge); LazyColumn(contentPadding=PaddingValues(bottom=90.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { items(people) { p -> Card { Row(Modifier.fillMaxWidth().clickable{editingPerson=p}.padding(12.dp),verticalAlignment=Alignment.CenterVertically) { if(p.photo.isNotBlank()) AsyncImage(p.photo,null,Modifier.size(52.dp).clip(CircleShape)) else Icon(Icons.Default.AccountCircle,null,Modifier.size(52.dp)); Column(Modifier.weight(1f).padding(start=10.dp)) { Text(p.name,fontWeight=FontWeight.Bold); Text(listOfNotNull(if(p.isDriver)"Entregador ${money(p.deliveryFee)}/entrega" else null,if(p.isSeller)"Vendedor" else null).joinToString(" • "),style=MaterialTheme.typography.bodySmall); Text(p.phone,style=MaterialTheme.typography.labelSmall) }; IconButton(onClick={editingPerson=p}){Icon(Icons.Default.Edit,"Editar")}; IconButton(onClick={savePeople(people.filterNot{it.id==p.id})}){Icon(Icons.Default.Delete,"Excluir")} } } } } }
                        Page.PRODUCTS -> { Spacer(Modifier.height(12.dp)); Text("Cadastro de camas",style=MaterialTheme.typography.titleLarge); LazyColumn(contentPadding=PaddingValues(bottom=90.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { items(beds) { b -> Card { Row(Modifier.fillMaxWidth().clickable{editingBed=b}.padding(14.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Inventory2,null); Column(Modifier.weight(1f).padding(start=12.dp)) { Text(b.name,fontWeight=FontWeight.Bold); Text("Comissão por venda: ${money(b.commission)}",style=MaterialTheme.typography.bodySmall) }; IconButton(onClick={editingBed=b}){Icon(Icons.Default.Edit,"Editar")}; IconButton(onClick={saveBeds(beds.filterNot{it.id==b.id})}){Icon(Icons.Default.Delete,"Excluir")} } } } } }
                        Page.FINANCE -> {
                            Spacer(Modifier.height(12.dp)); Text("Financeiro",style=MaterialTheme.typography.titleLarge)
                            OutlinedTextField(financeFilter,{financeFilter=it},label={Text("Período (AAAA-MM) — deixe vazio para todos")},placeholder={Text("2026-12")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                            TextButton(onClick={financeFilter=""}) { Text("Mostrar todo o histórico") }
                            val periodSales=sales.filter{financeFilter.isBlank() || it.date.startsWith(financeFilter)}
                            val periodDelivered=orders.filter{it.delivered && (financeFilter.isBlank() || it.date.startsWith(financeFilter))}
                            val linkedSales=periodDelivered.filter{it.productId!=0L}
                            val deliveredOtherOrders=periodDelivered.filter{it.productId==0L}
                            val bedRevenue=periodSales.sumOf{it.price}+linkedSales.sumOf{it.salePrice}
                            val otherOrderRevenue=deliveredOtherOrders.sumOf{num(it.amount)}
                            val grossRevenue=bedRevenue+otherOrderRevenue
                            val sellerCommissions=periodSales.sumOf{it.commission}+linkedSales.sumOf{it.sellerCommission}
                            val driverPayout=periodDelivered.sumOf{o->o.deliveryPeople.sumOf{it.fee}}
                            val teamPayout=sellerCommissions+driverPayout
                            val netAfterPayouts=grossRevenue-teamPayout
                            SummaryCard("Faturamento total",money(grossRevenue),"Camas: ${money(bedRevenue)} • Outros pedidos entregues: ${money(otherOrderRevenue)}")
                            SummaryCard("Total a pagar à equipe",money(teamPayout),"Entregadores: ${money(driverPayout)} • Comissões: ${money(sellerCommissions)}")
                            SummaryCard("Saldo após repasses",money(netAfterPayouts),"Faturamento menos comissões e valores dos entregadores")
                            SummaryCard("Entregas concluídas",periodDelivered.size.toString(),"${periodDelivered.size} pedidos entregues no período")
                            Text("Resumo por pessoa",style=MaterialTheme.typography.titleMedium)
                            LazyColumn(contentPadding=PaddingValues(bottom=90.dp)) { items(people) { p ->
                                val driverPay=periodDelivered.sumOf{o->o.deliveryPeople.filter{it.id==p.id}.sumOf{it.fee}}
                                val sellerPay=periodSales.filter{it.sellerId==p.id}.sumOf{it.commission}+linkedSales.filter{it.sellerId==p.id}.sumOf{it.sellerCommission}
                                if(driverPay>0 || sellerPay>0) ListItem(headlineContent={Text(p.name)},supportingContent={Text("Entregas: ${money(driverPay)} • Comissões: ${money(sellerPay)} • Total: ${money(driverPay+sellerPay)}")})
                            } }
                        }
                        Page.CALENDAR -> {
                            var visibleMonth by remember { mutableStateOf(YearMonth.now()) }
                            val selectedDay = runCatching { LocalDate.parse(filterDate) }.getOrNull()
                            Spacer(Modifier.height(12.dp)); Text("Calendário",style=MaterialTheme.typography.titleLarge)
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                IconButton(onClick={visibleMonth=visibleMonth.minusMonths(1)}) { Icon(Icons.Default.ChevronLeft,"Mês anterior") }
                                Text(visibleMonth.month.getDisplayName(java.time.format.TextStyle.FULL,Locale("pt","BR")).replaceFirstChar{it.uppercase()}+" ${visibleMonth.year}",modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                                IconButton(onClick={visibleMonth=visibleMonth.plusMonths(1)}) { Icon(Icons.Default.ChevronRight,"Próximo mês") }
                            }
                            TextButton(onClick={visibleMonth=YearMonth.now();filterDate=today()}) { Text("Ir para hoje") }
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) { listOf("D","S","T","Q","Q","S","S").forEach { Text(it,modifier=Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center,fontWeight=FontWeight.Bold) } }
                            val firstOffset=visibleMonth.atDay(1).dayOfWeek.value % 7
                            val cellCount=((firstOffset+visibleMonth.lengthOfMonth()+6)/7)*7
                            Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                (0 until cellCount/7).forEach { week -> Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                                    (0..6).forEach { dow ->
                                        val dayNum=week*7+dow-firstOffset+1
                                        if(dayNum in 1..visibleMonth.lengthOfMonth()) {
                                            val date=visibleMonth.atDay(dayNum); val key=date.toString(); val hasOrders=orders.any{it.date==key}; val isToday=date==LocalDate.now(); val isSelected=selectedDay==date
                                            Surface(modifier=Modifier.weight(1f).aspectRatio(1f).clickable{filterDate=key},shape=RoundedCornerShape(10.dp),color=when { isSelected->MaterialTheme.colorScheme.primaryContainer; isToday->MaterialTheme.colorScheme.secondaryContainer; else->MaterialTheme.colorScheme.surfaceVariant }) {
                                                Box(contentAlignment=Alignment.Center) { Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) { Text(dayNum.toString(),fontWeight=if(isToday||isSelected)FontWeight.Bold else FontWeight.Normal,color=if(isSelected)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface); if(hasOrders) Box(Modifier.size(5.dp).clip(CircleShape).then(Modifier),contentAlignment=Alignment.Center) { Surface(Modifier.size(5.dp),shape=CircleShape,color=MaterialTheme.colorScheme.primary) {} } } }
                                            }
                                        } else { Spacer(Modifier.weight(1f).aspectRatio(1f)) }
                                    }
                                } }
                            }
                            Text(if(filterDate.isBlank())"Selecione um dia para filtrar os pedidos" else "Pedidos de ${filterDate}",style=MaterialTheme.typography.titleMedium)
                            TextButton(onClick={filterDate=""}) { Text("Mostrar todos do mês") }
                            val periodOrders=orders.filter{if(filterDate.isBlank())it.date.startsWith(visibleMonth.toString()) else it.date==filterDate}
                            val periodSales=sales.filter{if(filterDate.isBlank())it.date.startsWith(visibleMonth.toString()) else it.date==filterDate}
                            val periodOrderSales=periodOrders.filter{it.delivered && it.productId!=0L}
                            SummaryCard("Vendas no período",money(periodSales.sumOf{it.price}+periodOrderSales.sumOf{it.salePrice}),"Comissões ${money(periodSales.sumOf{it.commission}+periodOrderSales.sumOf{it.sellerCommission})}")
                            SummaryCard("Entregas no período",money(periodOrders.filter{it.delivered}.sumOf{o->o.deliveryPeople.sumOf{it.fee}}),"${periodOrders.count{it.delivered}} entregas concluídas")
                            LazyColumn(contentPadding=PaddingValues(bottom=90.dp)) { items(periodOrders.sortedBy{it.date+it.time}) { o -> ListItem(headlineContent={Text(o.customer.ifBlank{"Cliente"})},supportingContent={Text("${o.date} ${o.time} • ${o.neighborhood}")},trailingContent={Text(if(o.delivered)"Entregue" else "Pendente")}) } }
                        }
                    }
                }
            }
        }

        if(showOrder) OrderDialog(editingOrder, beds, onDismiss={showOrder=false}, onSave={o -> saveOrders(if(editingOrder==null) orders+o else orders.map{if(it.id==o.id)o else it}); showOrder=false})
        if(finalizing!=null) FinishDialog(finalizing!!,people,beds,onDismiss={finalizing=null},onConfirm={updated -> saveOrders(orders.map{if(it.id==updated.id)updated else it}); finalizing=null})
        if(editingPerson!=null) PersonDialog(editingPerson!!,onDismiss={editingPerson=null},onSave={p -> savePeople(if(people.any{it.id==p.id})people.map{if(it.id==p.id)p else it}else people+p); editingPerson=null})
        if(editingBed!=null) BedDialog(editingBed!!,onDismiss={editingBed=null},onSave={b -> saveBeds(if(beds.any{it.id==b.id})beds.map{if(it.id==b.id)b else it}else beds+b); editingBed=null})
        if(showSale) SaleDialog(beds,people,onDismiss={showSale=false},onSave={s->saveSales(sales+s);showSale=false})
    }

    private fun shareText(list: List<Order>, title: String) {
        if(list.isEmpty()) return
        val body=list.joinToString("\n\n") { o -> "CLIENTE: ${o.customer}\nTELEFONE: ${o.phone}\nENDEREÇO: ${o.address}\nBAIRRO: ${o.neighborhood}\nPEDIDO: ${o.details}\nDATA: ${o.date} ${o.time}\nVALOR: ${o.amount}\nSTATUS: ${if(o.delivered)"ENTREGUE" else "PENDENTE"}" }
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
    Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(o.customer.ifBlank{"Cliente não identificado"},style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold); Text("${o.date} ${o.time}",style=MaterialTheme.typography.labelSmall) }; AssistChip(onClick={},label={Text(if(o.delivered)"Entregue" else "Pendente")},leadingIcon={Icon(if(o.delivered)Icons.Default.CheckCircle else Icons.Default.Schedule,null)}) }
    if(o.neighborhood.isNotBlank()) Text("Bairro: ${o.neighborhood}"); if(o.address.isNotBlank()) Text("Endereço: ${o.address}"); if(o.phone.isNotBlank()) Text("Telefone: ${o.phone}"); if(o.details.isNotBlank()) Text("Pedido: ${o.details}"); if(o.amount.isNotBlank()) Text("Valor: ${o.amount}")
    if(o.delivered && (o.deliveryPeople.isNotEmpty()||o.sellerName.isNotBlank())) { Spacer(Modifier.height(6.dp)); Row(verticalAlignment=Alignment.CenterVertically) { o.deliveryPeople.take(3).forEach { p -> if(p.photo.isNotBlank()) AsyncImage(p.photo,null,Modifier.size(30.dp).clip(CircleShape)) else Icon(Icons.Default.AccountCircle,null,Modifier.size(30.dp)) }; if(o.sellerName.isNotBlank()) { if(o.sellerPhoto.isNotBlank()) AsyncImage(o.sellerPhoto,null,Modifier.size(30.dp).clip(CircleShape)) else Icon(Icons.Default.Badge,null,Modifier.size(30.dp)) }; Text(" ${o.deliveryPeople.size} entregador(es)${if(o.sellerName.isNotBlank())" • ${o.sellerName}" else ""}",style=MaterialTheme.typography.labelSmall) } }
    Row(horizontalArrangement=Arrangement.spacedBy(2.dp),verticalAlignment=Alignment.CenterVertically) { IconButton(onClick=onEdit){Icon(Icons.Default.Edit,"Editar")}; if(o.phone.isNotBlank()) IconButton(onClick=onWhats){Icon(Icons.Default.Chat,"WhatsApp")}; if(o.address.isNotBlank()) IconButton(onClick=onMap){Icon(Icons.Default.Map,"Mapa")}; IconButton(onClick=onShare){Icon(Icons.Default.Share,"Compartilhar")}; Spacer(Modifier.weight(1f)); if(o.delivered) OutlinedButton(onClick=onReopen){Text("Reabrir")} else Button(onClick=onFinish){Text("Concluir")}; IconButton(onClick=onDelete){Icon(Icons.Default.Delete,"Excluir")} }
} } }

@Composable private fun OrderDialog(old:Order?,beds:List<BedProduct>,onDismiss:()->Unit,onSave:(Order)->Unit) {
    var customer by remember{mutableStateOf(old?.customer?:"")}; var phone by remember{mutableStateOf(old?.phone?:"")}; var address by remember{mutableStateOf(old?.address?:"")}; var neighborhood by remember{mutableStateOf(old?.neighborhood?:"")}; var details by remember{mutableStateOf(old?.details?:"")}; var amount by remember{mutableStateOf(old?.amount?:"")}; var date by remember{mutableStateOf(old?.date?:today())}; var time by remember{mutableStateOf(old?.time?:"")}; var salePrice by remember{mutableStateOf(if(old==null)"" else old.salePrice.toString())}
    val quantities=remember { mutableStateMapOf<Long,String>().apply { old?.bedItems?.forEach{put(it.productId,it.quantity.toString())}; if(isEmpty() && old!=null && old.productId!=0L) put(old.productId,"1") } }
    val selectedBeds=beds.filter{(quantities[it.id]?.toIntOrNull() ?: 0)>0}.map{b->BedLine(b.id,b.name,(quantities[b.id]?.toIntOrNull() ?: 1).coerceAtLeast(1),b.commission)}
    val estimatedCommission=selectedBeds.sumOf{it.quantity*it.unitCommission}
    AlertDialog(onDismissRequest=onDismiss,title={Text(if(old==null)"Novo pedido" else "Editar pedido")},text={Column(Modifier.heightIn(max=560.dp).width(340.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) { LazyColumn { item {
        Field("Cliente",customer){customer=it}; Field("Telefone / WhatsApp",phone){phone=it}; Field("Endereço",address){address=it}; Field("Bairro",neighborhood){neighborhood=it}; Field("Produto / observações",details){details=it}; Field("Valor do pedido",amount){amount=it}; Field("Data (AAAA-MM-DD)",date){date=it}; Field("Horário",time){time=it}
        Text("Camas neste pedido",style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Bold)
        beds.forEach { bed -> Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(checked=(quantities[bed.id]?.toIntOrNull() ?: 0)>0,onCheckedChange={checked->if(checked) quantities[bed.id]="1" else quantities.remove(bed.id)}); Column(Modifier.weight(1f)) { Text(bed.name); Text("Comissão unitária: ${money(bed.commission)}",style=MaterialTheme.typography.labelSmall) }; if((quantities[bed.id]?.toIntOrNull() ?: 0)>0) OutlinedTextField(value=quantities[bed.id]?:"1",onValueChange={v->quantities[bed.id]=v.filter{it.isDigit()}.take(3)},label={Text("Qtd.")},modifier=Modifier.width(82.dp),singleLine=true) } }
        Text("Comissão estimada: ${money(estimatedCommission)}",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
        Field("Valor total da venda (R$)",salePrice){salePrice=it}
    } } } },confirmButton={Button(onClick={val first=selectedBeds.firstOrNull(); onSave((old?:Order()).copy(customer=customer,phone=phone,address=address,neighborhood=neighborhood,details=details,amount=amount,date=date,time=time,productId=first?.productId?:0L,productName=selectedBeds.joinToString(" + "){if(it.quantity>1)"${it.name} x${it.quantity}" else it.name},salePrice=num(salePrice),bedItems=selectedBeds))}){Text("Salvar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun FinishDialog(order:Order,people:List<Person>,beds:List<BedProduct>,onDismiss:()->Unit,onConfirm:(Order)->Unit) {
    var selected by remember{mutableStateOf(order.deliveryPeople.map{it.id}.toSet())}; var seller by remember{mutableLongStateOf(order.sellerId)}; val drivers=people.filter{it.isDriver}; val sellers=people.filter{it.isSeller}; val bed=beds.firstOrNull{it.id==order.productId}; val orderCommission=if(order.bedItems.isNotEmpty()) order.bedItems.sumOf{it.quantity*it.unitCommission} else bed?.commission?:0.0; val total=drivers.filter{it.id in selected}.sumOf{it.deliveryFee}; val chosenSeller=sellers.firstOrNull{it.id==seller}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Concluir entrega")},text={Column(Modifier.heightIn(max=480.dp).width(330.dp)) { Text("Quem fez a entrega? (opcional)",fontWeight=FontWeight.Bold); LazyColumn(Modifier.weight(1f,false)) { items(drivers) { p -> Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(p.id in selected,{selected=if(it)selected+p.id else selected-p.id}); if(p.photo.isNotBlank()) AsyncImage(p.photo,null,Modifier.size(34.dp).clip(CircleShape)); Column { Text(p.name); Text("${money(p.deliveryFee)} por entrega",style=MaterialTheme.typography.labelSmall) } } } }; Text("Quem vendeu? (opcional)",fontWeight=FontWeight.Bold); Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(seller==0L,{seller=0L}); Text("Não informar vendedor") }; sellers.forEach{p->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(seller==p.id,{seller=p.id});Text(p.name)}}; Divider(); Text("Total dos entregadores: ${money(total)}"); Text("Comissão do vendedor: ${money(if(chosenSeller!=null)orderCommission else 0.0)}") } },confirmButton={Button(onClick={ val crew=drivers.filter{it.id in selected}.map{AssignedPerson(it.id,it.name,it.photo,it.deliveryFee)}; onConfirm(order.copy(delivered=true,deliveredAt=System.currentTimeMillis(),deliveryPeople=crew,sellerId=chosenSeller?.id?:0L,sellerName=chosenSeller?.name?:"",sellerPhoto=chosenSeller?.photo?:"",sellerCommission=if(chosenSeller!=null)orderCommission else 0.0)) }){Text("Confirmar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun PersonDialog(old:Person,onDismiss:()->Unit,onSave:(Person)->Unit) {
    var name by remember{mutableStateOf(old.name)}; var phone by remember{mutableStateOf(old.phone)}; var photo by remember{mutableStateOf(old.photo)}; var driver by remember{mutableStateOf(old.isDriver)}; var seller by remember{mutableStateOf(old.isSeller)}; var fee by remember{mutableStateOf(if(old.deliveryFee==0.0)"" else old.deliveryFee.toString())}
    val context= LocalContext.current
    val picker= rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if(uri!=null){ try { context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_:Exception) {}; photo=uri.toString()} }
    AlertDialog(onDismissRequest=onDismiss,title={Text("Cadastro de integrante da equipe")},text={Column(Modifier.heightIn(max=480.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) { Field("Nome",name){name=it}; Field("Telefone",phone){phone=it}; Field("Foto (URI ou link)",photo){photo=it}; OutlinedButton(onClick={picker.launch(arrayOf("image/*"))}){Icon(Icons.Default.Photo,null);Text("Escolher foto")}; Row(verticalAlignment=Alignment.CenterVertically){Checkbox(driver,{driver=it});Text("Entregador")}; Row(verticalAlignment=Alignment.CenterVertically){Checkbox(seller,{seller=it});Text("Vendedor")}; if(driver) Field("Valor por entrega (R$)",fee){fee=it} } },confirmButton={Button(onClick={onSave(old.copy(name=name,phone=phone,photo=photo,isDriver=driver,isSeller=seller,deliveryFee=num(fee)))},enabled=name.isNotBlank()){Text("Salvar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun BedDialog(old:BedProduct,onDismiss:()->Unit,onSave:(BedProduct)->Unit) { var name by remember{mutableStateOf(old.name)}; var commission by remember{mutableStateOf(if(old.commission==0.0)"" else old.commission.toString())}; AlertDialog(onDismissRequest=onDismiss,title={Text("Cadastro de cama")},text={Column { Field("Nome / modelo",name){name=it}; Field("Comissão fixa por venda (R$)",commission){commission=it} }},confirmButton={Button(onClick={onSave(old.copy(name=name,commission=num(commission)))},enabled=name.isNotBlank()){Text("Salvar")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}}) }

@Composable private fun SaleDialog(beds:List<BedProduct>,people:List<Person>,onDismiss:()->Unit,onSave:(Sale)->Unit) {
    var customer by remember{mutableStateOf("")}; var phone by remember{mutableStateOf("")}; var product by remember{mutableLongStateOf(beds.firstOrNull()?.id?:0L)}; var price by remember{mutableStateOf("")}; var seller by remember{mutableLongStateOf(0L)}; var date by remember{mutableStateOf(today())}; var notes by remember{mutableStateOf("")}; val chosen=beds.firstOrNull{it.id==product}; val person=people.firstOrNull{it.id==seller}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Registrar venda")},text={Column(Modifier.heightIn(max=480.dp)) { LazyColumn { item { Field("Cliente",customer){customer=it}; Field("Telefone",phone){phone=it}; Text("Modelo da cama"); beds.forEach{b->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(product==b.id,{product=b.id});Text("${b.name} • comissão ${money(b.commission)}")}}; Text("Vendedor (opcional)"); Row(verticalAlignment=Alignment.CenterVertically){RadioButton(seller==0L,{seller=0L});Text("Sem vendedor")}; people.filter{it.isSeller}.forEach{p->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(seller==p.id,{seller=p.id});Text(p.name)}}; Field("Valor da venda (R$)",price){price=it}; Field("Data (AAAA-MM-DD)",date){date=it}; Field("Observações",notes){notes=it} } } } },confirmButton={Button(onClick={onSave(Sale(customer=customer,phone=phone,productId=chosen?.id?:0L,productName=chosen?.name?:"Produto",price=num(price),commission=chosen?.commission?:0.0,sellerId=person?.id?:0L,sellerName=person?.name?:"",sellerPhoto=person?.photo?:"",date=date,notes=notes))},enabled=chosen!=null){Text("Salvar venda")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancelar")}})
}

@Composable private fun Field(label:String,value:String,onChange:(String)->Unit) { OutlinedTextField(value,onChange,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true) }
