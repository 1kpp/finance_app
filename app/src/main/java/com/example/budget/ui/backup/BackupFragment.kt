package com.example.budget.ui.backup

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.budget.BudgetApplication
import com.example.budget.R
import com.example.budget.data.backup.FinanceDatabaseBackup
import com.example.budget.databinding.FragmentBackupBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

class BackupFragment : Fragment() {

    private var _binding: FragmentBackupBinding? = null
    private val binding get() = _binding!!

    /** Временная копия после выбора файла; удалить при отмене или после импорта. */
    private var stagedImportFile: File? = null

    private val createBackupFile = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val app = requireActivity().application as BudgetApplication
        binding.buttonExport.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                FinanceDatabaseBackup.exportToUri(requireActivity(), app.database, uri)
                Snackbar.make(binding.root, R.string.backup_export_ok, Snackbar.LENGTH_LONG).show()
            } catch (e: Exception) {
                Snackbar.make(
                    binding.root,
                    e.message ?: getString(R.string.backup_error_generic),
                    Snackbar.LENGTH_LONG
                ).show()
            } finally {
                binding.buttonExport.isEnabled = true
            }
        }
    }

    private val openBackupFile = registerForActivityResult(
        OpenSqliteBackupContract()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        binding.buttonImport.isEnabled = false
        val bytes: ByteArray? = try {
            try {
                requireActivity().contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            FinanceDatabaseBackup.readAllBytesFromUri(requireActivity().contentResolver, uri)
        } catch (e: Exception) {
            Snackbar.make(
                binding.root,
                e.message ?: getString(R.string.backup_error_generic),
                Snackbar.LENGTH_LONG
            ).show()
            binding.buttonImport.isEnabled = true
            return@registerForActivityResult
        }
        val n = bytes?.size ?: 0
        if (bytes == null || n < 16) {
            Snackbar.make(
                binding.root,
                getString(R.string.backup_import_copy_failed, n.toString()),
                Snackbar.LENGTH_LONG
            ).show()
            binding.buttonImport.isEnabled = true
            return@registerForActivityResult
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                stagedImportFile?.delete()
                stagedImportFile = FinanceDatabaseBackup.stageImportFromBytes(
                    requireContext().applicationContext,
                    bytes
                )
                showImportConfirmDialog()
            } catch (e: Exception) {
                Snackbar.make(
                    binding.root,
                    e.message ?: getString(R.string.backup_error_generic),
                    Snackbar.LENGTH_LONG
                ).show()
            } finally {
                binding.buttonImport.isEnabled = true
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBackupBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.buttonExport.setOnClickListener {
            val name = "finance_backup_" + SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date()) + ".db"
            createBackupFile.launch(name)
        }
        binding.buttonImport.setOnClickListener {
            openBackupFile.launch(arrayOf("application/octet-stream", "application/x-sqlite3", "*/*"))
        }
    }

    private fun showImportConfirmDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.backup_import_confirm_title)
            .setMessage(R.string.backup_import_confirm_message)
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                stagedImportFile?.delete()
                stagedImportFile = null
            }
            .setPositiveButton(R.string.backup_import_confirm_button) { _, _ ->
                runCommitImport()
            }
            .show()
    }

    private fun runCommitImport() {
        val staged = stagedImportFile ?: return
        stagedImportFile = null
        val app = requireActivity().application as BudgetApplication
        val appCtx = requireContext().applicationContext
        binding.buttonImport.isEnabled = false
        binding.buttonExport.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                FinanceDatabaseBackup.commitStagedImport(appCtx, app, staged)
                val ctx = requireContext()
                val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                if (intent != null) {
                    ctx.startActivity(intent)
                } else {
                    requireActivity().recreate()
                }
            } catch (e: Exception) {
                Snackbar.make(
                    binding.root,
                    e.message ?: getString(R.string.backup_error_generic),
                    Snackbar.LENGTH_LONG
                ).show()
                binding.buttonImport.isEnabled = true
                binding.buttonExport.isEnabled = true
            }
        }
    }

    override fun onDestroyView() {
        stagedImportFile?.delete()
        stagedImportFile = null
        super.onDestroyView()
        _binding = null
    }
}
