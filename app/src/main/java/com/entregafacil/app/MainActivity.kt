
package com.entregafacil.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ExperimentalMaterial3Api

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val shared = if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        } else ""

        setContent {
            DeliveryApp(shared)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun DeliveryApp(sharedText: String) {

        val green = Color(0xFF147D54)

        var orders by remember { mutableStateOf(OrderStore.load(this)) }
        var deliveredTab by remember { mutableStateOf(false) }
        var showAdd by remember { mutableStateOf(false) }

        var customer by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var neighborhood by remember { mutableStateOf("") }
        var details by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var pasted by remember { mutableStateOf(sharedText) }

        fun update(list: MutableList<Order>) {
            orders = list
            OrderStore.save(this, list)
        }

        MaterialTheme(colorScheme = lightColorScheme(primary = green)) {

            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Entrega Fácil") },
                        actions = {
                            IconButton(
                                onClick = {
                                    startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    )
                                }
                            ) {
                                Icon(
                                    Icons.Default.Notifications,
                                    contentDescription = "Notificações"
                                )
                            }
                        }
                    )
                },
                floatingActionButton = {
                    FloatingActionButton(onClick = { showAdd = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Adicionar")
                    }
                }
            ) { padding ->

                Column(
                    Modifier
                        .padding(padding)
                        .padding(16.dp)
                ) {

                    Text(
                        "Organize seus pedidos",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Spacer(Modifier.height(12.dp))

                    TabRow(selectedTabIndex = if (deliveredTab) 1 else 0) {

                        Tab(
                            selected = !deliveredTab,
                            onClick = { deliveredTab = false },
                            text = {
                                Text("Pendentes (${orders.count { !it.delivered }})")
                            }
                        )

                        Tab(
                            selected = deliveredTab,
                            onClick = { deliveredTab = true },
                            text = {
                                Text("Entregues (${orders.count { it.delivered }})")
                            }
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    if (!deliveredTab && pasted.isNotBlank()) {

                        OutlinedTextField(
                            value = pasted,
                            onValueChange = { pasted = it },
                            label = { Text("Mensagem compartilhada do WhatsApp") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                MessageParser.parse(pasted)?.let {
                                    update((orders + it).toMutableList())
                                    pasted = ""
                                }
                            }
                        ) {
                            Text("Importar mensagem")
                        }
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            orders.filter { it.delivered == deliveredTab },
                            key = { it.id }
                        ) { order ->

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(14.dp)) {

                                    Text(
                                        order.customer.ifBlank {
                                            "Cliente não identificado"
                                        },
                                        style = MaterialTheme.typography.titleMedium
                                    )

                                    Text(
                                        "Bairro: ${order.neighborhood.ifBlank { "Não informado" }}"
                                    )

                                    if (order.phone.isNotBlank()) {
                                        Text("Telefone: ${order.phone}")
                                    }

                                    if (order.address.isNotBlank()) {
                                        Text("Endereço: ${order.address}")
                                    }

                                    if (order.details.isNotBlank()) {
                                        Text("Pedido: ${order.details}")
                                    }

                                    if (order.amount.isNotBlank()) {
                                        Text("Valor: ${order.amount}")
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {

                                        if (!order.delivered) {
                                            Button(
                                                onClick = {
                                                    update(
                                                        orders.map {
                                                            if (it.id == order.id)
                                                                it.copy(delivered = true)
                                                            else it
                                                        }.toMutableList()
                                                    )
                                                }
                                            ) {
                                                Text("Marcar entregue")
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = {
                                                    update(
                                                        orders.map {
                                                            if (it.id == order.id)
                                                                it.copy(delivered = false)
                                                            else it
                                                        }.toMutableList()
                                                    )
                                                }
                                            ) {
                                                Text("Voltar")
                                            }
                                        }

                                        TextButton(
                                            onClick = {
                                                update(
                                                    orders.filterNot {
                                                        it.id == order.id
                                                    }.toMutableList()
                                                )
                                            }
                                        ) {
                                            Text("Excluir")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showAdd) {
                    AlertDialog(
                        onDismissRequest = { showAdd = false },
                        title = { Text("Novo pedido") },
                        text = {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(customer, { customer = it }, label = { Text("Cliente") })
                                OutlinedTextField(phone, { phone = it }, label = { Text("Telefone") })
                                OutlinedTextField(address, { address = it }, label = { Text("Endereço") })
                                OutlinedTextField(neighborhood, { neighborhood = it }, label = { Text("Bairro") })
                                OutlinedTextField(details, { details = it }, label = { Text("Pedido") })
                                OutlinedTextField(amount, { amount = it }, label = { Text("Valor") })
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    update(
                                        (orders + Order(
                                            customer = customer,
                                            phone = phone,
                                            address = address,
                                            neighborhood = neighborhood,
                                            details = details,
                                            amount = amount
                                        )).toMutableList()
                                    )

                                    customer = ""
                                    phone = ""
                                    address = ""
                                    neighborhood = ""
                                    details = ""
                                    amount = ""
                                    showAdd = false
                                }
                            ) {
                                Text("Salvar")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAdd = false }) {
                                Text("Cancelar")
                            }
                        }
                    )
                }
            }
        }
    }
}
