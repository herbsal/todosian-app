package com.isotjs.todosian.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import com.isotjs.todosian.utils.Me
import com.isotjs.todosian.utils.People
import com.isotjs.todosian.utils.TagDefinitions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Who uses this device and what follows from it. Stays on the device on purpose: everyone who
 * shares a vault is someone else.
 */
class PeopleSettings private constructor(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _version = MutableStateFlow(0)

    /** Changes whenever one of these settings changes. */
    val version: StateFlow<Int> = _version.asStateFlow()

    /** The person using this device, for every vault that knows them. */
    var me: Me?
        get() = Me.decode(prefs.getString(KEY_ME, null))
        set(value) = change {
            if (value == null) remove(KEY_ME) else putString(KEY_ME, value.encode())
            // A choice for all vaults: what was set for single ones is over.
            prefs.all.keys.filter { it.startsWith(KEY_ME_IN) }.forEach { remove(it) }
        }

    fun meIn(folder: Uri): Me? = Me.decode(prefs.getString(KEY_ME_IN + folder, null)) ?: me

    /** Another name for the person of this device, only in the vault [folder]. */
    fun setMeIn(folder: Uri, me: Me) = change { putString(KEY_ME_IN + folder, me.encode()) }

    /** "wer ich" becomes this person's tag. */
    var recognizeMe: Boolean by flag("recognize_me", true)

    /** The button "I'll take it" in the notification of new tasks. */
    var claimInAlerts: Boolean by flag("claim_in_alerts", true)

    /** Notifies when someone else takes a task, instead of only updating what is shown. */
    var tellWhenTaken: Boolean by flag("tell_when_taken", false)

    /** The home screen no longer asks who uses this device. */
    var askedWho: Boolean by flag("asked_who", false)

    /** New tasks of this vault that name no one get this person's tag. */
    fun assignsMe(folder: Uri): Boolean = prefs.getBoolean(KEY_ASSIGN + folder, false)

    fun setAssignsMe(folder: Uri, on: Boolean) = change { putBoolean(KEY_ASSIGN + folder, on) }

    /** [definitions] of the vault [folder], knowing who uses this device there. */
    fun apply(folder: Uri, definitions: TagDefinitions): TagDefinitions =
        People.withMe(definitions, meIn(folder), recognizeMe)

    /** Drops what is stored for a vault that is removed. */
    fun forget(folder: Uri) = change { listOf(KEY_ME_IN, KEY_ASSIGN).forEach { remove(it + folder) } }

    private fun change(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit(action = block)
        _version.value++
    }

    private fun flag(key: String, default: Boolean) = object : kotlin.properties.ReadWriteProperty<PeopleSettings, Boolean> {
        override fun getValue(thisRef: PeopleSettings, property: kotlin.reflect.KProperty<*>) = prefs.getBoolean(key, default)

        override fun setValue(thisRef: PeopleSettings, property: kotlin.reflect.KProperty<*>, value: Boolean) = change { putBoolean(key, value) }
    }

    companion object {
        private const val PREFS_NAME = "people_settings"
        private const val KEY_ME = "me"
        private const val KEY_ME_IN = "me|"
        private const val KEY_ASSIGN = "assign|"

        @Volatile private var instance: PeopleSettings? = null

        fun get(context: Context): PeopleSettings =
            instance ?: synchronized(this) { instance ?: PeopleSettings(context).also { instance = it } }
    }
}
