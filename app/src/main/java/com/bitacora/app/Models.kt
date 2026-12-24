package com.bitacora.app

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Un mensaje del chat. [text] es lo que se muestra; [raw] es el texto original (con la marca de "editado" si la tenía). */
data class Msg(
    val date: String,
    val time: String,
    val sender: String?,
    val text: String,
    val raw: String,
    val edited: Boolean,
    val key: String
) {
    val system: Boolean get() = sender == null
}

/** Dónde está un archivo multimedia: dentro de qué .zip y con qué nombre de entrada. */
data class MediaRef(val file: File, val entry: String)

enum class Kind { IMAGE, VIDEO, AUDIO, FILE }

/** Marca de multimedia detectada en un mensaje: un archivo adjunto o un "omitido". */
data class Mark(val filename: String?, val omitted: String?)

class Chat(
    val messages: List<Msg>,
    val media: Map<String, MediaRef>,
    val participants: List<String>
) {
    val keyIdx: Map<String, Int> = HashMap<String, Int>().also { m ->
        for (i in messages.indices) m[messages[i].key] = i
    }
}

data class MediaItem(val idx: Int, val base: String, val ext: String, val kind: Kind, val ref: MediaRef)
data class LinkItem(val idx: Int, val url: String, val host: String)

class MediaCache(
    val media: List<MediaItem>,
    val audios: List<MediaItem>,
    val docs: List<MediaItem>,
    val links: List<LinkItem>
)

/** Fila de la lista del chat: un separador de día (msg = -1) o un mensaje. */
class ChatRow(val day: String?, val msg: Int)

data class Cat(val id: String, var name: String)

/** Grupo de etiquetas de día (Aniversarios, Viajes…). [color] es un índice de LabelPalette. */
class LGroup(val id: String, var name: String, var color: Int, var visible: Boolean)

val LabelPalette = longArrayOf(
    0xFF00A884, 0xFFE0A030, 0xFFD36A5C, 0xFF5C8FD3,
    0xFF9B6BD3, 0xFFD36BA8, 0xFF4FB3A9, 0xFF8A8F94
)

/** Etiqueta pegada a un día (o rango de días) del chat: texto, foto pequeña, forma, tamaño, giro y posición. */
class DayLabel(val id: String) {
    var text: String = ""
    var groupId: String = ""
    var start: String = ""
    var end: String = ""
    var yearly: Boolean = false
    var floating: Boolean = true
    var shape: String = "round"
    var size: Float = 120f
    var rot: Float = 0f
    var xf: Float = 0.75f
    var yf: Float = 0.25f
    var hasPhoto: Boolean = false
    var photoVer: Int = 0
    var fav: Boolean = false
    var locked: Boolean = false
    var hidden: Boolean = false
    /** Solo en memoria: sube cada vez que se guarda, para reiniciar la vista flotante. */
    var rev: Int = 0

    fun toJson(): JSONObject {
        val j = JSONObject()
        j.put("id", id)
        j.put("text", text)
        j.put("groupId", groupId)
        j.put("start", start)
        j.put("end", end)
        j.put("yearly", yearly)
        j.put("floating", floating)
        j.put("shape", shape)
        j.put("size", size.toDouble())
        j.put("rot", rot.toDouble())
        j.put("xf", xf.toDouble())
        j.put("yf", yf.toDouble())
        j.put("hasPhoto", hasPhoto)
        j.put("photoVer", photoVer)
        j.put("fav", fav)
        j.put("locked", locked)
        j.put("hidden", hidden)
        return j
    }

    fun copyLabel(): DayLabel {
        val c = fromJson(toJson())
        c.rev = rev
        return c
    }

    companion object {
        fun fromJson(j: JSONObject): DayLabel {
            val l = DayLabel(j.getString("id"))
            l.text = j.optString("text", "")
            l.groupId = j.optString("groupId", "")
            l.start = j.optString("start", "")
            l.end = j.optString("end", l.start)
            l.yearly = j.optBoolean("yearly", false)
            l.floating = j.optBoolean("floating", true)
            l.shape = j.optString("shape", "round")
            l.size = j.optDouble("size", 120.0).toFloat()
            l.rot = j.optDouble("rot", 0.0).toFloat()
            l.xf = j.optDouble("xf", 0.75).toFloat()
            l.yf = j.optDouble("yf", 0.25).toFloat()
            l.hasPhoto = j.optBoolean("hasPhoto", false)
            l.photoVer = j.optInt("photoVer", 0)
            l.fav = j.optBoolean("fav", false)
            l.locked = j.optBoolean("locked", false)
            l.hidden = j.optBoolean("hidden", false)
            return l
        }
    }
}
data class Src(val file: String, val name: String, val size: Long)

/** Datos de un chat guardado (todo lo que cambia: grupos, categorías, guardados, fondo, posición…). */
class Meta(val id: String) {
    var title: String = ""
    var count: Int = 0
    var range: String = ""
    var me: String? = null
    var meSkipped: Boolean = false
    var lastOpened: Long = 0L
    var bgId: String = "default"
    var bgDim: Int = 35
    var hasPhoto: Boolean = false
    var hasBg: Boolean = false
    var posKey: String? = null
    var posOff: Int = 0
    var posBottom: Boolean = false
    val sources = mutableListOf<Src>()
    val groups = mutableListOf<String>()
    val categories = mutableListOf<Cat>()
    val saved = LinkedHashMap<String, MutableList<String>>()
    val replies = LinkedHashMap<String, String>()
    val deletedMedia = LinkedHashSet<String>()
    val labels = mutableListOf<DayLabel>()
    val labelGroups = mutableListOf<LGroup>()

    fun toJson(): JSONObject {
        val j = JSONObject()
        j.put("id", id)
        j.put("title", title)
        j.put("count", count)
        j.put("range", range)
        j.put("me", me ?: JSONObject.NULL)
        j.put("meSkipped", meSkipped)
        j.put("lastOpened", lastOpened)
        j.put("bgId", bgId)
        j.put("bgDim", bgDim)
        j.put("hasPhoto", hasPhoto)
        j.put("hasBg", hasBg)
        j.put("posKey", posKey ?: JSONObject.NULL)
        j.put("posOff", posOff)
        j.put("posBottom", posBottom)
        val src = JSONArray()
        for (s in sources) {
            val o = JSONObject()
            o.put("file", s.file)
            o.put("name", s.name)
            o.put("size", s.size)
            src.put(o)
        }
        j.put("sources", src)
        val g = JSONArray()
        for (x in groups) g.put(x)
        j.put("groups", g)
        val c = JSONArray()
        for (x in categories) {
            val o = JSONObject()
            o.put("id", x.id)
            o.put("name", x.name)
            c.put(o)
        }
        j.put("categories", c)
        val sv = JSONObject()
        for ((k, v) in saved) {
            val a = JSONArray()
            for (x in v) a.put(x)
            sv.put(k, a)
        }
        j.put("saved", sv)
        val rp = JSONObject()
        for ((k, v) in replies) rp.put(k, v)
        j.put("replies", rp)
        val dm = JSONArray()
        for (x in deletedMedia) dm.put(x)
        j.put("deletedMedia", dm)
        val la = JSONArray()
        for (x in labels) la.put(x.toJson())
        j.put("labels", la)
        val lg = JSONArray()
        for (x in labelGroups) {
            val o = JSONObject()
            o.put("id", x.id)
            o.put("name", x.name)
            o.put("color", x.color)
            o.put("visible", x.visible)
            lg.put(o)
        }
        j.put("labelGroups", lg)
        return j
    }

    companion object {
        fun fromJson(j: JSONObject): Meta {
            val m = Meta(j.getString("id"))
            m.title = j.optString("title", "")
            m.count = j.optInt("count", 0)
            m.range = j.optString("range", "")
            m.me = if (j.isNull("me")) null else j.optString("me")
            m.meSkipped = j.optBoolean("meSkipped", false)
            m.lastOpened = j.optLong("lastOpened", 0L)
            m.bgId = j.optString("bgId", "default")
            m.bgDim = j.optInt("bgDim", 35)
            m.hasPhoto = j.optBoolean("hasPhoto", false)
            m.hasBg = j.optBoolean("hasBg", false)
            m.posKey = if (j.isNull("posKey")) null else j.optString("posKey")
            m.posOff = j.optInt("posOff", 0)
            m.posBottom = j.optBoolean("posBottom", false)
            val src = j.optJSONArray("sources")
            if (src != null) for (i in 0 until src.length()) {
                val o = src.getJSONObject(i)
                m.sources.add(Src(o.getString("file"), o.optString("name", ""), o.optLong("size", 0L)))
            }
            val g = j.optJSONArray("groups")
            if (g != null) for (i in 0 until g.length()) m.groups.add(g.getString(i))
            val c = j.optJSONArray("categories")
            if (c != null) for (i in 0 until c.length()) {
                val o = c.getJSONObject(i)
                m.categories.add(Cat(o.getString("id"), o.getString("name")))
            }
            val sv = j.optJSONObject("saved")
            if (sv != null) {
                val it = sv.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val a = sv.getJSONArray(k)
                    val list = mutableListOf<String>()
                    for (i in 0 until a.length()) list.add(a.getString(i))
                    m.saved[k] = list
                }
            }
            val rp = j.optJSONObject("replies")
            if (rp != null) {
                val it = rp.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    m.replies[k] = rp.getString(k)
                }
            }
            val dm = j.optJSONArray("deletedMedia")
            if (dm != null) for (i in 0 until dm.length()) m.deletedMedia.add(dm.getString(i))
            val la = j.optJSONArray("labels")
            if (la != null) for (i in 0 until la.length()) m.labels.add(DayLabel.fromJson(la.getJSONObject(i)))
            val lg = j.optJSONArray("labelGroups")
            if (lg != null) for (i in 0 until lg.length()) {
                val o = lg.getJSONObject(i)
                m.labelGroups.add(LGroup(o.getString("id"), o.optString("name", ""), o.optInt("color", 0), o.optBoolean("visible", true)))
            }
            return m
        }
    }
}

/** Datos generales de la app (los grupos de chats). */
class AppData {
    val groups = mutableListOf<Cat>()

    fun toJson(): JSONObject {
        val j = JSONObject()
        val g = JSONArray()
        for (x in groups) {
            val o = JSONObject()
            o.put("id", x.id)
            o.put("name", x.name)
            g.put(o)
        }
        j.put("groups", g)
        return j
    }

    companion object {
        fun fromJson(j: JSONObject): AppData {
            val a = AppData()
            val g = j.optJSONArray("groups")
            if (g != null) for (i in 0 until g.length()) {
                val o = g.getJSONObject(i)
                a.groups.add(Cat(o.getString("id"), o.getString("name")))
            }
            return a
        }
    }
}
