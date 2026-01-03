package com.example.basicblecommunication.Fragment

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.*
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.*
import android.provider.Settings
import android.util.Log
import android.view.*
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.fragment.app.ListFragment
import com.example.basicblecommunication.R
import java.util.*
import kotlin.Comparator
import kotlin.collections.ArrayList

class DeviceFragment: ListFragment() {
    private enum class ScanState {
        NONE, LE_SCAN, DISCOVERY, DISCOVERY_FINISHED
    }

    private var scanState = ScanState.NONE
    private val leScanStopHandler = Handler() //A Handler allows you to send and process Message and Runnable objects associated with a thread's MessageQueue.
    private val leScanCallback: BluetoothAdapter.LeScanCallback //Callback reporting an LE device found during a device scan
    private val discoveryBroadcastReceiver: BroadcastReceiver //Broadcast Receivers can send or receive messages from other applications or from the system itself.
    private val discoveryIntentFilter: IntentFilter
    private var menu: Menu? = null
    private var bluetoothAdapter: BluetoothAdapter? = null
    private val listItems = ArrayList<BluetoothDevice?>()
    private var listAdapter: ArrayAdapter<BluetoothDevice>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
        if (requireActivity().packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)) bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        listAdapter = object : ArrayAdapter<BluetoothDevice>(requireActivity(), 0, listItems) {

            @SuppressLint("MissingPermission")
            override fun getView(position: Int, view: View?, parent: ViewGroup): View {
                var view = view
                val device = listItems[position]
                if (view == null) view = activity!!.layoutInflater.inflate(R.layout.device_list_item, parent, false)
                val text1 = view!!.findViewById<TextView>(R.id.text1)
                val text2 = view.findViewById<TextView>(R.id.text2)

                Log.d("TAG", "getView: "+ listItems[position]!!.name)
                text1.text = device!!.name
                text2.text = device.address

                return view
            }
        }

    }
//////////////////////////////////////// Scan Device List ////////////////////////////////////////////////////////
    override fun onActivityCreated(savedInstanceState: Bundle?) {
        super.onActivityCreated(savedInstanceState)
        setListAdapter(null)
        val header: View = requireActivity().layoutInflater.inflate(R.layout.device_list_header, null, false)
        listView.addHeaderView(header, null, false)
        setEmptyText("initializing...")
        (listView.emptyView as TextView).textSize = 18f
        setListAdapter(listAdapter)

    }
////////////////////////////////// Menu //////////////////////////////////////////////////////////////
    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.menu_devices, menu)
        this.menu = menu

//        val manger = getSystemService(Context.SEARCH_SERVICE) as SearchManager
        val searchItem = menu?.findItem(R.id.action_search)
        val searchView = searchItem?.actionView as SearchView
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener{
            override fun onQueryTextSubmit(query: String?): Boolean {
                searchView.clearFocus()
                searchView.setQuery("",false)
                searchItem.collapseActionView()
                listAdapter?.filter?.filter(query)
                return true
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                listAdapter?.filter?.filter(newText)
                return true
            }

        })
        if (bluetoothAdapter == null) {
            menu.findItem(R.id.bt_settings).isEnabled = false
            menu.findItem(R.id.ble_scan).isEnabled = false
        } else if (!bluetoothAdapter!!.isEnabled) {
            menu.findItem(R.id.ble_scan).isEnabled = false
        }
    }
//////////////////////////////// //////////////////////////////

    /*The code starts by registering a receiver for the discovery broadcast.
    *The code then checks if Bluetooth is enabled or not, and if it's disabled,
    * the user is notified that they need to enable Bluetooth in order to scan devices.
    * If Bluetooth is enabled, the code finds an item with id R.id.ble_scan which has been set as disabled
    * so that when it's enabled again, it will be able to find all nearby devices again.
    */
    override fun onResume() {
        super.onResume()
        requireActivity().registerReceiver(discoveryBroadcastReceiver, discoveryIntentFilter)
        if (bluetoothAdapter == null) {
            setEmptyText("<bluetooth LE not supported>")
        } else if (!bluetoothAdapter!!.isEnabled) {
            setEmptyText("<bluetooth is disabled>")
            if (menu != null) {
                listItems.clear()
                listAdapter!!.notifyDataSetChanged()
                menu!!.findItem(R.id.ble_scan).isEnabled = false
            }
        } else {
            setEmptyText("<use SCAN to refresh devices>")
            if (menu != null) menu!!.findItem(R.id.ble_scan).isEnabled = true
        }
    }

    override fun onPause() {
        super.onPause()
        stopScan()
        requireActivity().unregisterReceiver(discoveryBroadcastReceiver)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        menu = null
    }
//////////////////////////// MenuItem on Select ////////////////////////////////////
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val id = item.itemId
        return if (id == R.id.ble_scan) {
            startScan()
            true
        } else if (id == R.id.ble_scan_stop) {
            stopScan()
            true
        } else if (id == R.id.bt_settings) {
            val intent = Intent()
            intent.action = Settings.ACTION_BLUETOOTH_SETTINGS
            startActivity(intent)
            true
        }
        else {
            super.onOptionsItemSelected(item)
        }
    }
//////////////////////////// Start Scan the Device  //////////////////////////////////
    @SuppressLint("StaticFieldLeak") // AsyncTask needs reference to this fragment
    private fun startScan() {
        if (scanState != ScanState.NONE) return
        scanState = ScanState.LE_SCAN
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (requireActivity().checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                scanState = ScanState.NONE
                val builder = AlertDialog.Builder(
                    activity
                )
                builder.setTitle(R.string.location_permission_title)
                builder.setMessage(R.string.location_permission_message)
                builder.setPositiveButton(
                    android.R.string.ok
                ) { dialog: DialogInterface?, which: Int ->
                    requestPermissions(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                        0
                    )
                }
                builder.show()
                return
            }
            val locationManager =
                requireActivity().getSystemService(Context.LOCATION_SERVICE) as LocationManager
            var locationEnabled = false
            try {
                locationEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            } catch (ignored: Exception) {
            }
            try {
                locationEnabled =
                    locationEnabled or locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            } catch (ignored: Exception) {
            }
            if (!locationEnabled) scanState = ScanState.DISCOVERY
            // Starting with Android 6.0 a bluetooth scan requires ACCESS_COARSE_LOCATION permission, but that's not all!
            // LESCAN also needs enabled 'location services', whereas DISCOVERY works without.
            // Most users think of GPS as 'location service', but it includes more, as we see here.
            // Instead of asking the user to enable something they consider unrelated,
            // we fall back to the older API that scans for bluetooth classic _and_ LE
            // sometimes the older API returns less results or slower
        }
        listItems.clear()
        listAdapter!!.notifyDataSetChanged()
        setEmptyText("<scanning...>")
        menu!!.findItem(R.id.ble_scan).isVisible = false
        menu!!.findItem(R.id.ble_scan_stop).isVisible = true
        if (scanState == ScanState.LE_SCAN) {
            leScanStopHandler.postDelayed({ stopScan() }, LE_SCAN_PERIOD)
            object : AsyncTask<Void?, Void?, Void?>() {
                override fun doInBackground(params: Array<Void?>): Void? {
                    bluetoothAdapter!!.startLeScan(null, leScanCallback)
                    return null
                }
            }.execute() // start async to prevent blocking UI, because startLeScan sometimes take some seconds
        } else {
            bluetoothAdapter!!.startDiscovery()
        }
    }
////////////////////////////  Permission Requested ////////////////////////////////////
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        // ignore requestCode as there is only one in this fragment
        if (grantResults.size > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Handler(Looper.getMainLooper()).postDelayed(
                { startScan() },
                1
            ) // run after onResume to avoid wrong empty-text
        } else {
            val builder = AlertDialog.Builder(
                activity
            )
            builder.setTitle(getText(R.string.location_denied_title))
            builder.setMessage(getText(R.string.location_denied_message))
            builder.setPositiveButton(android.R.string.ok, null)
            builder.show()
        }
    }
/////////////* code is trying to update the list of devices that are currently connected.*//////////////////////////

    private fun updateScan(device: BluetoothDevice) {
        if (scanState == ScanState.NONE) return
            if(device.name!=null)
            {
                if (!listItems.contains(device)) {
                if(device.name.contains("BLE_Test") || device.name.contains("NAVIK")) {
                    listItems.add(device)
                    listItems.sortWith(Comparator { a: BluetoothDevice?, b: BluetoothDevice? ->
                        compareTo(
                            a!!,
                            b!!
                        )
                    })
                }
               listAdapter!!.notifyDataSetChanged()
            }

        }
    }
//////////////////////////////////// Stop Scan ///////////////////////////////////////////////////////
    private fun stopScan() {
        if (scanState == ScanState.NONE) return
        setEmptyText("<no bluetooth devices found>")
        if (menu != null) {
            menu!!.findItem(R.id.ble_scan).isVisible = true
            menu!!.findItem(R.id.ble_scan_stop).isVisible = false
        }
        when (scanState) {
            ScanState.LE_SCAN -> {
                leScanStopHandler.removeCallbacks { stopScan() }
                bluetoothAdapter!!.stopLeScan(leScanCallback)
            }
            ScanState.DISCOVERY -> bluetoothAdapter!!.cancelDiscovery()
            else -> {}
        }
        scanState = ScanState.NONE
    }
    /////////////////////////// onListItemClick  //////////////////////////////////
    override fun onListItemClick(l: ListView, v: View, position: Int, id: Long) {
        stopScan()
        val device = listItems[position - 1]
        val args = Bundle()
        args.putString("device", device!!.address)
        val fragment: Fragment = TerminalFragment()
        fragment.arguments = args
        requireFragmentManager().beginTransaction().replace(R.id.fragment1, fragment, "terminal").addToBackStack(null).commit()
    }
//////////////////////////////////////////////////////////////////////////////////////////////////////////////
    companion object {
        private const val LE_SCAN_PERIOD: Long = 10000 // similar to bluetoothAdapter.startDiscovery
        /**
         * sort by name, then address. sort named devices first
         */
        fun compareTo(a: BluetoothDevice, b: BluetoothDevice): Int {
            val aValid = a.name != null && !a.name.isEmpty()
            val bValid = b.name != null && !b.name.isEmpty()
            if (aValid && bValid) {
                val ret = a.name.compareTo(b.name)
                return if (ret != 0) ret else a.address.compareTo(b.address)
            }
            if (aValid) return -1
            return if (bValid) +1 else a.address.compareTo(b.address)
        }
    }
    /*ScanCallback function that will be called when the device is scanned.*/
    init {
        leScanCallback =
            BluetoothAdapter.LeScanCallback { device: BluetoothDevice?, rssi: Int, scanRecord: ByteArray? ->
                if (device != null && activity != null) {
                    requireActivity().runOnUiThread { updateScan(device) }   ////it runs an activity on its UI thread to update the scan ,than, updateScan Method
                }
            }
        discoveryBroadcastReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (BluetoothDevice.ACTION_FOUND == intent.action) {
                    val device =
                        intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    if (device!!.type != BluetoothDevice.DEVICE_TYPE_CLASSIC && activity != null) {
                        activity!!.runOnUiThread { updateScan(device) }
                    }
                }
                if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED == intent.action) {
                    scanState = ScanState.DISCOVERY_FINISHED // don't cancel again
                    stopScan()
                }
            }
        }
        discoveryIntentFilter = IntentFilter()
        discoveryIntentFilter.addAction(BluetoothDevice.ACTION_FOUND)
        discoveryIntentFilter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
    }

}