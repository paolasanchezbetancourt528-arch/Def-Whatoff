package com.bitacora.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import org.json.JSONObject

/** Un archivo (.zip o .txt) ya leído: mensajes, multimedia disponible y nombre del .txt interno. */
class Parsed(val messages: List<Msg>, val media: Map<String, MediaRef>, val innerName: String)

class Built(val chat: Chat, val innerName: String)

/** Guarda y lee todo en el almacenamiento interno de la app (nada sale del teléfono). */
class Repo(private val ctx: Context) {
    private val root = File(ctx.filesDir, "chats").also { it.mkdirs() }
    private val appFile = File(ctx.filesDir, "app.json")
    private val mediaCache = File(ctx.cacheDir, "media").also { it.mkdirs() }

    fun chatDir(id: String): File = File(root, id)
    fun photoFile(id: String): File = File(chatDir(id), "photo.jpg")
    fun bgFile(id: String): File = File(chatDir(id), "bg.jpg")
    fun labelFile(chatId: String, labelId: String): File = File(chatDir(chatId), "label_" + labelId + ".jpg")

    // ---------- metadatos ----------
    fun listMetas(): List<Meta> {
        val out = ArrayList<Meta>()
        val dirs = root.listFiles() ?: return out
        for (d in dirs) {
            val f = File(d, "meta.json")
            if (!f.exists()) continue
            try {
                out.add(Meta.fromJson(JSONObject(f.readText())))
            } catch (e: Exception) {
                // chat dañado: se ignora
            }
        }
        out.sortByDescending { it.lastOpened }
        return out
    }

    fun loadMeta(id: String): Meta? {
        val f = File(chatDir(id), "meta.json")
        if (!f.exists()) return null
        return try {
            Meta.fromJson(JSONObject(f.readText()))
        } catch (e: Exception) {
            null
        }
    }

    fun saveMeta(m: Meta) = saveMetaJson(m.id, m.toJson().toString())

    @Synchronized
    fun saveMetaJson(id: String, json: String) {
        val dir = chatDir(id)
        dir.mkdirs()
        val tmp = File(dir, "meta.json.tmp")
        tmp.writeText(json)
        val dst = File(dir, "meta.json")
        if (!tmp.renameTo(dst)) {
            dst.writeText(json)
            tmp.delete()
        }
    }

    fun deleteChat(id: String) {
        chatDir(id).deleteRecursively()
        File(mediaCache, id).deleteRecursively()
    }

    fun loadApp(): AppData {
        if (!appFile.exists()) return AppData()
        return try {
            AppData.fromJson(JSONObject(appFile.readText()))
        } catch (e: Exception) {
            AppData()
        }
    }

    @Synchronized
    fun saveApp(a: AppData) {
        appFile.writeText(a.toJson().toString())
    }

    // ---------- importar ----------
    fun queryName(uri: Uri): Pair<String, Long> {
        var name = "chat"
        var size = 0L
        val c = ctx.contentResolver.query(uri, null, null, null, null)
        if (c != null) {
            c.use {
                if (it.moveToFirst()) {
                    val ni = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = it.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = it.getString(ni) ?: name
                    if (si >= 0 && !it.isNull(si)) size = it.getLong(si)
                }
            }
        }
        return Pair(name, size)
    }

    fun copyToChat(uri: Uri, chatId: String, name: String): Src {
        val dir = chatDir(chatId)
        dir.mkdirs()
        var n = 0
        while (File(dir, "src_$n.zip").exists() || File(dir, "src_$n.txt").exists()) n++
        val ext = if (name.lowercase().endsWith(".txt")) "txt" else "zip"
        val f = File(dir, "src_$n.$ext")
        val input = ctx.contentResolver.openInputStream(uri) ?: throw IllegalStateException("No pude leer el archivo")
        input.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        return Src(f.name, name, f.length())
    }

    // ---------- leer un archivo ----------
    fun parseSource(src: Src, chatId: String): Parsed = parseFile(File(chatDir(chatId), src.file), src.name)

    fun parseFile(f: File, name: String): Parsed {
        if (name.lowercase().endsWith(".txt")) {
            val text = f.readText(Charsets.UTF_8).removePrefix("\uFEFF")
            val msgs = Wa.parseText(text)
            if (msgs.isEmpty()) throw IllegalStateException("El archivo no tiene el formato de un chat de WhatsApp.")
            return Parsed(msgs, emptyMap(), name)
        }
        val zip = try {
            ZipFile(f)
        } catch (e: Exception) {
            throw IllegalStateException("No pude leer el .zip. ¿Es el archivo exportado por WhatsApp?")
        }
        return zip.use { z ->
            val all = ArrayList<ZipEntry>()
            val en = z.entries()
            while (en.hasMoreElements()) all.add(en.nextElement())
            var best: ZipEntry? = null
            for (e in all) {
                if (e.isDirectory || !e.name.lowercase().endsWith(".txt")) continue
                val b = best
                if (b == null || e.size > b.size) best = e
            }
            val chosen = best ?: throw IllegalStateException("No encontré ningún .txt dentro del .zip.")
            val text = z.getInputStream(chosen).use { it.readBytes() }.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            val msgs = Wa.parseText(text)
            if (msgs.isEmpty()) throw IllegalStateException("El archivo no tiene el formato de un chat de WhatsApp.")
            val media = LinkedHashMap<String, MediaRef>()
            for (e in all) {
                if (e.isDirectory || e === chosen) continue
                media[Wa.baseName(e.name).lowercase()] = MediaRef(f, e.name)
            }
            Parsed(msgs, media, Wa.baseName(chosen.name))
        }
    }

    /** Junta todos los archivos de un chat en una sola conversación. */
    fun buildChat(meta: Meta): Built {
        if (meta.sources.isEmpty()) throw IllegalStateException("Este chat no tiene archivos guardados.")
        var msgs: List<Msg> = emptyList()
        val media = LinkedHashMap<String, MediaRef>()
        var inner = ""
        for ((i, s) in meta.sources.withIndex()) {
            val p = parseSource(s, meta.id)
            if (i == 0) inner = p.innerName
            msgs = Wa.mergeTwo(msgs, p.messages).messages
            for ((k, v) in p.media) if (!media.containsKey(k) && !meta.deletedMedia.contains(k)) media[k] = v
        }
        return Built(Chat(msgs, media, Wa.uniqueSenders(msgs)), inner)
    }

    // ---------- multimedia ----------
    fun mediaFile(chatId: String, ref: MediaRef): File {
        val dir = File(mediaCache, chatId)
        dir.mkdirs()
        val out = File(dir, ref.file.name + "__" + ref.entry.replace('/', '_').replace('\\', '_'))
        if (out.exists() && out.length() > 0) return out
        ZipFile(ref.file).use { z ->
            val e = z.getEntry(ref.entry) ?: throw IllegalStateException("Archivo no encontrado: ${ref.entry}")
            z.getInputStream(e).use { i -> out.outputStream().use { o -> i.copyTo(o) } }
        }
        return out
    }

    /** Quita de verdad los archivos eliminados de los .zip guardados (libera espacio). */
    fun purgeMedia(meta: Meta) {
        val del = meta.deletedMedia
        if (del.isEmpty()) return
        for (s in meta.sources) {
            if (!s.file.lowercase().endsWith(".zip")) continue
            val f = File(chatDir(meta.id), s.file)
            if (!f.exists()) continue
            val tmp = File(chatDir(meta.id), s.file + ".tmp")
            var removed = 0
            try {
                ZipFile(f).use { z ->
                    java.util.zip.ZipOutputStream(tmp.outputStream().buffered()).use { zo ->
                        val en = z.entries()
                        while (en.hasMoreElements()) {
                            val e = en.nextElement()
                            if (!e.isDirectory && del.contains(Wa.baseName(e.name).lowercase())) {
                                removed++
                                continue
                            }
                            val ne = ZipEntry(e.name)
                            val isTxt = e.name.lowercase().endsWith(".txt")
                            if (!e.isDirectory && !isTxt && e.size >= 0 && e.crc != -1L) {
                                ne.method = ZipEntry.STORED
                                ne.size = e.size
                                ne.compressedSize = e.size
                                ne.crc = e.crc
                            }
                            zo.putNextEntry(ne)
                            if (!e.isDirectory) z.getInputStream(e).use { i -> i.copyTo(zo) }
                            zo.closeEntry()
                        }
                    }
                }
                if (removed > 0) {
                    if (f.delete()) {
                        if (!tmp.renameTo(f)) throw IllegalStateException("No pude reemplazar el archivo guardado")
                    } else {
                        tmp.delete()
                    }
                } else {
                    tmp.delete()
                }
            } catch (e: Throwable) {
                tmp.delete()
                throw e
            }
        }
        File(mediaCache, meta.id).deleteRecursively()
    }

    /** Lee una imagen para recortarla (respetando la rotación de la cámara). */
    fun decodeForCrop(uri: Uri, maxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx || bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
        val opts = BitmapFactory.Options()
        opts.inSampleSize = sample
        val raw = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        var deg = 0
        try {
            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                val ex = android.media.ExifInterface(ins)
                deg = when (ex.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    6 -> 90
                    3 -> 180
                    8 -> 270
                    else -> 0
                }
            }
        } catch (e: Throwable) {
            deg = 0
        }
        if (deg == 0) return raw
        val mx = android.graphics.Matrix()
        mx.postRotate(deg.toFloat())
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, mx, true)
    }

    fun saveBitmapJpg(bmp: Bitmap, dest: File, quality: Int) {
        dest.parentFile?.mkdirs()
        dest.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
    }

    /** Copia fotos, videos, audios o documentos del chat a la galería / carpetas públicas del teléfono. */
    fun saveMediaToDevice(chatId: String, items: List<MediaItem>, progress: (Int, Int) -> Unit): Int {
        var saved = 0
        for ((i, item) in items.withIndex()) {
            progress(i + 1, items.size)
            try {
                val src = mediaFile(chatId, item.ref)
                var mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(item.ext) ?: "application/octet-stream"
                if (Build.VERSION.SDK_INT >= 29) {
                    val target: Pair<Uri, String> = when (item.kind) {
                        Kind.IMAGE -> Pair(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_PICTURES + "/Bitacora")
                        Kind.VIDEO -> Pair(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_MOVIES + "/Bitacora")
                        Kind.AUDIO -> Pair(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_MUSIC + "/Bitacora")
                        Kind.FILE -> Pair(MediaStore.Downloads.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_DOWNLOADS + "/Bitacora")
                    }
                    val coll: Uri = target.first
                    val rel: String = target.second
                    if (item.kind == Kind.IMAGE && !mime.startsWith("image/")) mime = "image/jpeg"
                    if (item.kind == Kind.VIDEO && !mime.startsWith("video/")) mime = "video/mp4"
                    if (item.kind == Kind.AUDIO && !mime.startsWith("audio/")) mime = "audio/ogg"
                    val v = ContentValues()
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, item.base)
                    v.put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
                    v.put(MediaStore.MediaColumns.IS_PENDING, 1)
                    val uri = ctx.contentResolver.insert(coll, v) ?: continue
                    ctx.contentResolver.openOutputStream(uri)?.use { o -> src.inputStream().use { it.copyTo(o) } }
                    val done = ContentValues()
                    done.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    ctx.contentResolver.update(uri, done, null, null)
                } else {
                    val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Bitacora")
                    dir.mkdirs()
                    src.copyTo(File(dir, item.base), overwrite = true)
                }
                saved++
            } catch (e: Throwable) {
                // se salta este archivo y se sigue con los demás
            }
        }
        return saved
    }

    /** Guarda una imagen elegida por el usuario, reducida, como foto de perfil o fondo. */
    fun saveImage(uri: Uri, dest: File, maxPx: Int) {
        dest.parentFile?.mkdirs()
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx || bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
        val opts = BitmapFactory.Options()
        opts.inSampleSize = sample
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalStateException("No pude leer esa imagen")
        val scale = minOf(1f, maxPx.toFloat() / maxOf(bmp.width, bmp.height).toFloat())
        val out: Bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
        } else bmp
        dest.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    }
}
