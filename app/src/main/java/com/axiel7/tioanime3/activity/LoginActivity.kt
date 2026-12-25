package com.axiel7.tioanime3.activity

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.api.RetrofitFactory
import com.axiel7.tioanime3.api.TioAnimeApiService
import com.axiel7.tioanime3.model.AuthResponse
import com.axiel7.tioanime3.model.UserData
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import okhttp3.ResponseBody
import com.axiel7.tioanime3.utils.HolidayAnimation
import com.axiel7.tioanime3.utils.SharedPrefsHelpers
import com.google.android.material.textfield.TextInputEditText
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit

class LoginActivity : AppCompatActivity() {

    private var retrofit: Retrofit? = null
    private lateinit var sharedPref: SharedPrefsHelpers
    private var email = ""
    private var password = ""
    private lateinit var loginButton: Button

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN

        sharedPref = SharedPrefsHelpers.get(this)
        if (intent.extras != null) {
            sharedPref.saveBoolean("isUserLogged", intent.getBooleanExtra("isUserLogged", false))
        }

        val usernameInput = findViewById<TextInputEditText>(R.id.username_input)
        val passwordInput = findViewById<TextInputEditText>(R.id.password_input)

        loginButton = findViewById(R.id.login_button)
        loginButton.setOnClickListener {
            // Keyboards/autofill often append a space to the email; the API then answers 400.
            email = usernameInput.text.toString().trim()
            password = passwordInput.text.toString()
            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, R.string.invalid_email_passwd, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (retrofit == null) {
                retrofit = RetrofitFactory.build("${Constants.API_URL}auth/")
            }
            loginButton.isEnabled = false
            retrofit?.create(TioAnimeApiService::class.java)
                ?.signIn(email, password)
                ?.enqueue(authCallback)
        }
        findViewById<Button>(R.id.reset_password_button).setOnClickListener {
            Toast.makeText(this, R.string.change_password_toast, Toast.LENGTH_LONG).show()
        }
        findViewById<Button>(R.id.signup_button).setOnClickListener {
            Toast.makeText(this, R.string.register_text, Toast.LENGTH_LONG).show()
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tioanime.com")))
        }
    }

    /**
     * The body is read raw: the API sometimes wraps/pads its JSON (as with the list endpoints),
     * which made Gson fail and the login end in a generic error.
     */
    private val authCallback = object : Callback<ResponseBody> {
        override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
            loginButton.isEnabled = true
            val code = response.code()
            val text = (response.body() ?: response.errorBody())?.string().orEmpty()
            val json = parseJson(text)
            val auth = json?.let { runCatching { Gson().fromJson(it, AuthResponse::class.java) }.getOrNull() }
            val user = auth?.data
            if (response.isSuccessful && user != null && user.id != 0) {
                saveSession(user)
                return
            }
            val apiMessage = json?.getAsJsonObject("errors")?.get("title")?.takeIf { it.isJsonPrimitive }?.asString
                ?: auth?.meta?.title
            val msg = when {
                code == 400 || code == 401 -> apiMessage ?: getString(R.string.invalid_email_passwd)
                apiMessage != null -> apiMessage
                response.isSuccessful -> getString(R.string.login_unexpected_response)
                else -> "${getString(R.string.server_error)} ($code)"
            }
            Log.d("auth", "code=$code parsed=${json != null}")
            Toast.makeText(this@LoginActivity, msg, Toast.LENGTH_LONG).show()
        }

        override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
            loginButton.isEnabled = true
            Log.e("auth", t.toString())
            Toast.makeText(
                this@LoginActivity,
                "${getString(R.string.server_error)} (${t.javaClass.simpleName})",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    /** First JSON object in the text (tolerates leading notices/BOM), or null. */
    private fun parseJson(text: String): JsonObject? {
        val start = text.indexOf('{')
        if (start < 0) return null
        return runCatching {
            val reader = JsonReader(java.io.StringReader(text.substring(start))).apply { isLenient = true }
            JsonParser.parseReader(reader).asJsonObject
        }.getOrNull()
    }

    private fun saveSession(data: UserData) {
        sharedPref.saveBoolean("isUserLogged", true)
        sharedPref.saveInt("userId", data.id)
        sharedPref.saveString("userEmail", email)
        sharedPref.saveString("userPassword", password)
        sharedPref.saveString("username", data.name)
        sharedPref.saveString("rememberMe", data.remember_me)
        com.axiel7.tioanime3.utils.WatchedSync.start(this@LoginActivity)
        startActivity(Intent(this@LoginActivity, MainActivity::class.java).putExtra(HolidayAnimation.EXTRA_AFTER_LOGIN, true))
        finish()
    }
}
