package com.example.concretetally

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.concretetally.data.AppDatabase
import com.example.concretetally.data.ConcreteTally
import com.example.concretetally.export.ExcelExporter
import com.example.concretetally.ocr.ParsedTallyDraft
import com.example.concretetally.ocr.TallyOcrParser
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = AppDatabase.getInstance(this).tallyDao()

        setContent {
            MaterialTheme {
                TallyTrackerScreen(dao = dao)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TallyTrackerScreen(dao: com.example.concretetally.data.TallyDao) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val tallies by dao.getAllTallies().collectAsState(initial = emptyList())
    val totalVolume = remember(tallies) { tallies.sumOf { it.volume } }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var draftToConfirm by remember { mutableStateOf<ParsedTallyDraft?>(null) }
    var isScanning by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Concrete Tally Tracker", fontWeight = FontWeight.Bold)
                        Text(
                            "Total: %.2f units (${tallies.size} loads)".format(totalVolume),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val rows = dao.getAllForExport()
                                if (rows.isEmpty()) {
                                    Toast.makeText(context, "No tallies to export", Toast.LENGTH_SHORT).show()
                                } else {
                                    ExcelExporter.exportAndShare(context, rows)
                                }
                            }
                        },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Excel")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.48f)
            ) {
                if (hasCameraPermission) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                            cameraProviderFuture.addListener({
                                val cameraProvider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val capture = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()
                                imageCapture = capture

                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    capture
                                )
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        }
                    )

                    Button(
                        onClick = {
                            val capture = imageCapture ?: return@Button
                            isScanning = true
                            capture.takePicture(
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        scope.launch {
                                            draftToConfirm = TallyOcrParser.scanImageProxy(image)
                                            isScanning = false
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        isScanning = false
                                        Toast.makeText(context, "Capture failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        },
                        enabled = !isScanning,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isScanning) "Reading Ticket..." else "Scan Tally")
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("Grant Camera Permission")
                        }
                    }
                }
            }

            HorizontalDivider()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.52f),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tallies, key = { it.id }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Ticket #${item.ticketNumber.ifBlank { "N/A" }} • Truck ${item.truckNumber.ifBlank { "-" }}",
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Vol: ${item.volume} | Grade: ${item.mixGrade.ifBlank { "-" }} | Slump: ${item.slump.ifBlank { "-" }}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = { scope.launch { dao.delete(item) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }

        draftToConfirm?.let { draft ->
            ConfirmTallyDialog(
                draft = draft,
                onDismiss = { draftToConfirm = null },
                onSave = { confirmedTally ->
                    scope.launch {
                        dao.insert(confirmedTally)
                        draftToConfirm = null
                    }
                }
            )
        }
    }
}

@Composable
fun ConfirmTallyDialog(
    draft: ParsedTallyDraft,
    onDismiss: () -> Unit,
    onSave: (ConcreteTally) -> Unit
) {
    var ticket by remember { mutableStateOf(draft.ticketNumber) }
    var truck by remember { mutableStateOf(draft.truckNumber) }
    var volume by remember { mutableStateOf(draft.volume) }
    var grade by remember { mutableStateOf(draft.mixGrade) }
    var slump by remember { mutableStateOf(draft.slump) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Verify Scanned Tally") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = ticket, onValueChange = { ticket = it }, label = { Text("Ticket #") })
                OutlinedTextField(value = truck, onValueChange = { truck = it }, label = { Text("Truck #") })
                OutlinedTextField(
                    value = volume,
                    onValueChange = { volume = it },
                    label = { Text("Volume (m³ / CY)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(value = grade, onValueChange = { grade = it }, label = { Text("Mix Grade (e.g. C30/37)") })
                OutlinedTextField(value = slump, onValueChange = { slump = it }, label = { Text("Slump") })
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    ConcreteTally(
                        ticketNumber = ticket.trim(),
                        truckNumber = truck.trim(),
                        volume = volume.toDoubleOrNull() ?: 0.0,
                        mixGrade = grade.trim(),
                        slump = slump.trim(),
                        rawOcrText = draft.rawText
                    )
                )
            }) {
                Text("Save Tally")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
