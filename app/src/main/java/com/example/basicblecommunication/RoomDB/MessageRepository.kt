package com.example.rahul.repository

import android.content.Context
import android.os.AsyncTask
import com.example.rahul.dao.MessageDao
import com.example.rahul.database.MessageDatabase
import com.example.rahul.model.Message

///////////////////////////// Repository ///////////////////////////////////
class MessageRepository (context: Context) {

    var appdb: MessageDao = MessageDatabase.getDatabase(context)?.messageDao()!!

}