package com.example.animals_vet_app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!AccountData.requireSession(this)) return
        setContentView(R.layout.activity_main)
        findViewById<View>(R.id.root).applySystemBarsPadding()

        findViewById<Button>(R.id.viewAnimalsButton).setOnClickListener {
            startActivity(Intent(this, AnimalListActivity::class.java))
        }

        findViewById<Button>(R.id.addAnimalButton).setOnClickListener {
            startActivity(Intent(this, AnimalEditActivity::class.java))
        }

        findViewById<Button>(R.id.viewVetsButton).setOnClickListener {
            startActivity(Intent(this, Vets::class.java))
        }
        findViewById<TextView>(R.id.accountName).text = getString(
            R.string.signed_in_as,
            FirebaseAuth.getInstance().currentUser?.displayName
                ?: FirebaseAuth.getInstance().currentUser?.email.orEmpty()
        )
        findViewById<Button>(R.id.syncButton).setOnClickListener {
            if (AccountData.needsCloudRefresh()) {
                AccountData.close()
                startActivity(Intent(this, AuthActivity::class.java))
                finish()
            } else {
                AccountData.sync()
            }
        }
        findViewById<Button>(R.id.signOutButton).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(R.string.sign_out)
                .setMessage(R.string.sign_out_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.sign_out) { _, _ ->
                    AccountData.close()
                    FirebaseAuth.getInstance().signOut()
                    startActivity(Intent(this, AuthActivity::class.java))
                    finish()
                }.show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        AccountData.setStatusListener { findViewById<TextView>(R.id.syncStatus).text = it }
        AccountData.sync()
    }

    override fun onPause() {
        AccountData.setStatusListener(null)
        super.onPause()
    }
}
