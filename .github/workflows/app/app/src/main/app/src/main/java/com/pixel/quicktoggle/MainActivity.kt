package com.pixel.quicktoggle

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private var targetState: Boolean = false
    private val queue = ArrayDeque<() -> Unit>()

    private val stepLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        processNextStep()
    }

    private val btPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) buildAndRunSequence(targetState)
        else Toast.makeText(this, "Bluetooth permission needed", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(64, 64, 64, 64)
        }

        val btnOff = Button(this).apply {
            text = "TURN OFF ALL"
            textSize = 20f
            setPadding(40, 40, 40, 40)
            setOnClickListener { startFlow(enable = false) }
        }

        val btnOn = Button(this).apply {
            text = "TURN ON ALL"
            textSize = 20f
            setPadding(40, 40, 40, 40)
            setOnClickListener { startFlow(enable = true) }
        }

        val spacer = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 48 }

        layout.addView(btnOff, spacer)
        layout.addView(btnOn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        setContentView(layout)
    }

    private fun startFlow(enable: Boolean) {
        targetState = enable
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED
        ) {
            btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            buildAndRunSequence(enable)
        }
    }

    private fun buildAndRunSequence(enable: Boolean) {
        queue.clear()

        // 1. Check Bluetooth
        val btAdapter = (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        if (btAdapter != null && btAdapter.isEnabled != enable) {
            queue.add {
                val intent = Intent(
                    if (enable) BluetoothAdapter.ACTION_REQUEST_ENABLE
                    else "android.bluetooth.adapter.action.REQUEST_DISABLE"
                )
                stepLauncher.launch(intent)
            }
        }

        // 2. Check Wi-Fi
        val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifiManager != null && wifiManager.isWifiEnabled != enable) {
            queue.add {
                stepLauncher.launch(Intent(Settings.Panel.ACTION_WIFI))
            }
        }

        // 3. Check Location
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (locationManager != null && locationManager.isLocationEnabled != enable) {
            queue.add {
                stepLauncher.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
        }

        // 4. Check NFC
        val nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        if (nfcAdapter != null && nfcAdapter.isEnabled != enable) {
            queue.add {
                stepLauncher.launch(Intent(Settings.ACTION_NFC_SETTINGS))
            }
        }

        if (queue.isEmpty()) {
            Toast.makeText(this, "Already in desired state", Toast.LENGTH_SHORT).show()
            finishAndRemoveTask()
        } else {
            processNextStep()
        }
    }

    private fun processNextStep() {
        if (queue.isNotEmpty()) {
            queue.removeFirst().invoke()
        } else {
            finishAndRemoveTask()
        }
    }
}
