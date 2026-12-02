package com.example.lokasikugiven

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.io.IOException
import java.util.Locale

@SuppressLint("MissingPermission")
@Composable
fun LocationScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current

    // 1. Client FusedLocationProvider
    val fusedLocationClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }

    // 2. State yang ditampilkan di UI
    var message by remember { mutableStateOf("Tekan tombol di bawah") }
    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var address by remember { mutableStateOf("-") }
    var isTracking by remember { mutableStateOf(false) }

    // 3. Launcher runtime permission
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        message = if (result.values.any { it }) "Izin lokasi diberikan"
        else "Izin lokasi ditolak"
    }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    // 4. Cek permission
    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

    // 5. Menyimpan lokasi ke state
    fun showLocation(location: Location, msg: String) {
        currentLocation = location
        message = msg
    }

    // 6. Cadangan jika lastLocation bernilai null
    fun getCurrentLocation() {
        fusedLocationClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY,
            CancellationTokenSource().token
        ).addOnSuccessListener { location ->
            if (location != null) {
                showLocation(location, "Lokasi terkini berhasil diambil")
            } else {
                message = "Lokasi tidak tersedia"
            }
        }
    }

    // 7. Mengambil lokasi terakhir
    fun getLastLocation() {
        if (!hasPermission()) {
            message = "Izin lokasi belum diberikan"
            return
        }
        message = "Mengambil lokasi..."
        fusedLocationClient.lastLocation
            .addOnSuccessListener { location ->
                if (location != null) {
                    showLocation(location, "Lokasi terakhir berhasil diambil")
                } else {
                    getCurrentLocation()
                }
            }
            .addOnFailureListener { e -> message = "Gagal: ${e.message}" }
    }

    // Menampilkan hasil Geocoder
    fun showAddress(result: Address?) {
        address = result?.getAddressLine(0) ?: "-"
        message = if (result != null) "Alamat ditemukan"
        else "Alamat tidak ditemukan"
    }

    // Mengubah koordinat menjadi alamat dengan Geocoder
    fun getAddress() {
        val location = currentLocation
        if (location == null) {
            message = "Ambil lokasi terlebih dahulu"
            return
        }
        if (!Geocoder.isPresent()) {
            message = "Geocoder tidak tersedia"
            return
        }
        message = "Mencari alamat..."
        val geocoder = Geocoder(context, Locale.forLanguageTag("id-ID"))
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val lat = location.latitude
        val lng = location.longitude

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val listener = object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                    val first = addresses.firstOrNull()
                    mainExecutor.execute { showAddress(first) }
                }

                override fun onError(errorMessage: String?) {
                    mainExecutor.execute { showAddress(null) }
                }
            }
            geocoder.getFromLocation(lat, lng, 1, listener)
        } else {
            Thread {
                val result = try {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
                } catch (e: IOException) {
                    null
                }
                mainExecutor.execute { showAddress(result) }
            }.start()
        }
    }

    // Konfigurasi Live Tracking
    val locationRequest = remember {
        LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L)
            .setMinUpdateIntervalMillis(2000L)
            .build()
    }

    val locationCallback = remember {
        object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                currentLocation = location
                message = "Update lokasi diterima"
            }
        }
    }

    fun startLocationUpdates() {
        if (!hasPermission()) {
            message = "Izin lokasi belum diberikan"
            return
        }
        fusedLocationClient.requestLocationUpdates(
            locationRequest, locationCallback, Looper.getMainLooper()
        )
        isTracking = true
        message = "Pelacakan dimulai"
    }

    fun stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        isTracking = false
        message = "Pelacakan dihentikan"
    }

    DisposableEffect(Unit) {
        onDispose {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        }
    }

    // 8. Tampilan UI (semua komponen berada di dalam Column)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Lokasiku",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )

        InfoCard(title = "Status", content = message)

        InfoCard(
            title = "Koordinat",
            content = currentLocation?.let {
                "Lat: ${it.latitude}\nLng: ${it.longitude}"
            } ?: "-"
        )

        InfoCard(title = "Alamat", content = address)

        Button(
            onClick = { getLastLocation() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Ambil Lokasi")
        }

        OutlinedButton(
            onClick = { getAddress() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Tampilkan Alamat")
        }

        Button(
            onClick = {
                if (isTracking) stopLocationUpdates()
                else startLocationUpdates()
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isTracking) Color(0xFFD32F2F)
                else MaterialTheme.colorScheme.primary
            )
        ) {
            Text(if (isTracking) "Hentikan Pelacakan" else "Mulai Pelacakan")
        }
    }
}

@Composable
fun InfoCard(title: String, content: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = content,
                fontSize = 16.sp
            )
        }
    }
}
