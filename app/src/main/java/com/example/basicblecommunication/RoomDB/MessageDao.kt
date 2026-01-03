package com.example.rahul.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.example.rahul.model.Message
////////////////////////// Here we Write the Query of insert, delete, update, get //////////////////////////////////////
@Dao
interface MessageDao {

    @Insert
    fun insert(message: Message)

    @Delete
    fun delete(message: Message)


}