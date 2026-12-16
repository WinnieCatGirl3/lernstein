# Firebase Claims ohne Cloud Functions

Spark-kompatibel: Die Rollen werden direkt über das Firebase Admin SDK gesetzt.
Die Custom Claims bleiben in Firebase gespeichert und erscheinen bei **jeder**
Anmeldung im ID-Token – auch nach dem Verknüpfen/Login mit Google.

## Vorbereitung

1. In Firebase Console → Projekt-Einstellungen → Service Accounts:
   **Neuen privaten Schlüssel** erzeugen (JSON).
2. Datei außerhalb des Repos ablegen, z. B. `~/secrets/lernstein-sa.json`.
3. Abhängigkeiten einmalig installieren:

```bash
cd scripts/claims
npm install
```

## Aufruf

```bash
export GOOGLE_APPLICATION_CREDENTIALS=~/secrets/lernstein-sa.json
node scripts/claims/set-firebase-role.mjs haarms@schule.de teacher
node scripts/claims/set-firebase-role.mjs admin@lernstein.local admin
node scripts/claims/set-firebase-role.mjs fiete@schule.de student
```

Als erster Parameter geht auch die Firebase-UID statt der E-Mail.
Andere vorhandene Claims (z. B. `klasse`) bleiben erhalten.

Danach einmal neu anmelden, damit das ID-Token den neuen Claim enthält.
Der Service-Account-Key darf **nie** ins Repo oder in die APK.
