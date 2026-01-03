package com.example.basicblecommunication


import android.Manifest
import android.Manifest.permission.*
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.Toolbar
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentManager
import com.example.basicblecommunication.Fragment.DeviceFragment


class MainActivity : AppCompatActivity(), FragmentManager.OnBackStackChangedListener {

    var bluetoothAdapter: BluetoothAdapter?= null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        fun PackageManager.missingSystemFeature(name: String): Boolean = !hasSystemFeature(name)

        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        supportFragmentManager.addOnBackStackChangedListener(this)
        if (savedInstanceState == null) supportFragmentManager.beginTransaction().add(R.id.fragment1, DeviceFragment(), "devices").commit()
        else
            onBackStackChanged()

    }

    override fun onBackStackChanged() {
        supportActionBar!!
            .setDisplayHomeAsUpEnabled(supportFragmentManager.backStackEntryCount > 0)
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

//    override fun onBackPressed() {
//        AlertDialog.Builder(this).apply {
//            setTitle("Please confirm.")
//            setMessage("Are you want to exit the app?")
//
//            setPositiveButton("Yes") { _, _ ->
//                // if user press yes, then finish the current activity
//                super.onBackPressed()
//            }
//
//            setNegativeButton("No"){_, _ ->
//                // if user press no, then return the activity
//                Toast.makeText(this@MainActivity, "Thank you",
//                    Toast.LENGTH_LONG).show()
//            }
//
//            setCancelable(true)
//        }.create().show()
//    }
}