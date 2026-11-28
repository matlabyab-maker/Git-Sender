# Git Sender

Android file manager + built-in browser + GitHub repository transfer starter.

## Included
- Local storage access through Android's Storage Access Framework (SAF).
- Pick a local file and upload it to a GitHub repository using GitHub Contents API.
- Browse repository files/folders and download individual files.
- Select a local folder tree and upload its files recursively, preserving relative paths.
- Built-in WebView browser.
- GitHub owner, repository, branch and Personal Access Token fields.
- GitHub Actions workflow builds on pushes to every branch and manual dispatch.

## Build
Open this project in Android Studio or push it to GitHub and run the `Git Sender Android Build` workflow.
Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub authentication
Create a fine-grained Personal Access Token with access only to the target repository and **Contents: Read and write** permission.
Enter it in the app when needed. The app keeps it in memory only and does not save it to disk.
Never share the token or commit it into the repository.

## Notes
This is version 1.0.0. GitHub API requests require internet access. GitHub limits individual Contents API file uploads to 100 MB; very large files need Git LFS or another transfer method. Each file uploaded through a folder transfer is committed separately.
