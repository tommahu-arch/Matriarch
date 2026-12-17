# Roadmap

In order of priority.

1. **Safe copy and move**: a copy or move must not damage or lose a file. Copy to a temporary file, flush and verify
   it, rename it over the destination, and delete the source of a move last. Local storage first, then remote
   storage. Resuming and retries afterwards.
2. **pCloud storage**: the account appears as a storage, with a built-in provider using pCloud's HTTP API (rclone is the
   alternative if encryption or many providers are wanted). A built-in provider needs a pCloud app registration with
   access to all folders.
3. **SFTP server**: an encrypted alternative to the FTP server, to reach the device's files over SSH.

Out of scope: folder synchronisation, which would be a separate project.
