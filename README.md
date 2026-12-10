# Food Manager

App Android per la famiglia: ricette, lista della spesa e menù settimanale, sincronizzati con Firebase (Firestore) su tutti i dispositivi. In `web/` c'è la versione web (Next.js) che usa gli stessi dati.

- Ogni push su `main` costruisce l'APK firmato e lo pubblica nelle [release](../../releases): scaricalo dal telefono e installalo sopra la versione precedente.
- Le foto delle ricette sono salvate compresse direttamente nei documenti Firestore (`imageUrl` = `data:image/jpeg;base64,...`), così non serve Firebase Storage né la fatturazione. Le vecchie foto su Storage vengono copiate automaticamente nel database all'apertura della lista ricette, se Storage è raggiungibile.
- La firma (`app/debug.keystore`) è nel repository di proposito: l'app è personale e il repository è privato. Serve a installare ogni aggiornamento sopra il precedente e a mantenere lo SHA-1 registrato su Firebase per l'accesso con Google.
- La chiave Gemini arriva dal secret `GEMINI_API_KEY` del repository (in locale da `local.properties`).
