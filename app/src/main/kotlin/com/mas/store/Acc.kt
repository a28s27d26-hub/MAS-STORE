package com.mas.store

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class Profile(
    val userId: String,
    val publicId: String,
    val first: String,
    val last: String,
    val age: Int,
    val email: String
) {
    val fullName: String get() = (first + " " + last).trim()
}

/**
 * The account: Supabase auth (email + password) and one profile row per user, which carries the
 * eight-digit ID everything else uses. The email never leaves this object.
 */
object Acc {
    var profile by mutableStateOf<Profile?>(null)
    var token by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun load(c: Context) {
        val p = Store.prefs(c)
        token = p.getString("acc_token", null)
        val raw = p.getString("acc_profile", null)
        profile = raw?.let {
            runCatching {
                val o = JSONObject(it)
                Profile(
                    o.optString("user_id"), o.optString("public_id"), o.optString("first"),
                    o.optString("last"), o.optInt("age"), o.optString("email")
                )
            }.getOrNull()
        }
        if (token != null && profile != null) {
            // refresh quietly in the background; a dead session is cleared on the next auth error
            Thread { runCatching { refresh() } }.start()
        }
    }

    private fun save(c: Context) {
        Store.prefs(c).edit()
            .putString("acc_token", token)
            .putString("acc_profile", profile?.let {
                JSONObject().put("user_id", it.userId).put("public_id", it.publicId)
                    .put("first", it.first).put("last", it.last).put("age", it.age)
                    .put("email", it.email).toString()
            })
            .apply()
    }

    fun signOut(c: Context) {
        token = null; profile = null; error = null
        Store.prefs(c).edit().remove("acc_token").remove("acc_profile").apply()
    }

    /** true when the password meets the rule the screen shows. */
    fun passwordOk(pw: String): Boolean {
        if (pw.length < 8) return false
        val hasLetter = pw.any { it.isLetter() }
        val hasDigit = pw.any { it.isDigit() }
        val hasSymbol = pw.any { !it.isLetterOrDigit() }
        return hasLetter && hasDigit && hasSymbol
    }

    fun emailOk(e: String): Boolean =
        Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(e.trim())

    /** Creates the auth user; the database trigger writes the profile row with its eight-digit ID. */
    fun signUp(c: Context, first: String, last: String, age: Int, email: String, pw: String): Boolean {
        busy = true; error = null
        return try {
            val body = JSONObject().put("email", email.trim()).put("password", pw)
                .put("data", JSONObject().put("first_name", first.trim())
                    .put("last_name", last.trim()).put("age", age.toString()))
            val res = Net.authPost("/auth/v1/signup", body, null)
            val o = JSONObject(res)
            val at = o.optString("access_token")
            val uid = o.optJSONObject("user")?.optString("id") ?: ""
            if (at.isBlank() || uid.isBlank()) {
                error = authMessage(o); busy = false
                android.util.Log.e("MASACC", "signup no token: " + res.take(200))
                return false
            }
            token = at
            profile = readOrCreate(uid, first.trim(), last.trim(), age, email.trim(), at)
            save(c)
            android.util.Log.i("MASACC", "signup ok id=" + profile?.publicId)
            busy = false
            true
        } catch (e: Exception) {
            val m = e.message ?: ""
            android.util.Log.e("MASACC", "signup failed: " + m.take(200))
            if (m.contains("already registered", true) || m.contains("already been registered", true)) {
                // the address is taken: sign in with the same details instead of failing
                return signIn(c, email, pw)
            }
            error = friendly(e); busy = false; false
        }
    }

    /** The profile row the trigger wrote; created here if it is somehow missing. */
    private fun readOrCreate(
        uid: String, first: String, last: String, age: Int, email: String, at: String
    ): Profile {
        val rows = JSONArray(Net.restGet("/rest/v1/profiles?select=*&id=eq." + uid, at))
        if (rows.length() > 0) {
            val r = rows.getJSONObject(0)
            val a = r.optInt("age")
            return Profile(
                r.optString("id"), r.optString("public_id"),
                r.optString("first_name").ifBlank { first }, r.optString("last_name").ifBlank { last },
                if (a > 0) a else age, r.optString("email").ifBlank { email }
            )
        }
        val pid = Net.rpcWith("new_public_id", JSONObject(), at).trim().trim('"')
        val row = JSONObject().put("id", uid).put("public_id", pid).put("first_name", first)
            .put("last_name", last).put("age", age).put("email", email)
        Net.restPost("/rest/v1/profiles", JSONArray().put(row), at)
        return Profile(uid, pid, first, last, age, email)
    }

    fun signIn(c: Context, email: String, pw: String): Boolean {
        busy = true; error = null
        return try {
            val body = JSONObject().put("email", email.trim()).put("password", pw)
            val res = Net.authPost("/auth/v1/token?grant_type=password", body, null)
            val o = JSONObject(res)
            val at = o.optString("access_token")
            val uid = o.optJSONObject("user")?.optString("id") ?: ""
            if (at.isBlank() || uid.isBlank()) {
                error = authMessage(o); busy = false
                android.util.Log.e("MASACC", "signin no token: " + res.take(200))
                return false
            }
            token = at
            val rows = JSONArray(Net.restGet("/rest/v1/profiles?select=*&id=eq." + uid, at))
            if (rows.length() > 0) {
                val r = rows.getJSONObject(0)
                profile = Profile(
                    r.optString("id"), r.optString("public_id"), r.optString("first_name"),
                    r.optString("last_name"), r.optInt("age"), r.optString("email")
                )
            } else {
                // an account made before the profile row existed: finish it now
                val pid = Net.rpcWith("new_public_id", JSONObject(), at).trim().trim('"')
                profile = Profile(uid, pid, "", "", 0, email.trim())
            }
            save(c)
            android.util.Log.i("MASACC", "signin ok id=" + profile?.publicId)
            busy = false
            true
        } catch (e: Exception) {
            android.util.Log.e("MASACC", "signin failed: " + (e.message ?: "").take(200))
            error = friendly(e); busy = false; false
        }
    }

    fun refresh() {
        val at = token ?: return
        runCatching {
            val rows = JSONArray(Net.restGet("/rest/v1/profiles?select=*&limit=1", at))
            if (rows.length() > 0) {
                val r = rows.getJSONObject(0)
                profile = Profile(
                    r.optString("id"), r.optString("public_id"), r.optString("first_name"),
                    r.optString("last_name"), r.optInt("age"), r.optString("email")
                )
            }
        }
    }

    private fun authMessage(o: JSONObject): String =
        o.optString("msg").ifBlank { o.optString("error_description") }
            .ifBlank { o.optString("message") }.ifBlank { "تعذر إنشاء الحساب" }

    private fun friendly(e: Exception): String {
        val m = e.message ?: ""
        return when {
            m.contains("already registered", true) || m.contains("User already", true) -> "البريد ده متسجل قبل كده — سجّل الدخول"
            m.contains("Invalid login", true) || m.contains("invalid_grant", true) -> "البريد أو الباسوورد غلط"
            m.contains("Password", true) && m.contains("weak", true) -> t("pass_weak")
            m.contains("HTTP", true) -> "مشكلة في الاتصال — " + m.take(90)
            else -> m.take(120).ifBlank { "حصل خطأ — جرب تاني" }
        }
    }
}
