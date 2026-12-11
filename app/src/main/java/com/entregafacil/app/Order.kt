package com.entregafacil.app

data class Order(
    val id: Long = System.currentTimeMillis(),
    val customer: String = "",
    val phone: String = "",
    val contact2: String = "",
    val address: String = "",
    val neighborhood: String = "",
    val city: String = "",
    val reference: String = "",
    val freight: Double = 0.0,
    val details: String = "",
    val amount: String = "",
    val date: String = "",
    val time: String = "",
    val delivered: Boolean = false,
    val sellerId: Long = 0L,
    val sellerName: String = "",
    val sellerPhoto: String = "",
    val sellerCommission: Double = 0.0,
    val deliveryPeople: List<AssignedPerson> = emptyList(),
    val deliveredAt: Long = 0L,
    val productId: Long = 0L,
    val productName: String = "",
    val salePrice: Double = 0.0,
    val bedItems: List<BedLine> = emptyList(),
    val paymentMethod: String = "",
    val paymentInstallments: Int = 1,
    val sortOrder: Int = 0
)

data class BedLine(
    val productId: Long,
    val name: String,
    val quantity: Int,
    val unitCommission: Double,
    val unitPrice: Double = 0.0
)

data class AssignedPerson(val id: Long, val name: String, val photo: String, val fee: Double)

data class Person(
    val id: Long = System.currentTimeMillis(), val name: String = "", val phone: String = "",
    val photo: String = "", val isDriver: Boolean = false, val isSeller: Boolean = false,
    val deliveryFee: Double = 0.0
)

data class BedProduct(
    val id: Long = System.currentTimeMillis(), val name: String = "",
    val commission: Double = 0.0, val price: Double = 0.0, val photo: String = ""
)

data class Sale(
    val id: Long = System.currentTimeMillis(), val customer: String = "", val phone: String = "",
    val productId: Long = 0L, val productName: String = "", val price: Double = 0.0,
    val commission: Double = 0.0, val sellerId: Long = 0L, val sellerName: String = "",
    val sellerPhoto: String = "", val date: String = "", val notes: String = ""
)
