package com.mas.store

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

object Cfg {
    const val URL = "https://swilkkirhaaxbzckoeql.supabase.co"
    const val ANON = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InN3aWxra2lyaGFheGJ6Y2tvZXFsIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTc1MzY3MjAsImV4cCI6MjExMzExMjcyMH0.0omk3aAXPmumvjBhp8COuWUcsGlk-bxagw9giD2WeAE"
    const val VERSION = "1.0.1"
    const val VERSION_CODE = 2
}

object Net {
    private fun open(path: String, method: String): HttpURLConnection {
        val c = URL(Cfg.URL + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000
        c.readTimeout = 25000
        c.setRequestProperty("apikey", Cfg.ANON)
        c.setRequestProperty("Authorization", "Bearer " + Cfg.ANON)
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Prefer", "return=representation")
        return c
    }

    private fun read(c: HttpURLConnection): String {
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else (c.errorStream ?: c.inputStream)
        val body = stream?.let { s ->
            BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { r -> r.readText() }
        } ?: ""
        if (code !in 200..299) throw RuntimeException("HTTP $code: " + body.take(300))
        return body
    }

    fun get(path: String): String {
        val c = open(path, "GET")
        try { return read(c) } finally { c.disconnect() }
    }

    fun post(path: String, body: String): String {
        val c = open(path, "POST")
        c.doOutput = true
        try {
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            return read(c)
        } finally { c.disconnect() }
    }

    fun patch(path: String, body: String): String {
        val c = open(path, "PATCH")
        c.doOutput = true
        try {
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            return read(c)
        } finally { c.disconnect() }
    }

    fun delete(path: String): String {
        val c = open(path, "DELETE")
        try { return read(c) } finally { c.disconnect() }
    }

    fun rpc(name: String, args: JSONObject): String = post("/rest/v1/rpc/$name", args.toString())

    /** An RPC called with the user's own access token instead of the anon key. */
    fun rpcWith(name: String, args: JSONObject, bearer: String): String {
        val c = URL(Cfg.URL + "/rest/v1/rpc/$name").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000
        c.readTimeout = 25000
        c.doOutput = true
        c.setRequestProperty("apikey", Cfg.ANON)
        c.setRequestProperty("Authorization", "Bearer " + bearer)
        c.setRequestProperty("Content-Type", "application/json")
        try {
            c.outputStream.use { it.write(args.toString().toByteArray(Charsets.UTF_8)) }
            return read(c)
        } finally { c.disconnect() }
    }

    /** Auth (GoTrue) endpoint: /auth/v1/... with the project's anon key. */
    fun authPost(path: String, body: JSONObject, bearer: String?): String {
        val c = URL(Cfg.URL + path).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000
        c.readTimeout = 25000
        c.doOutput = true
        c.setRequestProperty("apikey", Cfg.ANON)
        c.setRequestProperty("Authorization", "Bearer " + (bearer ?: Cfg.ANON))
        c.setRequestProperty("Content-Type", "application/json")
        try {
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            return read(c)
        } finally { c.disconnect() }
    }

    fun restGet(path: String, bearer: String): String {
        val c = URL(Cfg.URL + path).openConnection() as HttpURLConnection
        c.requestMethod = "GET"
        c.connectTimeout = 15000
        c.readTimeout = 25000
        c.setRequestProperty("apikey", Cfg.ANON)
        c.setRequestProperty("Authorization", "Bearer " + bearer)
        try { return read(c) } finally { c.disconnect() }
    }

    fun restPost(path: String, rows: JSONArray, bearer: String): String {
        val c = URL(Cfg.URL + path).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000
        c.readTimeout = 25000
        c.doOutput = true
        c.setRequestProperty("apikey", Cfg.ANON)
        c.setRequestProperty("Authorization", "Bearer " + bearer)
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Prefer", "return=representation")
        try {
            c.outputStream.use { it.write(rows.toString().toByteArray(Charsets.UTF_8)) }
            return read(c)
        } finally { c.disconnect() }
    }

    fun upload(path: String, bytes: ByteArray, mime: String): String {
        val c = URL(Cfg.URL + "/storage/v1/object/" + path).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 20000
        c.readTimeout = 180000
        c.doOutput = true
        c.setRequestProperty("apikey", Cfg.ANON)
        c.setRequestProperty("Authorization", "Bearer " + Cfg.ANON)
        c.setRequestProperty("Content-Type", mime)
        c.setRequestProperty("x-upsert", "true")
        try {
            c.outputStream.use { it.write(bytes) }
            return read(c)
        } finally { c.disconnect() }
    }
}

data class App(
    val id: String,
    val name: String,
    val pkg: String,
    val developer: String,
    val category: String,
    val description: String,
    val iconUrl: String,
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
    val apkSize: Long,
    val minAndroid: String,
    val changelog: String,
    val rating: Double,
    val downloads: Int,
    val published: Boolean,
    val featured: Boolean,
    val screenshots: List<String>,
    val createdAt: String,
    val updatedAt: String
) {
    val letter: String get() = if (name.isBlank()) "؟" else name.trim().substring(0, 1)
    val ratingText: String get() = ar(String.format("%.1f", rating))

    companion object {
        fun from(j: JSONObject): App = App(
            id = j.optString("id"),
            name = j.optString("name"),
            pkg = j.optString("package_name"),
            developer = j.optString("developer", "MAS STUDIO"),
            category = j.optString("category", "أدوات"),
            description = j.optString("description"),
            iconUrl = j.optString("icon_url"),
            versionName = j.optString("version_name", "1.0"),
            versionCode = j.optInt("version_code", 1),
            apkUrl = j.optString("apk_url"),
            apkSize = j.optLong("apk_size", 0L),
            minAndroid = j.optString("min_android", "أندرويد ٧ أو أحدث"),
            changelog = j.optString("changelog"),
            rating = j.optDouble("rating", 0.0),
            downloads = j.optInt("downloads", 0),
            published = j.optBoolean("published", true),
            featured = j.optBoolean("featured", false),
            screenshots = run {
                val arr = j.optJSONArray("screenshots")
                val out = ArrayList<String>()
                if (arr != null) for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) out.add(v)
                }
                out
            },
            createdAt = j.optString("created_at"),
            updatedAt = j.optString("updated_at")
        )

        fun list(raw: String): List<App> {
            val arr = JSONArray(raw)
            val out = ArrayList<App>(arr.length())
            for (i in 0 until arr.length()) out.add(from(arr.getJSONObject(i)))
            return out
        }
    }
}

data class Review(val author: String, val rating: Int, val body: String)

object Repo {
    fun catalog(): List<App> =
        App.list(Net.get("/rest/v1/apps?select=*&published=eq.true&order=featured.desc,created_at.desc"))

    fun reviews(appId: String): List<Review> {
        val arr = JSONArray(Net.get("/rest/v1/reviews?select=*&app_id=eq.$appId&order=created_at.desc&limit=8"))
        val out = ArrayList<Review>()
        for (i in 0 until arr.length()) {
            val j = arr.getJSONObject(i)
            out.add(Review(j.optString("author"), j.optInt("rating", 5), j.optString("body")))
        }
        return out
    }

    fun registerDownload(app: App, device: String) {
        val args = JSONObject()
        args.put("p_app", app.id)
        args.put("p_device", device)
        args.put("p_version", app.versionCode)
        Net.rpc("register_download", args)
    }

    fun registerDownloadById(appId: String, device: String, versionCode: Int) {
        val args = JSONObject()
        args.put("p_app", appId)
        args.put("p_device", device)
        args.put("p_version", versionCode)
        Net.rpc("register_download", args)
    }

    fun developerRequest(name: String, contact: String, idea: String): Boolean {
        val args = JSONObject()
        args.put("p_name", name)
        args.put("p_contact", contact)
        args.put("p_idea", idea)
        Net.rpc("developer_request", args)
        return true
    }

    fun adminLogin(key: String): String? {
        val args = JSONObject(); args.put("p_key", key)
        val raw = Net.rpc("admin_login", args).trim().trim('"')
        return if (raw.isBlank() || raw == "null") null else raw
    }

    fun adminBootstrap(key: String, recovery: String): String? {
        val args = JSONObject(); args.put("p_key", key); args.put("p_recovery", recovery)
        val raw = Net.rpc("admin_bootstrap", args).trim().trim('"')
        return if (raw.isBlank() || raw == "null") null else raw
    }

    fun adminResetKey(recovery: String, newKey: String): String? {
        val args = JSONObject(); args.put("p_recovery", recovery); args.put("p_new_key", newKey)
        val raw = Net.rpc("admin_reset_key", args).trim().trim('"')
        return if (raw.isBlank() || raw == "null") null else raw
    }

    fun adminChangeKey(old: String, newKey: String): String? {
        val args = JSONObject(); args.put("p_old", old); args.put("p_new", newKey)
        val raw = Net.rpc("admin_change_key", args).trim().trim('"')
        return if (raw.isBlank() || raw == "null") null else raw
    }

    fun adminHasKey(): Boolean {
        val raw = Net.rpc("admin_has_key", JSONObject()).trim()
        return raw == "true"
    }

    fun adminApps(token: String): List<App> {
        val args = JSONObject(); args.put("p_token", token)
        return App.list(Net.rpc("admin_apps", args))
    }

    fun adminStats(token: String): JSONObject {
        val args = JSONObject(); args.put("p_token", token)
        return JSONObject(Net.rpc("admin_stats", args))
    }

    fun adminSave(token: String, app: JSONObject): String {
        val args = JSONObject(); args.put("p_token", token); args.put("p_app", app)
        return Net.rpc("admin_save_app", args)
    }

    fun adminDelete(token: String, id: String) {
        val args = JSONObject(); args.put("p_token", token); args.put("p_app", id)
        Net.rpc("admin_delete_app", args)
    }

    fun uploadBytes(path: String, bytes: ByteArray, mime: String): String {
        Net.upload(path, bytes, mime)
        return Cfg.URL + "/storage/v1/object/public/" + path
    }

    fun adminDevs(token: String): JSONArray {
        val args = JSONObject(); args.put("p_token", token)
        return JSONArray(Net.rpc("admin_dev_requests", args))
    }

    fun adminDownloads(token: String, id: String): JSONArray {
        val args = JSONObject(); args.put("p_token", token); args.put("p_app", id)
        return JSONArray(Net.rpc("admin_downloads", args))
    }
}
