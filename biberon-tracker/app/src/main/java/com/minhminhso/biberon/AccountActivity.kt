package com.minhminhso.biberon

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.data.CsvHelper
import com.minhminhso.biberon.data.ExcelParser
import com.minhminhso.biberon.databinding.ActivityAccountBinding
import com.minhminhso.biberon.sync.LiveSync
import com.minhminhso.biberon.sync.SyncManager
import com.minhminhso.biberon.ui.ImportPreviewActivity
import com.minhminhso.biberon.ui.ImportPreviewHolder
import com.minhminhso.biberon.ui.PreviewRow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File

class AccountActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAccountBinding
    private lateinit var syncManager: SyncManager

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { importFrom(it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAccountBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }
        syncManager = SyncManager(AppDatabase.get(this).feedDao(), this)

        binding.btnShareCsv.setOnClickListener { shareCsv() }
        binding.btnImportCsv.setOnClickListener { importLauncher.launch(arrayOf("*/*")) }
        binding.btnLogin.setOnClickListener { signUpOrIn(create = false) }
        binding.btnSignup.setOnClickListener { signUpOrIn(create = true) }
        binding.btnCreateFamily.setOnClickListener { lifecycleScope.launch { createFamily() } }
        binding.btnJoinFamily.setOnClickListener { lifecycleScope.launch { joinFamily() } }
        binding.btnLeaveFamily.setOnClickListener { lifecycleScope.launch { leaveFamily() } }
        binding.btnSignout.setOnClickListener { signOut() }
    }

    private fun shareCsv() {
        lifecycleScope.launch {
            try {
                val feeds = AppDatabase.get(this@AccountActivity).feedDao().all()
                    .sortedBy { it.timestamp }
                val csv = CsvHelper.toCsv(feeds)
                val dir = File(cacheDir, "exports").apply { mkdirs() }
                val file = File(dir, "biberons-export.csv")
                file.writeText(csv)
                val uri = FileProvider.getUriForFile(
                    this@AccountActivity,
                    "$packageName.fileprovider",
                    file
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, getString(R.string.share_email_subject))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(
                    Intent.createChooser(intent, getString(R.string.share_chooser_title))
                )
            } catch (e: Exception) {
                Toast.makeText(this@AccountActivity, R.string.export_error, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun importFrom(uri: Uri) {
        lifecycleScope.launch {
            val parsed: List<CsvHelper.ParsedFeed>? = try {
                ExcelParser.parse(this@AccountActivity, uri)
            } catch (e: Exception) {
                Toast.makeText(
                    this@AccountActivity,
                    getString(R.string.import_error, e.message ?: "?"),
                    Toast.LENGTH_LONG
                ).show()
                null
            }
            if (parsed == null) return@launch
            if (parsed.isEmpty()) {
                Toast.makeText(this@AccountActivity, R.string.import_empty, Toast.LENGTH_LONG).show()
                return@launch
            }
            ImportPreviewHolder.rows = parsed.map { PreviewRow(it) }
            startActivity(Intent(this@AccountActivity, ImportPreviewActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val configured = SyncManager.isConfigured()
        binding.textSetup.visibility = if (configured) View.GONE else View.VISIBLE

        if (!configured) {
            binding.layoutLogin.visibility = View.GONE
            binding.layoutAccount.visibility = View.GONE
            renderFamily(LiveSync.code(this))
            return
        }

        val user = SyncManager.currentUser()
        if (user == null) {
            binding.layoutLogin.visibility = View.VISIBLE
            binding.layoutAccount.visibility = View.GONE
            renderFamily("")
        } else {
            binding.layoutLogin.visibility = View.GONE
            binding.layoutAccount.visibility = View.VISIBLE
            binding.textEmail.text = user.email ?: ""
            renderFamily(syncManager.cachedFamily())
        }
    }

    private fun renderFamily(code: String?) {
        if (code.isNullOrBlank()) {
            binding.layoutFamilyNone.visibility = View.VISIBLE
            binding.layoutFamilyJoined.visibility = View.GONE
        } else {
            binding.layoutFamilyNone.visibility = View.GONE
            binding.layoutFamilyJoined.visibility = View.VISIBLE
            binding.textFamilyCode.text = code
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
        if (!SyncManager.isConfigured()) {
            val code = LiveSync.createFamily(this)
            Toast.makeText(this, getString(R.string.family_created, code), Toast.LENGTH_LONG).show()
            render()
            return
        }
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
        if (!SyncManager.isConfigured()) {
            LiveSync.joinFamily(this, code)
            Toast.makeText(this, R.string.family_joined, Toast.LENGTH_SHORT).show()
            render()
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
        if (!SyncManager.isConfigured()) {
            LiveSync.leaveFamily(this)
            Toast.makeText(this, R.string.family_left, Toast.LENGTH_SHORT).show()
            render()
            return
        }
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
