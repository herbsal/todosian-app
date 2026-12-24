package com.isotjs.todosian.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.folderNameOf

/** Opens notes and searches in the Obsidian app through its `obsidian://` links. */
object ObsidianLinks {
    /** The note at [anchor] (see [ObsidianMarkdown.anchorOf]); [relPath] then has no ".md" at its end. */
    fun openNoteAtUri(vault: String, relPath: String, anchor: String): Uri = openNoteUri(vault, "$relPath#$anchor")

    fun openNoteUri(vault: String, relPath: String): Uri =
        Uri.Builder().scheme("obsidian").authority("open")
            .appendQueryParameter("vault", vault)
            .appendQueryParameter("file", relPath)
            .build()

    fun searchUri(vault: String, query: String): Uri =
        Uri.Builder().scheme("obsidian").authority("search")
            .appendQueryParameter("vault", vault)
            .appendQueryParameter("query", query)
            .build()

    /** The vault name Obsidian knows [folder] by: the one set for the vault, else the folder's own name. */
    fun vaultName(context: Context, folder: Uri): String =
        VaultSettings.get(context).obsidianName(folder)
            ?: runCatching { androidx.documentfile.provider.DocumentFile.fromTreeUri(context, folder)?.name }.getOrNull()
            ?: folderNameOf(folder)

    /** False when Obsidian is not installed. */
    fun launch(context: Context, uri: Uri): Boolean = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
