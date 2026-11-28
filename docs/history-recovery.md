# Corrupt history: stop before accepting unsaved conversations

## Failure and cause

Previously, malformed `sessions` JSON set `storageCorrupt=true` and made `save()` silently return. This protected the original bytes from overwrite, but the Activity continued to construct a working chat UI. New conversations and model replies appeared normally, even under the label “saved on the phone”, while they existed only in memory. Restarting the app discarded those new conversations. Model calls could still incur charges.

## Fix and invariants

The Activity now parses the session store before initializing the chat UI, loading model catalogs or starting onboarding. It also checks that each stored session has participant and message arrays. If this fails, startup returns into a dedicated recovery screen. The normal chat controls do not exist in that state. New-chat, run-turn and incoming-share entry points additionally reject work while recovery is active. Lifecycle draft saves are already null-safe and cannot overwrite drafts from this screen.

The user can close the app without changing history, or explicitly choose to archive the old data and start fresh. Recovery performs these steps in order:

1. Collect the original `sessions`, selected session ID and draft strings without attempting to repair or reinterpret them.
2. Write a uniquely named UTF-8 JSON archive under the app-private `files/history-recovery/` directory, close it and synchronize the file descriptor.
3. Only after the archive succeeds, synchronously commit an empty history and remove the old active drafts. API-key preferences are left intact.
4. Recreate the Activity only after the commit reports success.

A write failure never runs the reset callback. A reset failure retains the archive and leaves the recovery screen visible. SharedPreferences may already reflect a failed commit in process memory; the archive remains the authoritative copy of the original data. Recovery is an explicit fresh start, **not** automatic repair or restoration. Backups remain private to the app and are deleted if its data is cleared or it is uninstalled. Export/import UI is not included in this fix.

Do not restore the previous “catch parse error and continue with an empty store” behavior. Do not enable paid calls while persistence is disabled. Do not replace the synchronous reset commit with `apply()`: the Activity must know whether it succeeded before reopening chat.

## Verification

`android/tests/providers.sh` runs `HistoryRecoveryTest`, covering malformed JSON/session structure, valid history, Unicode preservation, archive-before-reset ordering, failed archive writes and retention after a failed reset. The Activity itself is built against the Android SDK; the host JVM's org.json library differs from Android's implementation, so JVM tests alone are insufficient. CI now also builds and verifies the APK.

Device acceptance check (use a disposable installation, never a user's live history): inject malformed history; launch and verify that only the recovery screen appears; cancel and confirm the original preferences remain; recover and verify the archive, empty history and unchanged keys; relaunch and create a normal saved conversation. This device corruption scenario has not been executed as part of this change. Existing user history and the installed app were not modified.
