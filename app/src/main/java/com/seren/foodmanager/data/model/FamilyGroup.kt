package com.seren.foodmanager.data.model

data class FamilyGroup(
    val id: String = "",
    val name: String = "",
    val memberIds: List<String> = emptyList(),
    val inviteCode: String = "",        // codice alfanumerico per unirsi
    val friendFamilyIds: List<String> = emptyList(), // famiglie amiche per i ricettari condivisi
    val createdAt: Long = 0L
)
