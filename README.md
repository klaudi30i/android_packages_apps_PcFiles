# PcFiles ("Files")

File manager for LineageOS for PCs (`lineage_pc_x86_64`). Kotlin + Jetpack Compose + Material 3 (wallpaper
colors), package `org.lineageos.pcfiles`, a privileged platform-signed app in `system_ext`. It replaces
DocumentsUI as the "Files" of the launcher and the taskbar; DocumentsUI stays the system file picker
(`OPEN_DOCUMENT`, `CREATE_DOCUMENT`, `OPEN_DOCUMENT_TREE`) and keeps its quick viewer (PcViewer).

| Part | Where | What |
|---|---|---|
| `PcFiles` | `src/`, `res/`, `etc/` | the Compose app (`android_app`, `platform_apis`, `certificate: "platform"`, `privileged`) |
| `PcFilesCore` | `core/` | the file manager's logic in plain Kotlin (no Android), tested on the host |
| `PcFilesCoreTests` | `core/tests/` | JUnit tests of the core (`java_test_host`) |

GNOME Files (Nautilus) was the reference for behavior and layout. No code, icons or other assets were taken
from it; the launcher icon is our own vector and the UI icons come from the Material icons library in the tree.

## Screenshots

Taken in QEMU/KVM at 1920x1080 from the live ISO.

![Files on the home folder.](docs/screenshots/15-files.png)

Files on the home folder, with the sidebar and the path bar.

![Tabs.](docs/screenshots/16-files-tabs.png)

Tabs: Ctrl+T opens one, the plus button too.

## What it does

- **Window**: sidebar, header bar, tabs and the folder view. Any number of windows: "New window" in the
  taskbar and the window menu opens another one (`PROPERTY_SUPPORTS_MULTI_INSTANCE_SYSTEM_UI`), Ctrl+N too
  (`NewWindowActivity`). Each window has its own tabs and history; only the first one of the process restores
  and saves the tabs of the last session. A folder another app asks for opens in the window that shows it
  (`documentLaunchMode="intoExisting"`), or in a new window. The window opens at 1100x720 dp in desktop mode.
- **Tabs**: Ctrl+T (opens Home), Ctrl+W (the last tab closes the window), Ctrl+Shift+T reopens the
  last closed tab, Ctrl+Tab / Ctrl+Shift+Tab and Ctrl+PageDown / Ctrl+PageUp, Alt+1..8 and Alt+9 (last). The tab
  strip is always on top, with a "+" after the last tab and a close button on hover; drag a tab sideways to reorder
  it, or drag it up or down off the bar (about 56 dp): dropped on another Files window it becomes a tab there,
  dropped anywhere else it moves to a window of its own; middle click closes it, right click has New  tab, Reopen, Move tab to new window (the last tab of a window stays), Close other tabs, Close tab. Folders open in a new tab with Ctrl+Enter, the context menu or a middle click.
  Each tab has its own back and forward history.
- **Look**: the family look of the other PC apps (tonal icon tiles, pill rows, rounded dialogs and menus, Material You colors in light and dark); `ui/Design.kt` holds the shared pieces.
- **Sidebar**: Recent, Home, Documents, Downloads, Pictures, Music, Videos, Trash; then every mounted volume
  Android exposes (SD cards, USB drives, other partitions vold mounts), with a usage bar and an Eject button for
  removable ones; then the user's bookmarks (Ctrl+D or the menus; rename, remove). Right click opens, opens in a
  new tab or window, shows properties, empties the trash. The sidebar is resizable (drag its edge) and F9 hides it.
- **Path bar**: one button per folder from Home or the volume (or "Device" for paths outside storage). After going
  up, the deeper folders stay on the bar, dimmed, so you can go back down. Click the empty part or press Ctrl+L to
  type a location (`~`, `~/Music`, absolute, relative, `file://`); a file's path opens its folder with it selected.
  Crumbs take drops and have a context menu.
- **Views**: list (Name, Size, Type, Modified; in Recent and search results Location; in the trash Original location
  and Trashed on) with sortable columns (click again to flip) and resizable columns (drag their left edge); grid
  with previews of images, videos, album art, the first page of PDFs and icons of APKs. Ctrl+1 / Ctrl+2 or the
  header button switch views; Ctrl++ / Ctrl+- / Ctrl+0 or Ctrl+wheel zoom (4 list sizes, 5 grid sizes). Folders
  come first; names sort naturally ("file2" before "file10", accents and case ignored). Sorting is also in the
  view menu (for the grid). Folders show their item count as size. Scrollbars on the right.
- **Search**: typing a letter in a folder starts a search with it (Ctrl+F toggles the search bar). It searches the
  folder, or every folder below with "Subfolders"; matching ignores case and accents and every word must match.
  Results stream in and show their folder. In Recent and Trash it filters the list.
- **Selection**: click, Ctrl+click (toggle), Shift+click (range), Ctrl+Shift+click (add a range), a selection
  rectangle dragged from empty space (Ctrl adds), Ctrl+A, arrows / Home / End / PageUp / PageDown (Shift extends),
  Escape clears. A pill at the bottom right shows the selection and its size.
- **Clipboard and transfers**: Ctrl+C, Ctrl+X (cut items are dimmed), Ctrl+V, "Paste into folder", between tabs
  and windows, and with the desktop: Copy and Cut also go to Android's clipboard (the files' `content://` URIs,
  copy or cut in the clip's extras, `SystemClipboard`), and a window that gets the focus takes the files the
  desktop (or another app) put there; text copied elsewhere replaces them, as on a desktop. Copies and moves run in the app (not the window) with progress (a ring in the header; the popup
  lists each operation with bytes or items and a cancel button), and a foreground service with a notification when
  they last more than a second. Conflicts ask Replace (Merge for two folders) / Skip / Keep both / Cancel, with
  "Apply to all". A move within a volume is a rename; otherwise files are copied to a hidden `.name.part` file
  that replaces the target only when complete, then the source is removed. Pasting into the same folder makes
  "name (copy).ext".
- **Trash** (the same word everywhere: "Trash" for the place and "Move to trash" for the action, "Lixeira" and "Mover para a lixeira" in Portuguese; the desktop's menus use it too): Delete moves to the trash of the item's volume (freedesktop.org layout: `.Trash/files` and
  `.Trash/info/*.trashinfo` at the volume root, so trashing is a rename). The Trash place lists every volume's
  trash with where each item came from and when; Restore (the folders on the way are made again, a taken name gets
  a number), Delete permanently, Empty trash. Items that cannot go to the trash (a read-only volume) can be
  deleted permanently instead.
- **Copy as path**: "Copy as path" in the menu of files and folders (and of a path bar folder), Ctrl+Shift+C, puts
  the paths on the clipboard as text, one per line, as the Linux containers (PcTerminal) see them, so they paste
  into a shell or a file dialog there: the user's storage is the container's home, so
  `/storage/emulated/10/Download/a.txt` is copied as `~/Download/a.txt`; a volume vold mounts (SD card, USB drive)
  as `/media/<uuid>/...`; a path the containers do not see (a partition Disks mounts) as Android names it. Paths
  are copied as they are, without quotes. It replaces the files Copy and Cut put on the clipboard (`core/LinuxPaths`).
- **More operations**: Shift+Delete deletes permanently after a confirmation; F2 renames (the name without its
  extension is selected first); Ctrl+Shift+N new folder; Compress to zip; Extract here (one top folder comes out
  as it is, several items go into a folder named after the archive; entries pointing outside are refused);
  Properties (Ctrl+I or Alt+Enter: type, size counted live with items, location, modified, accessed, free space);
  Ctrl+Z undoes rename, move, copy, new folder, compress, extract and trash.
- **Drag and drop**: dragging items starts a system drag of `content://` URIs, so they go to other tabs (resting
  on a tab switches to it), folders, places, crumbs, other windows of the app and other apps. Within a volume
  items move, to another volume they are copied. Items dropped from other apps are copied in, unless their URI
  names a file of the user's volumes (the desktop's and the media store's URIs tell their path): those move or
  copy like the app's own.
- **Opening**: double click or Enter opens with the default app ("Open with <app>" in the menu); "Open with other
  app" lists every app for the type. Folders open in place. Share sends files to the share sheet. APKs go to the
  package installer. Files the app opens are listed in Recent with the files that changed lately (media store).
- **Hidden files**: Ctrl+H (shared by every window). Back / forward / up: Alt+Left / Alt+Right / Alt+Up,
  Backspace goes back, Alt+Home goes Home. F5 or Ctrl+R reloads (folders also reload by themselves through
  inotify). The main menu lists the keyboard shortcuts.
- Texts in English (`res/values`) and Brazilian Portuguese (`res/values-pt`).

## Storage access

The app reads and writes the user's volumes with `java.io` under its all files access
(`MANAGE_EXTERNAL_STORAGE`, granted to platform-signed apps; if its app op is not allowed yet, the app allows it
itself with `AppOpsManager.setMode`, which `MANAGE_APP_OPS_MODES` permits, and as a last resort shows a button to
the Settings page). Paths come from `StorageManager.getStorageVolumes()` of the running user, so with HSUM the
home is `/storage/emulated/10`; nothing assumes user 0.

Partitions that Disks (`packages/apps/PcDisks`) mounts are volumes too. Its service mounts them under
`/mnt/pcdisks/<label>`, and the mounts reach this app's mount namespace by propagation, so `StorageAccess` reads
them from the app's own `/proc/self/mountinfo` (`core/DiskMounts`); a background thread waits on that file
(`POLLPRI`, which the kernel raises on every mount change) and refreshes the sidebar. A folder named after its
partition (`sda1`, `nvme0n1p3`) is shown as "<size> volume". Their eject button sends the ordered broadcast
`org.lineageos.pcdisks.action.UNMOUNT` (extra `path`) to Disks, whose result code says whether it worked.

`FileShareProvider` (`org.lineageos.pcfiles.files`, not exported) serves the files other apps open, receive or get
dragged, only under the user's volumes, through URI grants.

## System integration

- `MainActivity` declares `MAIN`/`LAUNCHER`/`APP_FILES` (with `DEFAULT`, which the taskbar's
  `default_workspace_desktop.xml` resolves with `MATCH_DEFAULT_ONLY`), and handles `VIEW` of
  `vnd.android.document/root` and `/directory` (the external storage provider's roots and folders, as Settings'
  storage page sends them), `file://` folders (`inode/directory`, `resource/folder`) and `VIEW_DOWNLOADS`, at
  priority 10 (a privileged app's priority counts, so it wins over DocumentsUI). A `content://` URI whose provider
  tells the path (the desktop's folders, the media store's) opens that folder; folders of other document
  providers are passed on to DocumentsUI. `org.lineageos.pcfiles.extra.PATH` opens a folder and
  `org.lineageos.pcfiles.extra.SELECT` selects an item in it (the desktop's "Show in Files").
- `TrashActivity` is an alias of `MainActivity` named "Trash" with its own icon (`ic_trash`), the entry the
  desktop's Trash icon starts (Launcher3 places it once, see its README): the window opens on the Trash place,
  and `org.lineageos.pcfiles.extra.EMPTY_TRASH` (boolean) also asks to empty it, with the usual confirmation.
  `org.lineageos.pcfiles.extra.PLACE` (`recent` or `trash`) opens a place that is not a folder, which is how a
  tab moves to a new window.
- `TrashService` (action `org.lineageos.pcfiles.action.TRASH`, protected by the signature permission
  `org.lineageos.pcfiles.permission.TRASH_ITEMS`) moves the URIs in the intent's ClipData to the Trash, like Move
  to Trash, without opening a window. It is what the desktop's Trash icon calls when files are dropped on it.
- The sidebar lists Desktop, the folder whose files the desktop (Launcher3 of LineageOS for PCs) shows.
- `etc/pcfiles-sysconfig.xml` (`system_ext/etc/sysconfig`) disables DocumentsUI's `.LauncherActivity` alias with
  `<component-override>`, so there is one "Files" in All Apps.
- `etc/privapp-permissions-pcfiles.xml`: `MOUNT_UNMOUNT_FILESYSTEMS` (eject; Disks' unmount receiver also
  requires it).
- `etc/default-permissions-pcfiles.xml`: `POST_NOTIFICATIONS` (progress of long operations).

## Code

- `core/` (plain Kotlin, no Android): `Paths`, `Locations` (history, location field, up), `Places` and
  `StorageRoots`, `Breadcrumbs`, `FolderTabs` and `TabSession`, `Sorting` (natural order, columns), `Selection`
  (with keyboard and rubber band), `Shortcuts` (the key table, keys allowed while typing, type to search),
  `FileTypes`, `Zoom`, `Bookmarks`, `Transfers` (clipboard, rules, drop policy, conflict names), `NameRules`,
  `Formats` (sizes, dates, search matching), `Uris` (content URI paths, external storage document ids),
  `DiskMounts` (Disks' mounts in mountinfo), and the
  file system side: `TransferEngine`, `Trash` (`TrashCan`, `TrashCans`, `TrashInfo`), `FileSystem` (lister,
  deleter, stats, search, recent), `ZipArchives`, `Undo`.
- `src/`: `FilesApplication` and `FilesServices` (what every window shares), `FilesViewModel` (one window: tabs,
  listings, search, selection, the command table), `FileJobs`/`FileOperations`/`JobService` (operations),
  `StorageAccess`, `FilesSettings`, `FileShareProvider`, `FileLauncher`, `Thumbnails`, `FolderSources` (inotify
  watcher, recent files), `MainActivity` (intents), and the Compose UI in `ui/`.

## Tests

```sh
core/run_tests.sh                        # JUnit tests of core/ with external/kotlinc and JUnit from prebuilts
python3 -m unittest discover -s tests    # UI strings: both languages, plurals, placeholders, no em dash, every id used exists
tools/typecheck.sh                       # compiles core + Compose UI against the prebuilts (needs a previous build's out/)
```

`core/run_tests.sh` runs every `class ...Test` declared in `core/tests` (file system tests use temporary
folders). `tools/typecheck.sh` needs the framework, MediaProvider module (MediaStore, PdfRenderer) and coroutines
jars of a previous build in `out/soong/.intermediates`; it builds no APK. In Soong the core tests are
`PcFilesCoreTests` (`atest`-able).

## Build integration

- local manifest: `<project path="packages/apps/PcFiles" name="android_packages_apps_PcFiles" remote="pc" revision="lineage-24.0" />`
- `device.mk`: `PRODUCT_PACKAGES += PcFiles` (pulls `privapp-permissions-pcfiles.xml`, `pcfiles-sysconfig.xml` and
  `default-permissions-pcfiles.xml` through `required`)

## Limits

- Not built with Soong or run on a device yet: only the host tests and the host typecheck have run.
- Only zip archives are compressed and extracted (java.util.zip); other archives open with whatever app handles
  them.
- Network places (SMB, SFTP, MTP devices without a mounted volume) are not browsed.
- The selection rectangle selects among the items on screen; it does not scroll the view.
- Ctrl and Shift do not change what a drop does (the system drag carries no keys): within a volume items move,
  across volumes they are copied. Use the clipboard for the other one.
- Recent is files changed lately (media store) plus files opened from this app, not every app's recent files.
- SELinux: the device is permissive; the app runs as `platform_app` and its access under enforcing is not checked.

## License

Apache License 2.0, see [LICENSE](LICENSE). Copyright 2026 Mateus Seiboth. Third-party code keeps its own
license (see Credits).

## Credits

This app is part of LineageOS for PCs and builds on:

- [LineageOS](https://lineageos.org) ([GitHub](https://github.com/LineageOS)): the platform and build tree.
- [The Android Open Source Project](https://source.android.com): the framework, the Kotlin compiler and the
  Jetpack Compose and AndroidX prebuilts it is built with.
- [GNOME Files (Nautilus)](https://apps.gnome.org/Nautilus/): the behavior and layout reference; no code or
  assets were taken from it.
- [freedesktop.org Trash specification](https://specifications.freedesktop.org/trash-spec/latest/): the layout
  of the trash folders.

Thanks to everyone behind these projects. Files taken from them keep their original licenses and copyright notices.
