package com.kashif.jarvis

import android.app.AlertDialog
import android.widget.Toast

class MemoryActivity : Page() {
    override val heading = "Memory"
    override fun build() {
        note(if (Memory.backupAllowed()) "Backup ON: memory is also saved in Documents/JarvisMemory and survives an uninstall."
             else "Backup OFF: memory will be lost if you uninstall. Use the button below to allow All files access.")
        btn("Turn on memory backup (All files access)") {
            try { startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, android.net.Uri.parse("package:$packageName"))) }
            catch (e: Exception) { startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
        title("What Jarvis remembers")
        btn("Facts about me") { show("Remembered facts", Memory.dumpFacts()) }
        btn("Recent conversations (last 30)") { show("Recent conversations", Memory.dumpRecent()) }
        title("Danger zone")
        btn("Clear all memory") {
            AlertDialog.Builder(this).setTitle("Are you sure?").setMessage("All memory, conversations and skills will be deleted (including the backup).")
                .setPositiveButton("Yes, clear") { _, _ -> Memory.clearAll(); Toast.makeText(this, "Cleared", Toast.LENGTH_SHORT).show() }
                .setNegativeButton("No", null).show()
        }
    }
}
