package com.minhminhso.biberon

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.databinding.ActivityAccountBinding
import com.minhminhso.biberon.sync.SyncManager
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class AccountActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAccountBinding
    private lateinit var syncManager: SyncManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAccountBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }
        syncManager = SyncManager(AppDatabase.get(this).feedDao(), this)

        binding.btnLogin.setOnClickListener { signUpOrIn(create = false) }
        binding.btnSignup.setOnClickListener { signUpOrIn(create = true) }
        binding.btnCreateFamily.setOnClickListener { lifecycleScope.launch { createFamily() } }
        binding.btnJoinFamily.setOnClickListener { lifecycleScope.launch { joinFamily() } }
        binding.btnLeaveFamily.setOnClickListener { lifecycleScope.launch { leaveFamily() } }
        binding.btnSignout.setOnClickListener { signOut() }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        if (!SyncManager.isConfigured()) {
            binding.textSetup.visibility = View.VISIBLE
            binding.layoutLogin.visibility = View.GONE
            binding.layoutAccount.visibility = View.GONE
            return
        }
        binding.textSetup.visibility = View.GONE
        val user = SyncManager.currentUser()
        if (user == null) {
            binding.layoutLogin.visibility = View.VISIBLE
            binding.layoutAccount.visibility = View.GONE
        } else {
            binding.layoutLogin.visibility = View.GONE
            binding.layoutAccount.visibility = View.VISIBLE
            binding.textEmail.text = user.email ?: ""
            val family = syncManager.cachedFamily()
            if (family == null) {
                binding.layoutFamilyNone.visibility = View.VISIBLE
                binding.layoutFamilyJoined.visibility = View.GONE
            } else {
                binding.layoutFamilyNone.visibility = View.GONE
                binding.layoutFamilyJoined.visibility = View.VISIBLE
                binding.textFamilyCode.text = family
            }
        }
    }

    private fun signUpOrIn(create: Boolean) {
        val email = binding.editEmail.text?.toString()?.trim().orEmpty()
        val password = binding.editPassword.text?.toString().orEmpty()
        if (email.isEmpty() || password.length < 6) {
            Toast.makeText(this, R.string.account_invalid_input, Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            try {
                if (create) {
                    FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password).await()
                } else {
                    FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password).await()
                }
                render()
            } catch (e: Exception) {
                Toast.makeText(
                    this@AccountActivity,
                    getString(R.string.account_auth_error, e.message ?: ""),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private suspend fun createFamily() {
        try {
            val code = syncManager.createFamily()
            Toast.makeText(this, getString(R.string.family_created, code), Toast.LENGTH_LONG).show()
            render()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.sync_error, Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun joinFamily() {
        val code = binding.editJoinCode.text?.toString()?.trim().orEmpty()
        if (code.isEmpty()) {
            Toast.makeText(this, R.string.account_invalid_input, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            syncManager.joinFamily(code)
            Toast.makeText(this, R.string.family_joined, Toast.LENGTH_SHORT).show()
            render()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.family_not_found, Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun leaveFamily() {
        try {
            syncManager.leaveFamily()
            render()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.sync_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun signOut() {
        FirebaseAuth.getInstance().signOut()
        syncManager.clearCache()
        render()
    }
}
