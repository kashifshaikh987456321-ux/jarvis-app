package com.kashif.jarvis

import android.app.AlertDialog
import android.widget.Toast

class SkillsActivity : Page() {
    override val heading = "Skills"
    override fun build() {
        note("Skills you taught (\"learn this...\") and skills Jarvis learned by itself are listed here.")
        btn("Learned skills") { show("Skills", Memory.dumpSkills()) }
        btn("Skill diary (when it learned what)") { show("Skill diary", Memory.dumpDiary()) }
        btn("Delete all skills") {
            AlertDialog.Builder(this).setTitle("Are you sure?").setMessage("All learned skills will be removed (memory stays).")
                .setPositiveButton("Yes") { _, _ ->
                    val a = Memory.skills()
                    for (i in 0 until a.length()) Memory.deleteSkill(a.getJSONObject(i).optString("name"))
                    Toast.makeText(this, "Removed", Toast.LENGTH_SHORT).show()
                }.setNegativeButton("No", null).show()
        }
    }
}
