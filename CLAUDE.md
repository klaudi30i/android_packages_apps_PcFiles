# PcFiles: notes for agents

- Never run `m`/`lunch`/soong here to test: `core/run_tests.sh`, `python3 -m unittest discover -s tests` and
  `tools/typecheck.sh` (README, "Tests"). Keep JVMs at -Xmx1.5g or less.
- TDD: test first in `core/tests/*Test.kt` (one file may declare several `class ...Test`; file system tests use
  `TempTree`), see it fail, then code. Logic goes in `core/` (no Android); `src/` only wires Android and draws.
- Tables over if/else: the command table in `FilesViewModel`, `Shortcuts`, loaders by location class, rule lists
  (`EMPTY_RULES`, escape rules, `DateLabels`), menus and dialogs by class. Names start with an English verb or
  prefix (is/has/on/with/build/read/find...); domain nouns may be Portuguese.
- UI text: pt-BR in `res/values-pt`, English in `res/values`; what happened and what to do, no em dash, no
  design explanations (`tests/test_strings.py` also checks plurals and that every `R.string`/`R.plurals` used
  exists). `tools/typecheck.sh` generates `R` with strings, plurals and drawables only.
- Storage: paths come from `StorageManager` for the running user (HSUM: user 10). Never hardcode
  `/storage/emulated/0`. Partitions Disks (PcDisks) mounts come from this app's mountinfo under `/mnt/pcdisks`
  (`DiskMounts`, `StorageAccess.watchMounts`) and are ejected through Disks' `UNMOUNT` broadcast.
- Operations that touch files run in `FileJobs` (application scope, off the main thread); a window only starts
  them and reacts to `JobFinished`. Shared state (clipboard, undo, settings, roots) lives in `FilesServices`.
- GNOME Files is a behavior and layout reference only: never copy its code or assets.
- README in English, ending with the Credits section. Commits: no AI attribution lines.
- Network shares are mounted folders (`~/mnt/<name>`): SMB and NFS by the kernel through `daemon/` (pc-sharesd, root),
  SFTP/FTP/WebDAV by `FuseServer` in `core/` over the descriptor pc-sharesd hands over. Passwords only in `ShareVault`
  (Keystore). A change to the daemon protocol updates `daemon/src/main.c`, `core/.../Shares.kt` (`ShareDaemon`) and the
  README together. `make -C daemon` is the compile check; do not mount anything as a normal user.
