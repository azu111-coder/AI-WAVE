# iWay test music pack

Place up to 50 legally redistributable audio files in this folder (`.mp3`, `.m4a`, `.flac`, `.ogg`, `.wav`). Keep each file at or below 25 MiB and the whole pack at or below 300 MiB.

Add one row per audio file to `manifest.csv` with the exact filename, track title, artist, license name, and original source URL. Use only tracks whose license explicitly allows redistribution/hosting. For a public or potentially commercial app, prefer CC0/Public Domain or CC BY / CC BY-SA; avoid NC, ND if you plan to modify, and download-only licenses. Do not upload commercial tracks without permission.

The upload workflow is manual-only and defaults to dry-run. It uploads audio files to the root of the Supabase `music` bucket and the attribution manifest to `music/metadata/manifest.csv`.
