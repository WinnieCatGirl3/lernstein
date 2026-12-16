#!/usr/bin/env node
// Setzt einen Firebase Custom Claim "role" ohne Cloud Functions.
// Läuft auf dem Spark-Tarif, solange ein Service-Account mit Admin-Rechten
// vorhanden ist. Other Claims (z. B. "klasse") bleiben erhalten.
//
//   export GOOGLE_APPLICATION_CREDENTIALS=/pfad/service-account.json
//   npm install --prefix scripts/claims
//   node scripts/claims/set-firebase-role.mjs haarms@schule.de teacher

import { readFileSync } from "node:fs";

const PROJECT_ID = "gen-lang-client-0323108965";
const ROLES = new Set(["admin", "teacher", "student"]);
const [identifier, role] = process.argv.slice(2);

if (!identifier || !ROLES.has(role)) {
  console.error(
    `Usage: node set-firebase-role.mjs <uid-oder-email> <${[...ROLES].join("|")}>`
  );
  process.exit(2);
}

const credentialPath = process.env.GOOGLE_APPLICATION_CREDENTIALS;
if (!credentialPath) {
  console.error("GOOGLE_APPLICATION_CREDENTIALS muss auf eine Service-Account-JSON zeigen.");
  process.exit(2);
}

let serviceAccount;
try {
  serviceAccount = JSON.parse(readFileSync(credentialPath, "utf8"));
} catch (error) {
  console.error(`Service-Account konnte nicht gelesen werden: ${error.message}`);
  process.exit(2);
}

if (serviceAccount.project_id && serviceAccount.project_id !== PROJECT_ID) {
  console.error(
    `Falsches Projekt: ${serviceAccount.project_id} (erwartet ${PROJECT_ID})`
  );
  process.exit(2);
}

const { cert, getApps, initializeApp } = await import("firebase-admin/app");
const { getUser, getUserByEmail, setCustomUserClaims } = await import("firebase-admin/auth");

if (getApps().length === 0) {
  initializeApp({ credential: cert(serviceAccount) });
}

try {
  const user = identifier.includes("@")
    ? await getUserByEmail(identifier)
    : await getUser(identifier);

  const nextClaims = { ...(user.customClaims ?? {}), role };
  await setCustomUserClaims(user.uid, nextClaims);

  console.log(
    `OK: ${identifier} (${user.uid}) hat jetzt role=${role}. ` +
      "Claim-Speicher: " + JSON.stringify(nextClaims)
  );
} catch (error) {
  console.error(`Fehler beim Setzen des Claims: ${error.message}`);
  process.exit(1);
}
