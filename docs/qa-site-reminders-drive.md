# Test checklist: calendar reminders and Google Drive

Run on an update over Site 0.1.4 with the same signing key. Keep a local
backup of the test data and use disposable projects, documents and separate
private/shared folders. A debug emulator test is not a real Drive test.

## Calendar

1. In a user-created event, set a reminder at the start (0 minutes) and
   schedule the event at least two minutes ahead. Allow Android notifications
   when prompted. On Android 12+, grant exact timing for this test if offered.
   Send the app to the background and lock the phone. Expect one notification.
2. Tap the notification to return to Site. Reopen the app and check it does not
   notify about the same event again. Repeat with a ten-minute lead time and
   an event more than ten minutes ahead.
3. Edit the timing of an event with an existing reminder and delete a second
   scheduled event. Only the edited alarm should fire, at its new time.
4. Schedule a future reminder, reboot, and unlock before it is due. Verify it
   remains scheduled. Repeat with notifications disabled: the event stays
   saved, no notification is posted, and Site provides a path to the setting.
   Android or device battery restrictions can affect delivery.

## Google Drive

1. With the verified developer Google account in the test build, confirm the
   authorized tester is in Premium mode. In Free mode check that local
   exports and backup still work while shared Drive actions stay restricted.
2. From Site choose a dedicated disposable shared folder through Android.
   Connect from a second device with an account that has access. Verify both
   see the same published project and PDF without a manually copied ID.
3. Sync twice and verify an unchanged PDF does not duplicate. Disconnect
   from the folder or revoke access; local copies should not disappear.
4. Choose a separate private folder for a Site-only ZIP backup. Confirm that
   exporting and restoring the ZIP asks for no password. Restore on a clean
   Site test installation with compatible schema and verify a known record and
   attachment. Separately, restore an older encrypted .tsbackup with its original password.
5. If the system picker does not expose a selectable Drive folder, record
   that outcome separately; test file export and import without assuming
   that browsing Drive in its own app grants folder access to Site.
