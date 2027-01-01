package de.oejendorferdamm.dammbrowser

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri

class DammTableAttrappe : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = MatrixCursor(arrayOf("json")).apply {
        addRow(arrayOf("""{"klasse":"2b","nextcloud":{"server":"http://localhost:8765","benutzer":"pruefung","haeuser":[{"name":"Haus 4","jahrgaenge":[1,2],"passwort":"pruefung"}]}}"""))
    }
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, v: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
