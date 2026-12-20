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
   workflow. Follow the version rule below. Keep the README and changelog current.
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

## Mod versions and test JARs

Use exactly three numeric parts (`n.n.x`) for all mod versions, including tests. Never add a fourth number. Normally increment only the third (patch) number for a new version. Bump the patch once per push of new mod commits unless the owner specifies otherwise. A bump already included in that work counts.

For requested builds on the owner’s PC, use the local Collection guide for paths and checks. Routine validation and CI leave the live profile alone.

1. Check the remapped JAR’s ID, version, Minecraft target and dependencies. Archive every verified new JAR in `Erydon Files/JARs/Botanikos`. Preserve the outgoing JAR there before replacement. Verify each copy by SHA-256 and never overwrite a different build.
2. Install compatible test builds in CurseForge `1.20.1 v3/mods` by default with Minecraft closed, unless the owner requests a build only or another destination. Preserve other mods, worlds, settings and packs.
3. For installs, confirm exactly one active copy. Verify the archive and any installed copy against the build’s SHA-256. Then remove this task’s staging files and duplicate JARs in `build/libs`. Keep dependencies and unrelated outputs.

On Windows the archive is `%USERPROFILE%\Erydon Files\JARs\Botanikos` and the active folder is `%USERPROFILE%\curseforge\minecraft\Instances\1.20.1 v3\mods`. Reuse identical backups. Keep both files under distinct names if hashes differ. Stop before replacement if the backup cannot be verified. Report the installed version and archive location. Launch Minecraft only when requested.
