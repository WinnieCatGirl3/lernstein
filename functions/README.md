# Lernstein Blocking Function

Setzt beim Keycloak-Login Firebase Custom Claims aus den realm roles:

- `lernstein-admin` / `admin` → `role = "admin"`
- `teacher` / `lehrer` → `role = "teacher"`
- sonst → `role = "student"`

Andere Provider (inkl. verknüpfter Google-Accounts) werden **nicht** verändert; vorhandene Claims bleiben erhalten.

## Vorbereitung in der Firebase Console

1. Authentication → Settings → **Blocking functions**: Weitergabe der **ID-Tokens/Claims** aktivieren.
2. Identity Platform / Blaze-Tarif muss aktiv sein (für generisches OIDC ohnehin nötig).

## Deploy

```bash
cd /pfad/zu/lernstein/functions
npm install
cd ..
firebase deploy --only functions,firestore:rules
```

Danach müssen sich die Nutzer neu anmelden, damit die Claims im ID-Token ankommen.

## Widerruf

Beim nächsten OIDC-Login werden die Claims neu berechnet. Ein in Firestore gespiegelter
`role`-Wert bleibt bestehen und muss separat zurückgesetzt werden.
