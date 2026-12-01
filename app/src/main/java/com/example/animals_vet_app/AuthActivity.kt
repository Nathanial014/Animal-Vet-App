package com.example.animals_vet_app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest

class AuthActivity : AppCompatActivity() {
    private lateinit var email: EditText
    private lateinit var password: EditText
    private lateinit var username: EditText
    private lateinit var message: TextView
    private lateinit var signIn: Button
    private lateinit var signUp: Button
    private var auth: FirebaseAuth? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_auth)
        findViewById<View>(R.id.root).applySystemBarsPadding()
        email = findViewById(R.id.emailInput)
        password = findViewById(R.id.passwordInput)
        username = findViewById(R.id.usernameInput)
        message = findViewById(R.id.authMessage)
        signIn = findViewById(R.id.signInButton)
        signUp = findViewById(R.id.signUpButton)
        signIn.setOnClickListener { authenticate(false) }
        signUp.setOnClickListener { authenticate(true) }
        if (FirebaseApp.getApps(this).isEmpty()) {
            message.setText(R.string.firebase_setup_required)
            signIn.isEnabled = false
            signUp.isEnabled = false
            return
        }
        auth = FirebaseAuth.getInstance()
        if (auth?.currentUser != null) openAccount()
    }

    private fun authenticate(register: Boolean) {
        val emailValue = email.text.toString().trim()
        val passwordValue = password.text.toString()
        val usernameValue = username.text.toString().trim()
        if (emailValue.isEmpty()) {
            email.error = getString(R.string.email_required)
            return
        }
        if (passwordValue.isEmpty()) {
            password.error = getString(R.string.password_required)
            return
        }
        if (register && usernameValue.isEmpty()) {
            username.error = getString(R.string.username_required)
            return
        }
        val firebaseAuth = auth ?: return
        busy(true)
        val task = if (register) firebaseAuth.createUserWithEmailAndPassword(emailValue, passwordValue)
            else firebaseAuth.signInWithEmailAndPassword(emailValue, passwordValue)
        task.addOnSuccessListener { result ->
            if (register) {
                val user = result.user
                if (user == null) {
                    busy(false)
                    message.setText(R.string.auth_failed)
                } else {
                    user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(usernameValue).build())
                        .addOnCompleteListener { profileTask ->
                            if (!profileTask.isSuccessful) {
                                firebaseAuth.signOut()
                                busy(false)
                                message.setText(R.string.profile_failed)
                            } else {
                                openAccount()
                            }
                        }
                }
            } else openAccount()
        }.addOnFailureListener {
            busy(false)
            message.text = getString(R.string.auth_error, it.localizedMessage ?: getString(R.string.auth_failed))
        }
    }

    private fun openAccount() {
        val user = auth?.currentUser ?: return
        busy(true)
        message.setText(R.string.loading_account)
        AccountData.open(this, user.uid) { error ->
            if (isFinishing || isDestroyed) return@open
            busy(false)
            if (error == null) {
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            } else {
                message.text = error
                signIn.text = getString(R.string.retry)
                signIn.setOnClickListener { openAccount() }
                signUp.text = getString(R.string.sign_out)
                signUp.setOnClickListener {
                    AccountData.close()
                    auth?.signOut()
                    recreate()
                }
            }
        }
    }

    private fun busy(value: Boolean) {
        signIn.isEnabled = !value
        signUp.isEnabled = !value
    }
}
