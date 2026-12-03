# swen3mobile

Smartphone app for the SWEN3 document management system, built with Expo (React Native, TypeScript).
It talks to the same REST API as the web UI, through nginx on port 80.

## Screens

- **Documents**: all documents, newest first and loaded page by page; full-text search in the OCR text; upload a PDF from the phone.
- **Document**: the AI summary (once the GenAI worker has made it), the labels, and delete.

## Run it on your phone

1. Start the backend on your computer: `docker compose up --build` in the repository root.
2. Install the **Expo Go** app on the phone. Phone and computer must be on the same Wi-Fi.
3. Tell the app where the backend is. The phone cannot use `localhost` (that would be the phone itself), so use the computer's IP address:

   ```bash
   cp .env.example .env.local
   ```

   and set `EXPO_PUBLIC_API_URL` in `.env.local` (on macOS the IP is shown by `ipconfig getifaddr en0`).
4. Start the app:

   ```bash
   npm install
   npm start
   ```

   Scan the QR code with the camera (iOS) or with Expo Go (Android).

After changing `.env.local`, restart with `npx expo start --clear`.

## Scripts

| Command | What it does |
| --- | --- |
| `npm start` | starts the Expo dev server (QR code for Expo Go) |
| `npm run typecheck` | TypeScript check |
