// Keycloak-Rollen -> Firebase Custom Claims
//
// Blocking Function (Identity Platform / Blaze erforderlich).
// Liest bei jedem Sign-in die OIDC-Claims, die Keycloak mitschickt, und setzt
// daraus `role` im Firebase-Token:
//   admin   -> role = "admin"   (Vorrang vor teacher)
//   teacher -> role = "teacher"
//   sonst   -> role = "student"
// App und firestore.rules akzeptieren genau diese Werte.
//
// Wichtig: In der Firebase Console unter
//   Authentication -> Settings -> Blocking functions
// die Weitergabe der ID-Tokens/Claims aktivieren (Checkbox "ID token").
//
// Google-Linking: Diese Function lässt alle Provider außer oidc.keycloak
// bewusst unangetastet. Ein verknüpftes Google-Konto übernimmt deshalb die
// Claims des bestehenden Firebase-Users (admin/teacher/student) unverändert.
// Ein reiner Google-Erstanmelde-Login erzeugt einen normalen Nutzer ohne
// Teacher/Admin-Claim.
//
// Deploy:
//   firebase deploy --only functions
//
// Getestet werden kann das nur mit einem echten Login. Die Function blockiert
// den Login NICHT, sie ergänzt nur Claims.

const { beforeUserCreated, beforeUserSignedIn } = require("firebase-functions/v2/identity");
const { logger } = require("firebase-functions");

const OIDC_PROVIDER_ID = process.env.OIDC_PROVIDER_ID || "oidc.keycloak";
const ADMIN_ROLES = new Set([
  "admin",
  "lernstein-admin",
  "lernstein_admin",
  "app-admin",
  "realm-admin",
]);
const TEACHER_ROLES = new Set([
  "teacher",
  "lehrer",
  "lehrkraft",
  "faculty",
  "dozent",
]);

function pushRoles(target, value) {
  if (Array.isArray(value)) {
    value.forEach((v) => pushRoles(target, v));
  } else if (typeof value === "string" && value.trim() !== "") {
    target.push(value);
  }
}

function collectRoles(claims) {
  const roles = [];
  if (!claims || typeof claims !== "object") return roles;

  pushRoles(roles, claims.role);
  pushRoles(roles, claims.roles);
  pushRoles(roles, claims.groups);

  if (claims.realm_access && typeof claims.realm_access === "object") {
    pushRoles(roles, claims.realm_access.roles);
  }
  if (claims.resource_access && typeof claims.resource_access === "object") {
    for (const client of Object.values(claims.resource_access)) {
      if (client && typeof client === "object") {
        pushRoles(roles, client.roles);
      }
    }
  }
  return roles;
}

function normalizeRole(raw) {
  return String(raw)
    .trim()
    .toLowerCase()
    .split("/")
    .pop()
    .replace(/^role_/, "");
}

function isTeacher(claims) {
  return collectRoles(claims).some((r) => TEACHER_ROLES.has(normalizeRole(r)));
}

function isAdmin(claims) {
  return collectRoles(claims).some((r) => ADMIN_ROLES.has(normalizeRole(r)));
}

// Gemeinsame Logik für Anlegen und Anmelden.
function syncRoleClaims(event) {
  const credential = event.credential;
  if (!credential || credential.providerId !== OIDC_PROVIDER_ID) {
    // Google Link, E-Mail/Passwort usw. nicht anfassen: vorhandene Claims
    // bleiben erhalten, es wird nichts überschrieben.
    return {};
  }
  const claims = credential.claims || {};
  const admin = isAdmin(claims);
  const teacher = !admin && isTeacher(claims);
  const role = admin ? "admin" : teacher ? "teacher" : "student";
  logger.info("Keycloak-Rolle synchronisiert", {
    uid: event.data && event.data.uid,
    providerId: credential.providerId,
    role,
    roles: collectRoles(claims),
  });
  return {
    customClaims: {
      role,
    },
  };
}

exports.beforeUserCreated = beforeUserCreated(syncRoleClaims);
exports.beforeUserSignedIn = beforeUserSignedIn(syncRoleClaims);
