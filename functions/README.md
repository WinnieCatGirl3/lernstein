# Lernstein Blocking Function (optional, aktuell NICHT aktiv)

> **Wichtig:** Das Projekt läuft auf dem **Spark-Tarif**. Cloud Functions – und damit
> auch Blocking Functions – setzen den **Blaze-Tarif** voraus. Dieses Verzeichnis
> ist deshalb **nicht** in `firebase.json` registriert und wird nicht deployt.

Die Function ist nur für den Fall aufbewahrt, dass später doch auf Blaze
gewechselt wird. Sie setzt beim Keycloak-Login Firebase Custom Claims aus den
Realm-Rollen:

- `lernstein-admin` / `admin` → `role = "admin"`
- `teacher` / `lehrer` → `role = "teacher"`
- sonst → `role = "student"`

Andere Provider (inkl. verknüpfter Google-Accounts) werden **nicht** verändert;
vorhandene Claims bleiben erhalten.

## Ohne Blaze (aktueller Stand)

- `firestore.rules` funktioniert auf Spark und wird deployt mit
  `firebase deploy --only firestore:rules`.
- Lehrer-Rechte kommen aus `users/{uid}.role` (von einem Admin in der Firebase
  Konsole gesetzt) oder aus dem Custom Claim.
- Admin-Rechte kommen aus dem Custom Claim `role=admin` und werden mit dem
  Admin-SDK-Skript under `scripts/claims/` gesetzt.

## Nur bei späterem Blaze-Wechsel

```json
// firebase.json ergänzen:
"functions": { "source": "functions" }
```

```bash
cd functions
npm install
cd ..
firebase deploy --only functions
```

Zusätzlich: Authentication → Settings → Blocking functions → Weitergabe der
**ID-Tokens/Claims** aktivieren. Danach müssen sich die Nutzer neu anmelden.

## Widerruf

Ohne Blocking Function werden Claims nicht automatisch neu berechnet. Zum
Entzug der Rechte `scripts/claims/set-firebase-role.mjs` mit `student` aufrufen
und zusätzlich `users/{uid}.role` in Firestore auf `student` setzen.
