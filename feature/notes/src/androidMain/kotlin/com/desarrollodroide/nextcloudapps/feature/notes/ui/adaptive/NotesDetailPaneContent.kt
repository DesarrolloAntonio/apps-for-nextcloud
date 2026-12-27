package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import android.os.Parcel
import android.os.Parcelable

/**
 * Represents the content shown in the detail pane.
 * Must be Parcelable to work with NavigableListDetailPaneScaffold's state saving.
 */
sealed class NotesDetailPaneContent : Parcelable {

    data class NotesList(
        val category: String? = null
    ) : NotesDetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(0) // Type indicator for NotesList
            parcel.writeString(category)
        }

        override fun describeContents(): Int = 0
    }

    data class NoteDetail(
        val noteId: Int
    ) : NotesDetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(1) // Type indicator for NoteDetail
            parcel.writeInt(noteId)
        }

        override fun describeContents(): Int = 0
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<NotesDetailPaneContent> =
            object : Parcelable.Creator<NotesDetailPaneContent> {
                override fun createFromParcel(parcel: Parcel): NotesDetailPaneContent {
                    return when (parcel.readInt()) {
                        0 -> {
                            val category = parcel.readString()
                            NotesList(category)
                        }
                        1 -> {
                            val noteId = parcel.readInt()
                            NoteDetail(noteId)
                        }
                        else -> throw IllegalArgumentException(
                            "Unknown NotesDetailPaneContent type"
                        )
                    }
                }

                override fun newArray(size: Int): Array<NotesDetailPaneContent?> =
                    arrayOfNulls(size)
            }
    }
}
