package com.example.basicblecommunication.Fragment

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.ComponentName
import android.content.ContentValues.TAG
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.method.ScrollingMovementMethod
import android.text.style.ForegroundColorSpan
import android.util.Log
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.SearchView
import android.widget.TextView
import android.widget.Toast
import com.example.basicblecommunication.BLE_Library.SerialListener
import com.example.basicblecommunication.BLE_Library.SerialService
import com.example.basicblecommunication.BLE_Library.SerialSocket
import com.example.basicblecommunication.R
import com.example.basicblecommunication.Util.TextUtil
import com.example.rahul.model.Message
import com.example.rahul.repository.MessageRepository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import java.lang.Exception

class TerminalFragment : Fragment(), ServiceConnection, SerialListener {

    private enum class Connected {
        False, Pending, True
    }

    private var deviceAddress: String? = null
    private var service: SerialService? = null
    private var initialStart = true
    lateinit var receiveText: TextView
    private var connected = Connected.False
    lateinit var sendText: TextView
    private var pendingNewline = false
    private var newline: String = TextUtil.newline_crlf
    private var hexWatcher: TextUtil.HexWatcher? = null


///////////////////////// Database Part ///////////////////////////////////////
    val msgRepo: MessageRepository by lazy {
        MessageRepository(requireActivity().applicationContext)
    }

////////////////////////** Lifecycle **////////////////////////////////

    override fun onAttach(activity: Activity) {
        super.onAttach(activity)
        requireActivity().bindService(
            Intent(getActivity(), SerialService::class.java),
            this,
            Context.BIND_AUTO_CREATE
        )
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
        retainInstance = true
        deviceAddress = requireArguments().getString("device")
    }

//////////////////////////////// UI Part////////////////////////////////////////////////////////
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        val view = inflater.inflate(R.layout.fragment_terminal, container, false)
        receiveText =
            view.findViewById(R.id.receive_text) // TextView performance decreases with number of spans
        receiveText.setTextColor(resources.getColor(R.color.colorRecieveText)) // set as default color to reduce number of spans
        receiveText.setMovementMethod(ScrollingMovementMethod.getInstance())
        sendText = view.findViewById(R.id.send_text)
        hexWatcher = TextUtil.HexWatcher(sendText)
        sendText.addTextChangedListener(hexWatcher)

        /////////// Send Button /////////////

        val sendBtn = view.findViewById<View>(R.id.send_btn)
        sendBtn.setOnClickListener { v: View? ->
            send(sendText.getText().toString())
        }
        return view
    }
////////////////////////////////////////////////////////////////////////////////////////////////

    override fun onStart() {
        super.onStart()
        service?.attach(this)
            ?: requireActivity().startService(
                Intent(
                    activity,
                    SerialService::class.java
                )
            ) // prevents service destroy on unbind from recreated activity caused by orientation change
    }

    override fun onResume() {
        super.onResume()
        if (initialStart && service != null) {
            initialStart = false
            requireActivity().runOnUiThread { connect() }
        }
    }

    override fun onStop() {
        if (service != null && !requireActivity().isChangingConfigurations) service!!.detach()
        super.onStop()
    }

    override fun onDestroy() {
        if (connected != Connected.False) disconnect()
        requireActivity().stopService(Intent(activity, SerialService::class.java))
        super.onDestroy()
    }

    override fun onDetach() {
        try {
            requireActivity().unbindService(this)
        } catch (ignored: Exception) {
        }
        super.onDetach()
    }

////////////////////////////////////// Service //////////////////////////////////////////////////////////
    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
        service = (binder as SerialService.SerialBinder).service
        service!!.attach(this)
        if (initialStart && isResumed) {
            initialStart = false
            requireActivity().runOnUiThread { connect() }
        }
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        service = null
    }

////////////////////////////////////// Serial //////////////////////////////////////////////////////////
    override fun onSerialConnect() {
        status("connected")
        connected = Connected.True
    }

    override fun onSerialConnectError(e: Exception?) {
        status("connection failed: " + e!!.message)
        disconnect()
    }

    override fun onSerialRead(data: ByteArray?) {
        receive(data!!)
    }

    override fun onSerialIoError(e: Exception?) {
        status("connection lost: " + e!!.message)
        disconnect()
    }

//////////////////////////// code is mean to connect the service to the bluetooth device.////////////////////////////////////
    private fun connect() {
        try {
            val bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
            val device = bluetoothAdapter.getRemoteDevice(deviceAddress)
            status("connecting...")
            connected = Connected.Pending
            val socket = SerialSocket(requireActivity().applicationContext, device)
            service!!.connect(socket)
        } catch (e: Exception) {
            onSerialConnectError(e)
        }
    }

    private fun disconnect() {
        connected = Connected.False
        service!!.disconnect()
    }

///////////////////////////// Status oF Bluetooth ///////////////////////////////////
    private fun status(str: String) {
        val spn = SpannableStringBuilder(
            """
                  $str
                  
                  """.trimIndent()
        )
        spn.setSpan(
            ForegroundColorSpan(resources.getColor(R.color.colorStatusText)),
            0,
            spn.length,
            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        receiveText!!.append(spn)
    }

//////////////////////////// Here We Receive the data From device ////////////////////////////////////////////
    private fun receive(data: ByteArray) {
        var msg = String(data)
        if (newline == TextUtil.newline_crlf && msg.length > 0) {
            // don't show CR as ^M if directly before LF
            msg = msg.replace(TextUtil.newline_crlf, TextUtil.newline_lf)
            // special handling if CR and LF come in separate fragments
            if (pendingNewline && msg[0] == '\n') {
                val edt = receiveText.editableText
                if (edt != null && edt.length > 1) edt.replace(edt.length - 2, edt.length, "")
            }
            pendingNewline = msg[msg.length - 1] == '\r'
        }
        receiveText!!.append(TextUtil.toCaretString(msg, newline.length != 0))


////////////////////////////  Insert the Receive data in Database  ///////////////////////////////////////////////////////////////


        if (!msg.trim().equals("Connected")) {
            val message = Message(null, msg)
            GlobalScope.launch(Dispatchers.IO) {
                msgRepo.appdb.insert(message)
            }
        } else {
            Toast.makeText(activity, "Connected is Not Saved In DataBase", Toast.LENGTH_SHORT)
                .show()
        }
    }

////////////////////////// Here we send the data in the device //////////////////////////////////////////////

    private fun send(str: String) {
        if (connected != Connected.True) {
            Toast.makeText(activity, "not connected", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val msg: String
            val data: ByteArray

            msg = str
            data = (str + newline).toByteArray()

            val spn = SpannableStringBuilder(
                """
                      $msg
                     
                      """.trimIndent()
            )
            spn.setSpan(
                ForegroundColorSpan(resources.getColor(R.color.colorSendText)),
                0,
                spn.length,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            receiveText!!.append(spn)
            service!!.write(data)

//////////////////////// Message save in database////////////////////////////////////////////////
            val message = Message(null, msg)
            GlobalScope.launch(Dispatchers.IO) {
                msgRepo.appdb.insert(message)
            }

        } catch (e: Exception) {
            onSerialIoError(e)
        }
    }

}