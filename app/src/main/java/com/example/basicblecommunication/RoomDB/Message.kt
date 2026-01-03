package com.example.rahul.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

//////////////////////////// Message Table ////////////////////////////////////////////
@Entity(tableName = "message_table")
data class Message(
    @PrimaryKey(autoGenerate = true)
    val id: Int?,
    @ColumnInfo(name = "msg")
    val msg: String?,
)
