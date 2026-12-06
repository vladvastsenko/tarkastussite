# Site Drive settings checks

The top-level Google Drive actions reuse the existing explicit folder and sharing operations. These actions share client/project details or selected PDFs; they do not synchronize the whole database. Personal backups remain separate.

1. In settings, first verify that the section shows Google Drive and shared-folder status. On a qualified account, choose a writable shared folder once. On reconnect, choose the same folder and do not enter a UUID. On a free profile, verify no Drive actions become enabled.
2. Send a project only after choosing it and confirming. Receive from the same folder by picking a dated entry, checking the verified project name, then confirming. Exercise cancel on both confirmations. Conflict checks must still reject unshared local edits without modifying local data.
3. For that project, open Shared PDFs. Verify that sending one selected plan/report, browsing, and fetching all shared PDFs remain accessible. Do not copy a personal ZIP into the shared folder.
4. Open Advanced and check UUID, history, diagnostics, and manual TEP import/export are still reachable. Collapse it again; opening settings starts collapsed.
5. Disconnect and verify the shared folder and local data stay intact. If Drive's Android provider does not offer writable folders, use the existing manual file actions under Advanced; do not report the folder as connected.
