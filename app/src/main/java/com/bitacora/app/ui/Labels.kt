package com.bitacora.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bitacora.app.AppVm
import com.bitacora.app.CropReq
import com.bitacora.app.DayLabel
import com.bitacora.app.LGroup
import com.bitacora.app.LabelPalette
import com.bitacora.app.Session
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------- formas

val LabelShapes: List<Pair<String, String>> = listOf(
    Pair("round", "Círculo"),
    Pair("square", "Cuadrada"),
    Pair("rounded", "Redondeada"),
    Pair("banner", "Banner"),
    Pair("star", "Estrella"),
    Pair("heart", "Corazón")
)

private val StarShape: Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val ro = min(size.width, size.height) / 2f
    val ri = ro * 0.46f
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) ro else ri
        val a = Math.PI / 5.0 * i - Math.PI / 2.0
        val x = cx + (r * Math.cos(a)).toFloat()
        val y = cy + (r * Math.sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private val HeartShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    moveTo(w / 2f, h * 0.96f)
    cubicTo(w * -0.12f, h * 0.60f, w * 0.06f, h * -0.02f, w / 2f, h * 0.27f)
    cubicTo(w * 0.94f, h * -0.02f, w * 1.12f, h * 0.60f, w / 2f, h * 0.96f)
    close()
}

// Cinta con la punta cortada en «V» a ambos lados
private val BannerShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val n = h * 0.28f
    moveTo(0f, 0f)
    lineTo(w, 0f)
    lineTo(w - n, h / 2f)
    lineTo(w, h)
    lineTo(0f, h)
    lineTo(n, h / 2f)
    close()
}

fun labelShape(id: String): Shape = when (id) {
    "round" -> CircleShape
    "square" -> RoundedCornerShape(2.dp)
    "rounded" -> RoundedCornerShape(22.dp)
    "banner" -> BannerShape
    "star" -> StarShape
    "heart" -> HeartShape
    else -> CircleShape
}

fun labelW(l: DayLabel, base: Float): Float = if (l.shape == "banner") base * 1.9f else base
fun labelH(l: DayLabel, base: Float): Float = if (l.shape == "banner") base * 0.62f else base

fun groupColor(s: Session, l: DayLabel): Color {
    val g = s.meta.labelGroups.firstOrNull { it.id == l.groupId }
    val c = if (g != null) g.color else 0
    return Color(LabelPalette[((c % LabelPalette.size) + LabelPalette.size) % LabelPalette.size])
}

fun groupVisible(s: Session, l: DayLabel): Boolean {
    val g = s.meta.labelGroups.firstOrNull { it.id == l.groupId }
    return g == null || g.visible
}

/** Dibuja una etiqueta. [baseDp] es el tamaño base en dp (por defecto, el tamaño propio de la etiqueta). */
@Composable
fun LabelView(vm: AppVm, color: Color, l: DayLabel, modifier: Modifier = Modifier, baseDp: Float = l.size) {
    val tk = vm.labelPhotoTick
    val bmp = vm.labelBitmap(l)
    val w = labelW(l, baseDp)
    val h = labelH(l, baseDp)
    val shape = labelShape(l.shape)
    val fs = (baseDp * 0.13f).coerceIn(8f, 24f)
    Box(
        modifier.size(w.dp, h.dp).clip(shape).background(color),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(bitmap = bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (l.text.isNotBlank()) {
            if (bmp != null && l.shape != "banner") {
                Text(
                    l.text,
                    color = Color.White,
                    fontSize = fs.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(horizontal = 6.dp, vertical = 3.dp)
                )
            } else {
                Text(
                    l.text,
                    color = Color.White,
                    fontSize = fs.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = (w * 0.14f).dp, vertical = 2.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- etiquetas en el chat

/** Etiquetas «fijas»: se dibujan dentro del chat, debajo de la fecha del primer día. */
@Composable
fun FixedLabelsAt(vm: AppVm, s: Session, day: String) {
    val tk = vm.tick
    val list = s.meta.labels.filter { it.start.isNotEmpty() && !it.floating && !it.hidden && groupVisible(s, it) && s.labelStartsOn(it, day) }
    if (list.isEmpty()) return
    for (l in list) {
        key(l.id, l.rev) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                val w = labelW(l, l.size)
                val h = labelH(l, l.size)
                val room = max(0f, maxWidth.value - w)
                val x = (room * l.xf.coerceIn(0f, 1f)).dp
                Box(Modifier.fillMaxWidth().height((max(w, h) * 0.9f + 8f).dp)) {
                    Box(
                        Modifier.offset(x = x, y = ((max(w, h) - h) / 2f).dp)
                            .graphicsLayer { rotationZ = l.rot }
                            .pointerInput(l.id) {
                                detectTapGestures(onLongPress = { vm.openLabelEditor(l) })
                            }
                    ) {
                        LabelView(vm, groupColor(s, l), l)
                    }
                }
            }
        }
    }
}

/** Etiquetas «flotantes»: se quedan en pantalla mientras el día activo coincida. */
@Composable
fun FloatingLabels(vm: AppVm, s: Session, activeDay: String, modifier: Modifier = Modifier) {
    val tk = vm.tick
    if (activeDay.isEmpty()) return
    val list = s.meta.labels.filter { it.start.isNotEmpty() && it.floating && !it.hidden && groupVisible(s, it) && s.labelMatches(it, activeDay) }
    if (list.isEmpty()) return
    BoxWithConstraints(modifier) {
        val dens = LocalDensity.current
        val aw = constraints.maxWidth.toFloat()
        val ah = constraints.maxHeight.toFloat()
        for (l in list) {
            key(l.id, l.rev) {
                FloatingOne(vm, s, l, aw, ah, dens.density)
            }
        }
    }
}

@Composable
private fun FloatingOne(vm: AppVm, s: Session, l: DayLabel, aw: Float, ah: Float, density: Float) {
    var xf by remember { mutableFloatStateOf(l.xf) }
    var yf by remember { mutableFloatStateOf(l.yf) }
    var sz by remember { mutableFloatStateOf(l.size) }
    var rt by remember { mutableFloatStateOf(l.rot) }
    val wPx = labelW(l, sz) * density
    val hPx = labelH(l, sz) * density
    val roomX = max(1f, aw - wPx)
    val roomY = max(1f, ah - hPx)
    // guarda tras un momento sin tocar
    LaunchedEffect(xf, yf, sz, rt) {
        if (xf != l.xf || yf != l.yf || sz != l.size || rt != l.rot) {
            delay(500)
            vm.updateLabelGeom(l.id, xf, yf, sz, rt)
        }
    }
    var m = Modifier
        .offset { IntOffset((roomX * xf.coerceIn(0f, 1f)).roundToInt(), (roomY * yf.coerceIn(0f, 1f)).roundToInt()) }
        .pointerInput(l.id) {
            detectTapGestures(onLongPress = { vm.openLabelEditor(l) })
        }
    if (!l.locked) {
        m = m.pointerInput(l.id) {
            detectTransformGestures { _, pan, zoom, rotation ->
                xf = (xf + pan.x / roomX).coerceIn(0f, 1f)
                yf = (yf + pan.y / roomY).coerceIn(0f, 1f)
                sz = (sz * zoom).coerceIn(50f, 380f)
                rt += rotation
            }
        }
    }
    Box(m.graphicsLayer { rotationZ = rt }) {
        LabelView(vm, groupColor(s, l), l, baseDp = sz)
    }
}

// ---------------------------------------------------------------- recorte de foto

@Composable
fun CropDialog(req: CropReq, onResult: (Bitmap?) -> Unit) {
    val bmp = req.bitmap
    val circle = req.purpose == "photo"
    Dialog(onDismissRequest = { onResult(null) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = Color.Black, modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
                val dens = LocalDensity.current
                val sDp = min(maxWidth.value, maxHeight.value - 170f).coerceAtLeast(120f)
                val sPx = sDp * dens.density
                val b = max(sPx / bmp.width, sPx / bmp.height)
                var scale by remember { mutableFloatStateOf(1f) }
                var tx by remember { mutableFloatStateOf(0f) }
                var ty by remember { mutableFloatStateOf(0f) }
                val img = remember(bmp) { bmp.asImageBitmap() }
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(
                        if (circle) "Mueve y pellizca para encuadrar la foto" else "Mueve y pellizca para elegir la parte que se verá",
                        color = Color.White,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier.size(sDp.dp).clipToBounds().background(Color(0xFF111111)).pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 8f)
                                val mx = max(0f, (bmp.width * b * scale - sPx) / 2f)
                                val my = max(0f, (bmp.height * b * scale - sPx) / 2f)
                                tx = (tx + pan.x).coerceIn(-mx, mx)
                                ty = (ty + pan.y).coerceIn(-my, my)
                            }
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = img,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .requiredSize((bmp.width * b / dens.density).dp, (bmp.height * b / dens.density).dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = tx
                                    translationY = ty
                                }
                        )
                        Canvas(Modifier.fillMaxSize()) {
                            val p = Path()
                            p.fillType = PathFillType.EvenOdd
                            p.addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                            if (circle) {
                                p.addOval(androidx.compose.ui.geometry.Rect(2f, 2f, size.width - 2f, size.height - 2f))
                                drawPath(p, Color(0xAA000000))
                                drawCircle(Color.White, radius = size.width / 2f - 2f, style = Stroke(width = 3f))
                            } else {
                                drawRect(Color.White, topLeft = Offset(1f, 1f), size = Size(size.width - 2f, size.height - 2f), style = Stroke(width = 3f))
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { onResult(null) }) { Text("Cancelar") }
                        Button(onClick = {
                            val k = b * scale
                            val sizeImg = sPx / k
                            var left = bmp.width / 2f - tx / k - sizeImg / 2f
                            var top = bmp.height / 2f - ty / k - sizeImg / 2f
                            val side = min(sizeImg, min(bmp.width, bmp.height).toFloat())
                            left = left.coerceIn(0f, bmp.width - side)
                            top = top.coerceIn(0f, bmp.height - side)
                            val iside = max(1, side.roundToInt())
                            val il = min(left.roundToInt(), bmp.width - iside)
                            val tp = min(top.roundToInt(), bmp.height - iside)
                            val crop = Bitmap.createBitmap(bmp, max(0, il), max(0, tp), iside, iside)
                            val out = if (iside > 512) Bitmap.createScaledBitmap(crop, 512, 512, true) else crop
                            onResult(out)
                        }) { Text("Usar") }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- lista de etiquetas

@Composable
fun LabelsScreen(vm: AppVm) {
    val s = vm.session ?: return
    val tk = vm.tick
    var onlyFav by remember { mutableStateOf(false) }
    var newGroup by remember { mutableStateOf(false) }
    var renameG by remember { mutableStateOf<LGroup?>(null) }
    var deleteG by remember { mutableStateOf<LGroup?>(null) }
    val labels = s.meta.labels
    Scaffold(
        containerColor = Bg,
        snackbarHost = { SnackbarHost(vm.snackbar) },
        topBar = {
            BackBar("Etiquetas de días", { vm.pop() }) {
                TextButton(onClick = { vm.newLabelDraft(s.currentDay) }) { Text("+ Nueva", color = Accent) }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            LazyRow(Modifier.padding(vertical = 8.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = !onlyFav, onClick = { onlyFav = false }, label = { Text("Todas (" + labels.size + ")") }) }
                item { FilterChip(selected = onlyFav, onClick = { onlyFav = true }, label = { Text("⭐ Favoritas (" + labels.count { it.fav } + ")") }) }
                item { AssistChip(onClick = { newGroup = true }, label = { Text("+ Nuevo grupo") }) }
            }
            if (labels.isEmpty()) {
                EmptyNote("Todavía no hay etiquetas.\nToca «+ Nueva» para poner una en un día del chat, por ejemplo «Aniversario» con una foto.\nTambién puedes mantener pulsada la fecha de un día en el chat.")
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    for (g in s.meta.labelGroups) {
                        val inGroup = labels.filter { it.groupId == g.id && (!onlyFav || it.fav) }
                        if (onlyFav && inGroup.isEmpty()) continue
                        item(key = "g_" + g.id) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(18.dp).clip(CircleShape).background(Color(LabelPalette[g.color % LabelPalette.size]))
                                        .clickable { vm.cycleLabelGroupColor(g.id) }
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(g.name + " (" + inGroup.size + ")", color = Txt, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                TextButton(onClick = { vm.toggleLabelGroupVisible(g.id) }) { Text(if (g.visible) "👁 Visible" else "🚫 Oculto", color = TxtDim, fontSize = 12.sp) }
                                TextButton(onClick = { renameG = g }) { Text("✏", color = TxtDim) }
                                TextButton(onClick = { deleteG = g }) { Text("🗑", color = Danger) }
                            }
                        }
                        items(inGroup, key = { "l_" + it.id }) { l ->
                            Row(
                                Modifier.fillMaxWidth().clickable { vm.openLabelEditor(l) }.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                                    LabelView(vm, groupColor(s, l), l, baseDp = if (l.shape == "banner") 34f else 48f)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(if (l.text.isBlank()) "(sin texto)" else l.text, color = Txt, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val range = if (l.end.isNotEmpty() && l.end != l.start) l.start + " → " + l.end else l.start
                                    Text(
                                        range + (if (l.yearly) " · cada año" else "") + " · " + (if (l.floating) "🎈 flota" else "📌 fija") + (if (l.hidden) " · oculta" else ""),
                                        color = TxtDim,
                                        fontSize = 12.sp
                                    )
                                }
                                TextButton(onClick = { vm.toggleLabelFav(l.id) }) { Text(if (l.fav) "⭐" else "☆", fontSize = 18.sp, color = Accent) }
                                TextButton(onClick = { vm.jumpToDay(l.start) }) { Text("Ir", color = Accent) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (newGroup) {
        TextInputDialog("Nuevo grupo", hint = "Ej: Aniversarios, Viajes…", confirm = "Crear", onDismiss = { newGroup = false }) {
            vm.createLabelGroup(it)
            newGroup = false
        }
    }
    val rg = renameG
    if (rg != null) {
        TextInputDialog("Renombrar grupo", initial = rg.name, confirm = "Guardar", onDismiss = { renameG = null }) {
            vm.renameLabelGroup(rg.id, it)
            renameG = null
        }
    }
    val dg = deleteG
    if (dg != null) {
        ConfirmDialog(
            title = "¿Eliminar el grupo «" + dg.name + "»?",
            text = "También se eliminarán las etiquetas que tiene dentro.",
            confirm = "Eliminar",
            onDismiss = { deleteG = null },
            onOk = { vm.deleteLabelGroup(dg.id); deleteG = null }
        )
    }
}

// ---------------------------------------------------------------- editor de una etiqueta

@Composable
fun LabelEditScreen(vm: AppVm) {
    val s = vm.session ?: return
    val d = vm.editLabel ?: return
    var rv by remember { mutableIntStateOf(0) }
    val tk = rv + vm.labelPhotoTick
    var newGroup by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    val days = s.days
    val isNew = vm.editLabelIsNew

    fun idxOf(day: String): Int = max(0, days.indexOf(day))
    fun shift(cur: String, delta: Int): String {
        if (days.isEmpty()) return cur
        return days[(idxOf(cur) + delta).coerceIn(0, days.size - 1)]
    }

    Scaffold(
        containerColor = Bg,
        topBar = {
            BackBar(if (isNew) "Nueva etiqueta" else "Editar etiqueta", { vm.pop() }) {
                TextButton(onClick = {
                    if (d.start.isEmpty()) vm.snack("Elige un día") else vm.saveLabel(d)
                }) { Text("Guardar", color = Accent) }
            }
        },
        snackbarHost = { SnackbarHost(vm.snackbar) }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Box(Modifier.fillMaxWidth().height(((max(labelW(d, d.size), labelH(d, d.size)) * 0.9f).coerceAtLeast(110f) + 16f).dp), contentAlignment = Alignment.Center) {
                Box(Modifier.graphicsLayer { rotationZ = d.rot }) {
                    LabelView(vm, groupColor(s, d), d)
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = d.text,
                onValueChange = { d.text = it.take(40); rv++ },
                singleLine = true,
                label = { Text("Texto (ej: Aniversario)") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.requestImage("label") }) { Text(if (d.hasPhoto) "Cambiar foto" else "Añadir foto") }
                if (d.hasPhoto) OutlinedButton(onClick = { d.hasPhoto = false; d.photoVer++; rv++ }) { Text("Quitar foto") }
            }

            SectionTitle("Día de inicio")
            DayStepper(d.start, days.size > 0, { d.start = shift(d.start, it); if (idxOf(d.end) < idxOf(d.start)) d.end = d.start; rv++ })
            SectionTitle("Día final (si dura varios días)")
            DayStepper(d.end, days.size > 0, { d.end = shift(d.end, it); if (idxOf(d.end) < idxOf(d.start)) d.end = d.start; rv++ })
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Repetir cada año (misma fecha)", color = Txt, modifier = Modifier.weight(1f))
                Switch(checked = d.yearly, onCheckedChange = { d.yearly = it; rv++ })
            }

            SectionTitle("Cómo se muestra")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = d.floating, onClick = { d.floating = true; rv++ }, label = { Text("🎈 Flotante") })
                FilterChip(selected = !d.floating, onClick = { d.floating = false; rv++ }, label = { Text("📌 Fija en el chat") })
            }
            Text(
                if (d.floating) "Flota sobre el chat mientras estás en esos días. Arrástrala, pellizca para el tamaño y gira con dos dedos. Mantén pulsada para editarla."
                else "Aparece dentro del chat, debajo de la fecha del primer día.",
                color = TxtDim2,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )

            SectionTitle("Forma")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LabelShapes) { sh ->
                    FilterChip(selected = d.shape == sh.first, onClick = { d.shape = sh.first; rv++ }, label = { Text(sh.second) })
                }
            }

            SectionTitle("Tamaño")
            Slider(value = d.size, onValueChange = { d.size = it; rv++ }, valueRange = 50f..380f)
            SectionTitle("Giro")
            Slider(value = d.rot, onValueChange = { d.rot = it; rv++ }, valueRange = -180f..180f)
            if (d.rot != 0f) TextButton(onClick = { d.rot = 0f; rv++ }) { Text("Enderezar") }

            if (!d.floating) {
                SectionTitle("Posición en el chat (izquierda ↔ derecha)")
                Slider(value = d.xf, onValueChange = { d.xf = it; rv++ }, valueRange = 0f..1f)
            }

            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Bloquear (evita moverla sin querer)", color = Txt, modifier = Modifier.weight(1f))
                Switch(checked = d.locked, onCheckedChange = { d.locked = it; rv++ })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("⭐ Favorita", color = Txt, modifier = Modifier.weight(1f))
                Switch(checked = d.fav, onCheckedChange = { d.fav = it; rv++ })
            }

            SectionTitle("Grupo")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(s.meta.labelGroups, key = { it.id }) { g ->
                    FilterChip(selected = d.groupId == g.id, onClick = { d.groupId = g.id; rv++ }, label = { Text(g.name) })
                }
                item { AssistChip(onClick = { newGroup = true }, label = { Text("+ Nuevo grupo") }) }
            }

            Spacer(Modifier.height(20.dp))
            Button(onClick = {
                if (d.start.isEmpty()) vm.snack("Elige un día") else vm.saveLabel(d)
            }, modifier = Modifier.fillMaxWidth()) { Text("Guardar etiqueta") }
            if (!isNew) {
                TextButton(onClick = { askDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("🗑 Eliminar etiqueta", color = Danger) }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
    if (newGroup) {
        TextInputDialog("Nuevo grupo", hint = "Ej: Aniversarios, Viajes…", confirm = "Crear", onDismiss = { newGroup = false }) {
            val id = vm.createLabelGroup(it)
            if (id != null) { d.groupId = id; rv++ }
            newGroup = false
        }
    }
    if (askDelete) {
        ConfirmDialog(
            title = "¿Eliminar esta etiqueta?",
            text = "Se borra también su foto.",
            confirm = "Eliminar",
            onDismiss = { askDelete = false },
            onOk = { askDelete = false; vm.deleteLabel(d.id) }
        )
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(t, color = TxtDim, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

@Composable
private fun DayStepper(day: String, enabled: Boolean, onShift: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onShift(-30) }, enabled = enabled) { Text("−30") }
        TextButton(onClick = { onShift(-1) }, enabled = enabled) { Text("−1") }
        Text(
            if (day.isEmpty()) "—" else day,
            color = Txt,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { onShift(1) }, enabled = enabled) { Text("+1") }
        TextButton(onClick = { onShift(30) }, enabled = enabled) { Text("+30") }
    }
}
