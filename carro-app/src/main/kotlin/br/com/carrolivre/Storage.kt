package br.com.carrolivre

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import br.com.carrolivre.core.Car
import br.com.carrolivre.core.Credentials
import br.com.carrolivre.core.Guard
import br.com.carrolivre.core.Maintenance
import br.com.carrolivre.core.Photo
import br.com.carrolivre.core.Place
import br.com.carrolivre.core.Refuel
import br.com.carrolivre.core.Session
import br.com.carrolivre.core.Snapshot
import br.com.carrolivre.core.distance
import java.io.File
import java.security.KeyStore
import java.time.Instant
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

@Serializable data class Secret(val credentials: Credentials, val session: Session? = null)
@Serializable data class Preset(val name: String, val temperature: Int, val minutes: Int, val defrost: Boolean)
/** [days]: 1 = segunda ... 7 = domingo. */
@Serializable data class Reminder(val hour: Int, val minute: Int, val days: Set<Int>)
@Serializable private data class SavedGuard(val odometer: Double?, val latitude: Double?, val longitude: Double?)

/** E-mail, senha, PIN e sessão, cifrados com uma chave AES presa ao Android Keystore. */
class Vault(context: Context) {
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)

    fun load(): Secret? = prefs.getString("secret", null)?.let { saved ->
        runCatching {
            val bytes = Base64.decode(saved, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(MODE).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12)) }
            Json.decodeFromString<Secret>(String(cipher.doFinal(bytes, 12, bytes.size - 12)))
        }.getOrNull()
    }

    fun save(secret: Secret) {
        val cipher = Cipher.getInstance(MODE).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val bytes = cipher.iv + cipher.doFinal(Json.encodeToString(Secret.serializer(), secret).toByteArray())
        prefs.edit().putString("secret", Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
    }

    fun clear() = prefs.edit().clear().apply()

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }

    private companion object { const val ALIAS = "carro-livre"; const val MODE = "AES/GCM/NoPadding" }
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var demo by flag("demo", false)
    var watch by flag("watch", true)
    /** Acordar o carro uma vez para confirmar que ficou aberto ou destrancado. */
    var confirm by flag("confirm", true)
    /** A Hyundai recusou o login: nada em segundo plano até entrar de novo. */
    var blocked by flag("blocked", false)
    var interval: Int
        get() = prefs.getInt("interval", 30)
        set(v) = prefs.edit().putInt("interval", v).apply()
    var selected: String?
        get() = prefs.getString("selected", null)
        set(v) = prefs.edit().putString("selected", v).apply()
    var cars: List<Car>
        get() = read("cars") ?: emptyList()
        set(v) = write("cars", v)
    var presets: List<Preset>
        get() = read("presets") ?: listOf(Preset("Conforto", 22, 10, false), Preset("Sol forte", 17, 10, false), Preset("Desembaçar", 24, 10, true))
        set(v) = write("presets", v)
    var reminders: List<Reminder>
        get() = read("reminders") ?: emptyList()
        set(v) = write("reminders", v)

    fun guard(car: Car): Guard? = read<SavedGuard>("guard:${car.id}")?.let { g ->
        Guard(g.odometer, g.latitude?.let { lat -> g.longitude?.let { Place(lat, it) } })
    }
    fun setGuard(car: Car, guard: Guard?) {
        if (guard == null) prefs.edit().remove("guard:${car.id}").apply()
        else write("guard:${car.id}", SavedGuard(guard.odometer, guard.place?.latitude, guard.place?.longitude))
    }
    fun sent(car: Car): Set<String> = prefs.getStringSet("sent:${car.id}", null).orEmpty().toSet()
    fun setSent(car: Car, keys: Set<String>) = prefs.edit().putStringSet("sent:${car.id}", keys).apply()
    fun checked(car: Car): Long = prefs.getLong("checked:${car.id}", 0)
    fun setChecked(car: Car, at: Long) = prefs.edit().putLong("checked:${car.id}", at).apply()

    private fun flag(key: String, default: Boolean) = object : kotlin.properties.ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = prefs.getBoolean(key, default)
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    }
    private inline fun <reified T> read(key: String): T? = prefs.getString(key, null)?.let { runCatching { Json.decodeFromString<T>(it) }.getOrNull() }
    private inline fun <reified T> write(key: String, value: T) = prefs.edit().putString(key, Json.encodeToString(value)).apply()
}

/** Foto 360° guardada; [at] também dá nome ao arquivo. */
data class SavedPhoto(val at: Instant, val sizes: List<Int>)

class Database(context: Context) : SQLiteOpenHelper(context, "carro.db", null, 2) {
    private val photoDir = File(context.filesDir, "photos")

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE snapshot(car TEXT, at INTEGER, battery INTEGER, lat REAL, lon REAL, raw TEXT, PRIMARY KEY(car, at))")
        db.execSQL("CREATE TABLE refuel(id INTEGER PRIMARY KEY, car TEXT, day TEXT, odometer REAL, liters REAL, cost REAL, full INTEGER)")
        db.execSQL("CREATE TABLE maintenance(id INTEGER PRIMARY KEY, car TEXT, name TEXT, km INTEGER, months INTEGER, last_km REAL, last_day TEXT)")
        createPhotos(db)
    }
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) { if (old < 2) createPhotos(db) }
    private fun createPhotos(db: SQLiteDatabase) = db.execSQL("CREATE TABLE photo(at INTEGER PRIMARY KEY, car TEXT, sizes TEXT)")

    /** As fotos ficam na área privada do app; ninguém mais lê sem você compartilhar. */
    fun file(p: SavedPhoto) = File(photoDir, "${p.at.toEpochMilli()}.jpg")
    fun add(car: Car, photo: Photo, at: Instant = Instant.now()): SavedPhoto {
        val saved = SavedPhoto(Instant.ofEpochMilli(at.toEpochMilli()), photo.sizes)
        photoDir.mkdirs()
        file(saved).writeBytes(photo.jpeg)
        writableDatabase.insertOrThrow("photo", null, ContentValues().apply {
            put("at", saved.at.toEpochMilli()); put("car", car.id); put("sizes", saved.sizes.joinToString(","))
        })
        return saved
    }
    fun photos(car: Car) = photos(car.id)
    private fun photos(carId: String): List<SavedPhoto> = readableDatabase
        .rawQuery("SELECT at, sizes FROM photo WHERE car = ? ORDER BY at DESC", arrayOf(carId))
        .rows { SavedPhoto(Instant.ofEpochMilli(getLong(0)), getString(1).split(',').map(String::toInt)) }
    fun remove(p: SavedPhoto) {
        file(p).delete()
        writableDatabase.delete("photo", "at = ?", arrayOf(p.at.toEpochMilli().toString()))
    }

    fun record(car: Car, s: Snapshot) {
        val at = s.at?.epochSecond ?: return
        writableDatabase.insertWithOnConflict("snapshot", null, ContentValues().apply {
            put("car", car.id); put("at", at); put("battery", s.battery12v)
            put("lat", s.place?.latitude); put("lon", s.place?.longitude); put("raw", s.raw.toString())
        }, SQLiteDatabase.CONFLICT_REPLACE)
        writableDatabase.delete("snapshot", "at < ?", arrayOf((Instant.now().epochSecond - 180L * 86400).toString()))
    }

    private fun snapshot(where: String, vararg args: String) = readableDatabase
        .rawQuery("SELECT raw FROM snapshot WHERE $where ORDER BY at DESC LIMIT 1", args)
        .rows { Snapshot(Json.parseToJsonElement(getString(0)).jsonObject) }.firstOrNull()
    fun last(car: Car) = snapshot("car = ?", car.id)
    fun at(car: Car, at: Long) = snapshot("car = ? AND at = ?", car.id, at.toString())

    /** Menor carga da bateria 12 V nos últimos 30 dias. */
    fun lowestBattery(car: Car): Int? = readableDatabase.rawQuery("SELECT MIN(battery) FROM snapshot WHERE car = ? AND at > ?",
        arrayOf(car.id, (Instant.now().epochSecond - 30L * 86400).toString())).rows { if (isNull(0)) null else getInt(0) }.firstOrNull()

    /** Paradas recentes: junta leituras seguidas no mesmo lugar e guarda a hora da primeira. */
    fun places(car: Car, limit: Int = 8): List<Pair<Instant, Place>> {
        val out = ArrayList<Pair<Instant, Place>>()
        readableDatabase.rawQuery("SELECT at, lat, lon FROM snapshot WHERE car = ? AND lat IS NOT NULL ORDER BY at DESC LIMIT 2000", arrayOf(car.id))
            .rows { Instant.ofEpochSecond(getLong(0)) to Place(getDouble(1), getDouble(2)) }.forEach { row ->
                if (out.isNotEmpty() && distance(out.last().second, row.second) < 150) out[out.size - 1] = row.first to out.last().second
                else out += row
            }
        return out.take(limit)
    }

    fun refuels(car: Car): List<Refuel> = readableDatabase
        .rawQuery("SELECT id, day, odometer, liters, cost, full FROM refuel WHERE car = ? ORDER BY odometer DESC", arrayOf(car.id))
        .rows { Refuel(getLong(0), LocalDate.parse(getString(1)), getDouble(2), getDouble(3), getDouble(4), getInt(5) == 1) }
    fun add(car: Car, r: Refuel) = writableDatabase.insertOrThrow("refuel", null, ContentValues().apply {
        put("car", car.id); put("day", r.date.toString()); put("odometer", r.odometer); put("liters", r.liters); put("cost", r.cost); put("full", if (r.full) 1 else 0)
    })
    fun remove(r: Refuel) = writableDatabase.delete("refuel", "id = ?", arrayOf(r.id.toString()))

    fun maintenance(car: Car): List<Maintenance> = readableDatabase
        .rawQuery("SELECT id, name, km, months, last_km, last_day FROM maintenance WHERE car = ? ORDER BY name", arrayOf(car.id))
        .rows { Maintenance(getLong(0), getString(1), if (isNull(2)) null else getInt(2), if (isNull(3)) null else getInt(3), getDouble(4), LocalDate.parse(getString(5))) }
    fun save(car: Car, m: Maintenance) {
        val values = ContentValues().apply {
            put("car", car.id); put("name", m.name); put("km", m.everyKm); put("months", m.everyMonths); put("last_km", m.lastKm); put("last_day", m.lastDate.toString())
        }
        if (m.id == 0L) writableDatabase.insertOrThrow("maintenance", null, values)
        else writableDatabase.update("maintenance", values, "id = ?", arrayOf(m.id.toString()))
    }
    fun remove(m: Maintenance) = writableDatabase.delete("maintenance", "id = ?", arrayOf(m.id.toString()))

    fun forget(carId: String) {
        photos(carId).forEach(::remove)
        listOf("snapshot", "refuel", "maintenance").forEach { writableDatabase.delete(it, "car = ?", arrayOf(carId)) }
    }

    private fun <T> Cursor.rows(map: Cursor.() -> T): List<T> = use { buildList { while (moveToNext()) add(map()) } }
}
