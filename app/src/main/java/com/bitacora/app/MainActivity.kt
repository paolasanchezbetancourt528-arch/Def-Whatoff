package com.bitacora.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.bitacora.app.ui.BitacoraTheme
import com.bitacora.app.ui.Panel
import com.bitacora.app.ui.Txt
import com.bitacora.app.ui.TxtDim
import com.bitacora.app.ui.BgScreen
import com.bitacora.app.ui.Bg
import com.bitacora.app.ui.BusyDialog
import com.bitacora.app.ui.ChatScreen
import com.bitacora.app.ui.ConfirmDialog
import com.bitacora.app.ui.CropDialog
import com.bitacora.app.ui.LabelEditScreen
import com.bitacora.app.ui.LabelsScreen
import com.bitacora.app.ui.ExportSheet
import com.bitacora.app.ui.HomeScreen
import com.bitacora.app.ui.MediaScreen
import com.bitacora.app.ui.ReplyScreen
import com.bitacora.app.ui.SavedScreen
import com.bitacora.app.ui.SearchScreen
import com.bitacora.app.ui.ViewerScreen

class MainActivity : ComponentActivity() {
    private val vm: AppVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val crashFile = File(filesDir, "crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                crashFile.writeText(android.util.Log.getStackTraceString(e))
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(t, e)
        }
        val crashText: String? = try {
            if (crashFile.exists()) crashFile.readText() else null
        } catch (_: Throwable) {
            null
        }
        if (crashText != null) {
            setContent {
                BitacoraTheme {
                    var show by remember { mutableStateOf(true) }
                    if (show) {
                        CrashScreen(crashText) {
                            try { crashFile.delete() } catch (_: Throwable) {}
                            show = false
                        }
                    } else {
                        AppRoot(vm)
                    }
                }
            }
            return
        }
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            BitacoraTheme { AppRoot(vm) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onPause() {
        vm.savePos()
        super.onPause()
    }

    @Suppress("DEPRECATION")
    private fun streamOf(i: Intent): Uri? = i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)

    /** Permite compartir el chat exportado desde WhatsApp directamente a Bitácora. */
    private fun handleIntent(i: Intent?) {
        if (i == null) return
        if (i.action == Intent.ACTION_SEND) {
            val u = streamOf(i)
            if (u != null) vm.onPicked(u)
        } else if (i.action == Intent.ACTION_VIEW) {
            val u = i.data
            if (u != null) vm.onPicked(u)
        }
    }
}

@Composable
fun AppRoot(vm: AppVm) {
    val pickChat = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.onPicked(uri) else vm.cancelPick()
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        vm.onImagePicked(uri)
    }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        vm.onDocCreated(uri)
    }
    val req = vm.launch
    LaunchedEffect(req) {
        if (req != null) {
            vm.launch = null
            when (req) {
                is LaunchReq.PickChat -> pickChat.launch(arrayOf("*/*"))
                is LaunchReq.PickImage -> pickImage.launch("image/*")
                is LaunchReq.CreateDoc -> createDoc.launch(req.name)
            }
        }
    }
    BackHandler(enabled = vm.stack.size > 1) { vm.pop() }

    Box(Modifier.fillMaxSize().background(Bg)) {
        when (vm.screen) {
            Screen.Home -> HomeScreen(vm)
            Screen.Chat -> ChatScreen(vm)
            Screen.Search -> SearchScreen(vm)
            Screen.Saved -> SavedScreen(vm)
            Screen.Media -> MediaScreen(vm)
            Screen.Bg -> BgScreen(vm)
            Screen.Reply -> ReplyScreen(vm)
            Screen.Viewer -> ViewerScreen(vm)
            Screen.Labels -> LabelsScreen(vm)
            Screen.LabelEdit -> LabelEditScreen(vm)
        }
    }

    val crop = vm.cropReq
    if (crop != null) CropDialog(crop) { vm.onCropDone(it) }
    val busy = vm.busy
    if (busy != null) BusyDialog(busy)
    if (vm.showExportSheet) ExportSheet(vm)
    val ic = vm.importChoice
    if (ic != null) {
        AlertDialog(
            onDismissRequest = { vm.cancelImportChoice() },
            containerColor = Panel,
            titleContentColor = Txt,
            textContentColor = TxtDim,
            title = { Text("Ya tienes este chat") },
            text = {
                Text(
                    "Hay un chat guardado con el mismo nombre: «" + ic.title + "» (" + ic.count + " mensajes" +
                        (if (ic.range.isNotEmpty()) ", " + ic.range else "") +
                        ").\n\n¿Quieres actualizarlo con este archivo? Se sumarán solo los mensajes posteriores al último que ya tienes, sin duplicar nada."
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { vm.resolveImport(false) }) { Text("Importar como nuevo") }
                    TextButton(onClick = { vm.resolveImport(true) }) { Text("Actualizar") }
                }
            },
            dismissButton = { TextButton(onClick = { vm.cancelImportChoice() }) { Text("Cancelar") } }
        )
    }
    val pu = vm.pendingUpdate
    if (pu != null) {
        ConfirmDialog(
            title = "No encontré mensajes en común",
            text = "Este archivo no comparte ningún mensaje con el chat guardado. Puede ser otro chat, o una exportación con otro formato de fecha y hora. ¿Sumarlo igual al final?",
            confirm = "Sumar igual",
            onDismiss = { vm.confirmUpdate(false) },
            onOk = { vm.confirmUpdate(true) }
        )
    }
}


@Composable
fun CrashScreen(text: String, onContinue: () -> Unit) {
    val clip = LocalClipboardManager.current
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B141A)).statusBarsPadding().padding(16.dp)
    ) {
        Text("La app se cerró por un error", color = Color.White, fontSize = 20.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            "Copia este texto y mándaselo a Claude para que lo arregle.",
            color = Color(0xFFAEBAC1), fontSize = 14.sp
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Button(onClick = { clip.setText(AnnotatedString(text)) }) { Text("Copiar error") }
            Spacer(Modifier.padding(4.dp))
            Button(onClick = onContinue) { Text("Continuar") }
        }
        Spacer(Modifier.height(12.dp))
        SelectionContainer(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(text, color = Color(0xFFE9EDEF), fontSize = 11.sp)
        }
    }
}
