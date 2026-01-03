package com.example.rahul.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.rahul.dao.MessageDao
import com.example.rahul.model.Message

////////////////////////////// RoomDatabase //////////////////////////////////
@Database(entities = [Message :: class], version = 1, exportSchema = false)
public abstract class MessageDatabase : RoomDatabase() {

    abstract fun messageDao(): MessageDao

    companion object {

        @Volatile
        private var INSTANCE: MessageDatabase? = null

        fun getDatabase(context: Context): MessageDatabase? {
            val tempInstance = INSTANCE
            if (tempInstance != null) {
                return tempInstance
            }
            synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MessageDatabase::class.java,
                    "Msg_database"
                ).build()
                INSTANCE = instance
                return instance
            }

        }

    }
}
