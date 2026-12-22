package com.minhminhso.biberon.sync

import android.content.Context
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

object LiveSync {

    private const val PREFS = "live_sync"
    private const val KEY_CODE = "family_code"
    private const val KEY_DEVICE = "device_id"
    private const val KEY_TOMBSTONES = "tombstones"
    private const val BROKER_SSL = "ssl://broker.emqx.io:8883"
    private const val BROKER_TCP = "tcp://broker.emqx.io:1883"
    private const val TOPIC_PREFIX = "biberon-bb"

    private val scope = CoroutineScope(Dispatchers.IO)
    private val lock = Any()
    private var client: MqttClient? = null
    private var currentCode: String = ""

    fun code(context: Context): String =
        prefs(context).getString(KEY_CODE, "").orEmpty()

    fun isConnected(): Boolean =
        synchronized(lock) { client?.isConnected == true }

    fun createFamily(context: Context): String {
        val code = randomCode()
        setCode(context, code)
        return code
    }

    fun joinFamily(context: Context, rawCode: String) {
        val code = rawCode.trim().uppercase(Locale.ROOT)
        if (code.length >= 4) setCode(context, code)
    }

    fun leaveFamily(context: Context) {
        disconnect()
        prefs(context).edit().putString(KEY_CODE, "").apply()
    }

    fun start(context: Context) {
        val ctx = context.applicationContext
        val code = code(ctx)
        if (code.isBlank()) return
        scope.launch(Dispatchers.IO) { connect(ctx, code) }
    }

    fun publishUpsert(context: Context, feed: Feed) {
        publish(context, "up", listOf(feed))
    }

    fun publishDelete(context: Context, uuid: String) {
        if (uuid.isBlank()) return
        val ctx = context.applicationContext
        addTombstone(ctx, uuid)
        publish(context, "del", emptyList(), deletedUuid = uuid)
    }

    private fun setCode(context: Context, code: String) {
        prefs(context).edit().putString(KEY_CODE, code).apply()
        start(context)
    }

    private fun publish(
        context: Context,
        kind: String,
        feeds: List<Feed>,
        deletedUuid: String? = null
    ) {
        val ctx = context.applicationContext
        val code = code(ctx)
        if (code.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val c = synchronized(lock) { client } ?: return@launch
            try {
                if (!c.isConnected) return@launch
                val json = JSONObject()
                    .put("t", kind)
                    .put("device", deviceId(ctx))
                if (deletedUuid != null) json.put("uuid", deletedUuid)
                if (feeds.isNotEmpty()) {
                    val rows = JSONArray()
                    for (feed in feeds) rows.put(rowJson(ctx, feed))
                    json.put("rows", rows)
                }
                c.publish(topic(code), MqttMessage(json.toString().toByteArray(Charsets.UTF_8)))
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun connect(ctx: Context, code: String) {
        synchronized(lock) {
            if (currentCode == code && client?.isConnected == true) return
            try {
                client?.close()
            } catch (_: Exception) {
            }
            client = null
            currentCode = ""
            try {
                client = open(BROKER_SSL, ctx, code)
            } catch (_: Exception) {
                try {
                    client = open(BROKER_TCP, ctx, code)
                } catch (_: Exception) {
                    client = null
                    return
                }
            }
            currentCode = code
        }
    }

    private fun open(broker: String, ctx: Context, code: String): MqttClient {
        val c = MqttClient(broker, deviceId(ctx), MemoryPersistence())
        val options = MqttConnectOptions().apply {
            isCleanSession = true
            isAutomaticReconnect = true
            connectionTimeout = 10
            keepAliveInterval = 60
        }
        c.setCallback(object : MqttCallbackExtended {
            override fun connectComplete(reconnect: Boolean, serverURI: String) {
                try {
                    c.subscribe(topic(code), 1)
                    publishFull(ctx, code)
                } catch (_: Exception) {
                }
            }

            override fun connectionLost(cause: Throwable?) {}

            override fun messageArrived(topic: String, message: MqttMessage) {
                if (topic == topic(code)) {
                    handle(ctx, String(message.payload, Charsets.UTF_8))
                }
            }

            override fun deliveryComplete(token: IMqttDeliveryToken?) {}
        })
        c.connect(options)
        return c
    }

    private fun publishFull(ctx: Context, code: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val c = synchronized(lock) { client } ?: return@launch
                if (!c.isConnected) return@launch
                val tombstones = prefs(ctx).getStringSet(KEY_TOMBSTONES, emptySet()).orEmpty()
                val rows = AppDatabase.get(ctx).feedDao().all()
                    .filter { it.uuid.isNotBlank() && it.uuid !in tombstones }
                for (chunk in rows.chunked(100)) {
                    if (!c.isConnected) return@launch
                    val json = JSONObject()
                        .put("t", "full")
                        .put("device", deviceId(ctx))
                    val array = JSONArray()
                    for (feed in chunk) array.put(rowJson(ctx, feed))
                    json.put("rows", array)
                    c.publish(topic(code), MqttMessage(json.toString().toByteArray(Charsets.UTF_8)))
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun handle(ctx: Context, payload: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val json = JSONObject(payload)
                val device = json.optString("device")
                if (device == deviceId(ctx)) return@launch
                val kind = json.optString("t")
                val dao = AppDatabase.get(ctx).feedDao()
                if (kind == "del") {
                    val uuid = json.optString("uuid")
                    if (uuid.isNotBlank()) {
                        addTombstone(ctx, uuid)
                        dao.deleteByUuid(uuid)
                    }
                    return@launch
                }
                val rows = json.optJSONArray("rows") ?: return@launch
                val tombstones = prefs(ctx).getStringSet(KEY_TOMBSTONES, emptySet()).orEmpty()
                for (i in 0 until rows.length()) {
                    val feed = rowFromJson(rows.getJSONObject(i)) ?: continue
                    if (feed.uuid.isBlank() || feed.uuid in tombstones) continue
                    val existing = dao.findByUuid(feed.uuid)
                    if (existing != null) {
                        dao.updateByUuid(feed.uuid, feed.timestamp, feed.amountMl, feed.note, feed.type)
                    } else {
                        dao.insert(feed)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun rowJson(ctx: Context, feed: Feed): JSONObject = JSONObject()
        .put("uuid", feed.uuid)
        .put("ts", feed.timestamp)
        .put("ml", feed.amountMl)
        .put("note", feed.note)
        .put("type", feed.type.name)
        .put("author", feed.author)

    private fun rowFromJson(json: JSONObject): Feed? = try {
        Feed(
            timestamp = json.getLong("ts"),
            amountMl = json.getInt("ml"),
            note = json.optString("note"),
            type = FeedType.valueOf(json.getString("type")),
            uuid = json.optString("uuid"),
            author = json.optString("author")
        )
    } catch (_: Exception) {
        null
    }

    private fun topic(code: String) = "$TOPIC_PREFIX/$code/sync"

    private fun deviceId(ctx: Context): String {
        val prefs = prefs(ctx)
        var id = prefs.getString(KEY_DEVICE, null)
        if (id == null) {
            id = UUID.randomUUID().toString().substring(0, 8)
            prefs.edit().putString(KEY_DEVICE, id).apply()
        }
        return id
    }

    private fun addTombstone(ctx: Context, uuid: String) {
        val prefs = prefs(ctx)
        val set = prefs.getStringSet(KEY_TOMBSTONES, emptySet()).orEmpty().toMutableSet()
        set.add(uuid)
        prefs.edit().putStringSet(KEY_TOMBSTONES, set).apply()
    }

    private fun randomCode(): String {
        val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        return (1..6).map { alphabet.random() }.joinToString("")
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun disconnect() {
        synchronized(lock) {
            try {
                client?.disconnect()
            } catch (_: Exception) {
            }
            try {
                client?.close()
            } catch (_: Exception) {
            }
            client = null
            currentCode = ""
        }
    }
}
