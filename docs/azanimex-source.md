# Az-Animex source access

Verified on 2026-12-25 with an anonymous HTTP client and the live `https://dire.az-animex.com` source.

## Anonymous flow

1. The episode page links to an AList directory such as `https://dire.az-animex.com/Anime/<title>`.
2. The extension lists that directory with a POST request:

   `POST /api/fs/list`

   with JSON body:

   ```json
   {
     "path": "/Anime/<title>/",
     "password": "",
     "page": 1,
     "per_page": 100,
     "refresh": false
   }
   ```

   Directory paths need the trailing slash. The old `GET /api?path=...` endpoint is not the API used by the current frontend.

3. A successful response has `code: 200` and contains the video files in `data.content`, including `name`, `size`, `is_dir`, `sign` and `virtual_path`.

4. A raw file request can be built from the virtual path and the returned `sign`:

   `/d/<virtual_path>?sign=<sign>`

   The anonymously verified raw request returned a redirect to the media host without credentials. No account, session cookie, or stored password is required for this flow.

## Authentication

No settings are required for the current live source. The extension must not invent a credential flow for a server that grants anonymous read access.

Failures must be surfaced with the HTTP status and a short response excerpt. Authentication material and signed URLs must not be written to logs or shown in user-facing error text.

## Error behavior to preserve

- Missing or invalid access reports the HTTP status and response body excerpt.
- Credentials, tokens, cookies and signed URLs are never logged.
- The episode list and playback path use only the anonymous read flow unless the live source starts requiring authentication.
