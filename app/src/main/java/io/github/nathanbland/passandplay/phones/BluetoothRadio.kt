package io.github.nathanbland.passandplay.phones

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/** How the waiting phone's service is recognized. */
private val SERVICE = UUID.fromString("6f0f2c0e-6a55-4c53-9d0e-2b8f5f1c7a41")

/**
 * Plain Bluetooth, without pairing. The link is not encrypted, which is fine for game moves.
 * Without permission every call here throws a SecurityException, which callers expect.
 */
@SuppressLint("MissingPermission")
class BluetoothRadio(private val context: Context) : Radio {
    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    val isSupported: Boolean get() = adapter != null

    override val name: String?
        get() = try {
            adapter?.name
        } catch (_: SecurityException) {
            null
        }

    private fun requireAdapter() = adapter ?: throw IOException("no Bluetooth")

    override fun scan(): Flow<List<Phone>> = callbackFlow {
        val adapter = requireAdapter()
        val phones = linkedMapOf<String, Phone>()
        fun add(device: BluetoothDevice, name: String?) {
            if (name.isNullOrBlank() || !device.mayBeAPhone()) return
            phones[device.address] = Phone(name, device.address)
            trySend(phones.values.toList())
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == BluetoothAdapter.ACTION_DISCOVERY_FINISHED) {
                    close()
                } else {
                    val device = IntentCompat.getParcelableExtra(
                        intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java,
                    )
                    if (device != null) add(device, intent.getStringExtra(BluetoothDevice.EXTRA_NAME))
                }
            }
        }
        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND).apply {
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        // Only the system can send these, whoever the receiver is open to.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        try {
            for (device in adapter.bondedDevices) add(device, device.name)
            if (!adapter.startDiscovery()) close()
            awaitClose()
        } finally {
            context.unregisterReceiver(receiver)
            adapter.cancelDiscovery()
        }
    }

    override suspend fun listen(): Pipe {
        val adapter = requireAdapter()
        val server = withContext(Dispatchers.IO) {
            adapter.listenUsingInsecureRfcommWithServiceRecord("Pass and Play", SERVICE)
        }
        return server.use { blocking(it) { it.accept() } }.toPipe()
    }

    override suspend fun dial(phone: Phone): Pipe {
        val adapter = requireAdapter()
        // Connecting is slow and unreliable while a search is still running.
        adapter.cancelDiscovery()
        val socket = adapter.getRemoteDevice(phone.address).createInsecureRfcommSocketToServiceRecord(SERVICE)
        try {
            blocking(socket) { socket.connect() }
        } catch (e: IOException) {
            socket.close()
            throw e
        }
        return socket.toPipe()
    }

    private fun BluetoothSocket.toPipe() =
        Pipe(remoteDevice.name ?: remoteDevice.address, inputStream.buffered(), outputStream, this)

    /** Leaves out headphones, televisions, watches and the like. Some phones and tablets don't say. */
    private fun BluetoothDevice.mayBeAPhone() = when (bluetoothClass?.majorDeviceClass) {
        null, BluetoothClass.Device.Major.PHONE, BluetoothClass.Device.Major.COMPUTER,
        BluetoothClass.Device.Major.MISC, BluetoothClass.Device.Major.UNCATEGORIZED -> true
        else -> false
    }

    companion object {
        /** What to ask for. Before Android 12 only searching needs anything, and that is location. */
        fun permissions(waiting: Boolean): Array<String> = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
            )
            waiting -> emptyArray()
            else -> arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
}
