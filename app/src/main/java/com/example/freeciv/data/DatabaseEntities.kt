package com.example.freeciv.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.freeciv.model.ProtocolType

@Entity(tableName = "server_bookmarks")
data class ServerBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val host: String,
    val port: Int,
    val wsPath: String = "/civsocket",
    val protocol: String = ProtocolType.STANDARD_TCP_3_2.name,
    val playerName: String = "Player",
    val lastConnectedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_saves")
data class LocalSaveEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileName: String,
    val ruleset: String,
    val turn: Int,
    val year: Int,
    val nationName: String,
    val savedAt: Long = System.currentTimeMillis()
)
