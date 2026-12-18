package carlife.example

import android.app.Application
import android.util.Log
import carlife.phone.security.HuAuth
import java.util.Base64

/** Installs the head-unit authentication key once, before any session starts. */
class ExampleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val key = String(Base64.getDecoder().decode(BuildConfig.HU_AUTH_KEY_BASE64))
        if (key.isBlank()) {
            Log.i(TAG, "no authentication key in this build: RSA challenges stay unanswered, CarLife 2.0 works")
            return
        }
        HuAuth.configure(HuAuth.parsePrivateKey(key))
        Log.i(TAG, "authentication key installed")
    }

    companion object { const val TAG = "CarLifeExample" }
}
