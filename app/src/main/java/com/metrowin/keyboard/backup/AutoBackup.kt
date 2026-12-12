package com.metrowin.keyboard.backup

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.metrowin.keyboard.KeyboardApp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The automatic backup: every day or week, while the phone charges, one file with everything goes into the folder the user chose (the
 * five newest are kept). Only a folder the user picked with the system's own chooser is ever written to.
 */
object AutoBackup {
    private const val JOB_ID = 4413
    private const val PREFIX = "zwielicht-keyboard-auto-"
    private const val LEGACY_PREFIX = "metrowin-keyboard-auto-"
    private const val KEEP = 5

    fun sync(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java) ?: return
        val p = KeyboardApp.of(c).prefs
        if (p.backupAuto == "off" || p.backupFolder.isEmpty()) { js.cancel(JOB_ID); return }
        val period = if (p.backupAuto == "daily") 24L * 3_600_000 else 7L * 24 * 3_600_000
        if (js.getPendingJob(JOB_ID)?.intervalMillis == period) return
        js.schedule(JobInfo.Builder(JOB_ID, ComponentName(c, BackupJob::class.java)).setRequiresCharging(true).setPeriodic(period).setPersisted(true).build())
    }

    /** Writes one backup into the chosen folder. Returns whether it worked. */
    fun run(c: Context): Boolean {
        val folder = KeyboardApp.of(c).prefs.backupFolder
        if (folder.isEmpty()) return false
        val tree = Uri.parse(folder)
        val resolver = c.contentResolver
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(tree)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
            val name = PREFIX + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".zip"
            val file = DocumentsContract.createDocument(resolver, parent, "application/zip", name) ?: return false
            resolver.openOutputStream(file)!!.use { Backup.write(c, it) }
            prune(c, tree, docId)
            true
        }.getOrDefault(false)
    }

    private fun prune(c: Context, tree: Uri, docId: String) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val mine = ArrayList<Pair<String, Long>>()
        c.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { cur ->
            while (cur.moveToNext()) if (cur.getString(1).startsWith(PREFIX) || cur.getString(1).startsWith(LEGACY_PREFIX)) mine += cur.getString(0) to cur.getLong(2)
        }
        mine.sortedByDescending { it.second }.drop(KEEP).forEach { runCatching { DocumentsContract.deleteDocument(c.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, it.first)) } }
    }
}

class BackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread { runCatching { AutoBackup.run(applicationContext) }; jobFinished(params, false) }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
