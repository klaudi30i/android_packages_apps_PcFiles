package org.lineageos.pcfiles.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.time.ZoneId
import java.util.Locale
import org.lineageos.pcfiles.R
import org.lineageos.pcfiles.core.CrumbKind
import org.lineageos.pcfiles.core.DateLabel
import org.lineageos.pcfiles.core.DateLabels
import org.lineageos.pcfiles.core.FileEntry
import org.lineageos.pcfiles.core.FileKind
import org.lineageos.pcfiles.core.FileSizes
import org.lineageos.pcfiles.core.Location
import org.lineageos.pcfiles.core.LocationInput
import org.lineageos.pcfiles.core.Paths
import org.lineageos.pcfiles.core.Place
import org.lineageos.pcfiles.core.PlaceKind
import org.lineageos.pcfiles.core.SortField
import org.lineageos.pcfiles.core.StorageRoot
import org.lineageos.pcfiles.core.StorageRoots
import org.lineageos.pcfiles.core.folderPath

val PLACE_NAMES: Map<PlaceKind, Int> = mapOf(
    PlaceKind.RECENT to R.string.place_recent,
    PlaceKind.HOME to R.string.place_home,
    PlaceKind.DESKTOP to R.string.place_desktop,
    PlaceKind.DOCUMENTS to R.string.place_documents,
    PlaceKind.DOWNLOADS to R.string.place_downloads,
    PlaceKind.PICTURES to R.string.place_pictures,
    PlaceKind.MUSIC to R.string.place_music,
    PlaceKind.VIDEOS to R.string.place_videos,
    PlaceKind.TRASH to R.string.place_trash,
)

val KIND_NAMES: Map<FileKind, Int> = mapOf(
    FileKind.FOLDER to R.string.kind_folder,
    FileKind.IMAGE to R.string.kind_image,
    FileKind.VIDEO to R.string.kind_video,
    FileKind.AUDIO to R.string.kind_audio,
    FileKind.PDF to R.string.kind_pdf,
    FileKind.DOCUMENT to R.string.kind_document,
    FileKind.SPREADSHEET to R.string.kind_spreadsheet,
    FileKind.PRESENTATION to R.string.kind_presentation,
    FileKind.TEXT to R.string.kind_text,
    FileKind.CODE to R.string.kind_code,
    FileKind.ARCHIVE to R.string.kind_archive,
    FileKind.APK to R.string.kind_apk,
    FileKind.OTHER to R.string.kind_other,
)

val COLUMN_NAMES: Map<SortField, Int> = mapOf(
    SortField.NAME to R.string.column_name,
    SortField.SIZE to R.string.column_size,
    SortField.TYPE to R.string.column_type,
    SortField.MODIFIED to R.string.column_modified,
    SortField.LOCATION to R.string.column_location,
    SortField.ORIGINAL_LOCATION to R.string.column_original_location,
    SortField.TRASHED_ON to R.string.column_trashed_on,
)

val CRUMB_NAMES: Map<CrumbKind, Int> = mapOf(
    CrumbKind.HOME to R.string.place_home,
    CrumbKind.FILE_SYSTEM to R.string.place_device,
)

private val VIEW_NAMES: Map<Location, Int> = mapOf(
    Location.Recent to R.string.place_recent,
    Location.Trash to R.string.place_trash,
)

/** Yesterday says so, with the time; the other days are dates. */
private val DATE_WORDS: Map<DateLabel.Kind, Int> = mapOf(DateLabel.Kind.YESTERDAY to R.string.date_yesterday_at)

/** The user's language for numbers and dates, as the current configuration has it. */
@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

fun formatSize(context: Context, bytes: Long, locale: Locale): String =
    FileSizes.format(bytes, locale) ?: context.resources.getQuantityString(R.plurals.size_bytes, bytes.toInt(), bytes.toInt())

fun formatItems(context: Context, count: Int): String =
    context.resources.getQuantityString(R.plurals.size_items, count, count)

/** The size column: bytes for files, item count for folders. */
fun formatEntrySize(context: Context, entry: FileEntry, locale: Locale): String {
    if (!entry.isDirectory) return formatSize(context, entry.size, locale)
    return entry.childCount?.let { formatItems(context, it) }.orEmpty()
}

fun formatDate(context: Context, millis: Long, locale: Locale): String {
    if (millis <= 0) return ""
    val label = DateLabels.build(millis, System.currentTimeMillis(), ZoneId.systemDefault(), locale)
    return DATE_WORDS[label.kind]?.let { context.getString(it, label.text) } ?: label.text
}

fun formatFullDate(millis: Long, locale: Locale): String = DateLabels.full(millis, ZoneId.systemDefault(), locale)

fun kindName(context: Context, entry: FileEntry): String = context.getString(KIND_NAMES.getValue(entry.kind))

/** A folder's place as people say it: "Home", "~/Music" style paths become names. */
fun locationName(context: Context, path: String, roots: List<StorageRoot>): String {
    val root = StorageRoots.rootFor(path, roots) ?: return path
    val rootName = if (root.isPrimary) context.getString(R.string.place_home) else root.label
    val rest = path.removePrefix(root.path)
    return if (rest.isEmpty()) rootName else rootName + rest
}

@Composable
fun placeName(place: Place): String = place.label ?: stringResource(PLACE_NAMES.getValue(place.kind))

/** The tab's title: the folder's name, Home, a volume's name, Recent or Trash. */
@Composable
fun locationTitle(location: Location, roots: List<StorageRoot>): String {
    val path = location.folderPath ?: return stringResource(VIEW_NAMES.getValue(location))
    val root = roots.firstOrNull { it.path == path }
    if (root?.isPrimary == true) return stringResource(R.string.place_home)
    return root?.label ?: Paths.name(path)
}

fun homeDisplay(path: String, home: String): String = LocationInput.display(path, home)
