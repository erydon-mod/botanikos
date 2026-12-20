# Botanikos repository instructions

## Git and GitHub

The public source is [erydon-mod/botanikos](https://github.com/erydon-mod/botanikos).
The default branch is `main`. Use the authenticated `erydon-mod` account and a
GitHub noreply address for commits.

After review, an explicit request to **commit** includes a normal push of the
reviewed work unless the user specifies local only. Keep later unreviewed
work separate. Explain commits, pushes and their results briefly.

1. Confirm the checkout, branch, upstream and account. Fetch and check for
   divergence. Review the working tree and the entire outgoing change.
2. Check `gradle.properties`, `build.gradle`, the README and the current CI
   workflow. Advance the patch version once per push of new mod work unless
   the user specifies otherwise. Count an existing bump once. Keep the README
   and changelog current.
3. Run the relevant checks. For delivery, use Java 17 and
   `./gradlew check verifyTopiaryMigration` or the Windows wrapper. The server
   tests use a disposable world. Report visual checks separately from tests.
4. Stage explicit paths and review the staged diff. Keep commits focused.
   Preserve unrelated work. Exclude private paths, credentials, local settings,
   build output, logs, caches, IDE state and worlds. Keep intentional game
   resources, licences, artwork provenance and notices current.
5. Push normally to the intended branch. Compare the remote commit with the
   local commit, follow the Verify workflow and report the result. Diagnose a
   failed run and seek approval before pushing a correction.

Stop delivery if checks fail, the remote diverges, the identity is wrong or
the reviewed changes cannot be safely separated. Never force-push. Obtain
separate approval for rewriting history, deleting refs, merging pull requests,
publishing releases, changing repository settings or installing into any
profile outside the Botanikos workflow below.

## Building and installing Botanikos on Windows

When creating a new Botanikos JAR for the owner, back up the outgoing JAR
and install the new one in CurseForge 1.20.1 v3 as part of the same task.
This installation is authorised unless the user requests a build only or
specifies another destination. Routine checks and CI leave the profile alone.

- Backup folder `%USERPROFILE%\Erydon Files\JARs\Botanikos`
- Active mods folder `%USERPROFILE%\curseforge\minecraft\Instances\1.20.1 v3\mods`

1. Wait for the build and checks to pass. Verify the finished remapped JAR's
   mod ID, version and Minecraft target against the requested build and profile.
2. Before replacing an installed Botanikos JAR, copy it to the backup folder
   and verify its SHA-256 against the original. Reuse an identical backup.
   If a backup with the same name has a different hash, keep both under
   distinct names. Stop before replacement if the backup cannot be verified.
3. Install the verified JAR in the active mods folder. Confirm exactly one
   Botanikos JAR is active and its SHA-256 matches the build. Preserve all
   other mods, saves, options and resource packs.
4. Report the installed version and the backup location. Launch Minecraft
   only when requested.
