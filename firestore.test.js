const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const TEACHER_UID = "teacher_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: cannot read or write user profiles or decks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@school.de",
      role: "student",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(unauthDb.collection("classroomCodes").doc("INF-7K2").get());
});

test("Authenticated user: can create and update own profile, but cannot tamper other users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Schmidt",
      email: "alice@school.de",
      role: "student",
      schoolDomain: "bbs-whv.logoip.de",
      schoolClass: "IT-12A",
      learningFocus: "balanced",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice S.",
      schoolClass: "IT-12B",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject self-promotion to teacher without custom claim
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "teacher",
      updatedAt: new Date(Date.now() - 450),
    })
  );

  // Reject immutable field tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject creating a new profile with role: "teacher" without custom claim
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@school.de",
      role: "teacher",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Allow creating and updating a profile with role: "language", but reject escalation to teacher/admin
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob Language",
      email: "bob@language.de",
      role: "language",
      learningFocus: "step_by_step",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).update({
      role: "language",
      learningFocus: "balanced",
      updatedAt: new Date(Date.now() - 350),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      role: "teacher",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 250),
    })
  );

  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
});

test("Study decks & bricks: nested ownership isolated to owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1").set({
      userId: ALICE_UID,
      deckId: "deck_1",
      title: "Arrays in Java",
      subject: "Informatik",
      sourceNote: "Klasse 12 Notizen",
      brickCount: 5,
      masteredCount: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("decks")
      .doc("deck_1")
      .collection("bricks")
      .doc("brick_1")
      .set({
        brickId: "brick_1",
        deckId: "deck_1",
        stepNumber: 1,
        title: "Grundlagen und Indizierung",
        summary: "Arrays sind feste Datenstrukturen mit 0-basierter Indizierung.",
        mastered: true,
        difficulty: "easy",
        helpTip: "Beachte: Index 0 bis length - 1.",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("decks")
      .doc("deck_1")
      .collection("bricks")
      .doc("brick_1")
      .get()
  );
});

test("Classrooms & join codes: teacher creates class+code, student looks up code, joins & views progress", async () => {
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID, { role: "teacher" }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Student without teacher role cannot create classroom
  await assertFails(
    aliceDb.collection("classrooms").doc("class_hack").set({
      classId: "class_hack",
      teacherId: ALICE_UID,
      teacherName: "Alice",
      name: "Hack Klasse",
      subject: "Informatik",
      joinCode: "HCK-101",
      memberUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Teacher creates classroom
  await assertSucceeds(
    teacherDb.collection("classrooms").doc("class_101").set({
      classId: "class_101",
      teacherId: TEACHER_UID,
      teacherName: "Herr Müller",
      name: "Informatik 12A",
      subject: "Informatik",
      joinCode: "INF-101",
      memberUids: [],
      notes: "Projekt Java OOP",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Teacher creates join code lookup
  await assertSucceeds(
    teacherDb.collection("classroomCodes").doc("INF-101").set({
      joinCode: "INF-101",
      classId: "class_101",
      teacherId: TEACHER_UID,
      name: "Informatik 12A",
      subject: "Informatik",
      createdAt: now,
    })
  );

  // Direct get on join code succeeds for signed-in student; list enumeration fails
  await assertSucceeds(aliceDb.collection("classroomCodes").doc("INF-101").get());
  await assertFails(aliceDb.collection("classroomCodes").get());

  // Alice joins the classroom by appending herself to memberUids
  await assertSucceeds(
    aliceDb.collection("classrooms").doc("class_101").update({
      memberUids: [ALICE_UID],
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Filtered queries match allow list
  await assertSucceeds(
    teacherDb.collection("classrooms").where("teacherId", "==", TEACHER_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("classrooms").where("memberUids", "array-contains", ALICE_UID).get()
  );
  // Unfiltered query rejected
  await assertFails(aliceDb.collection("classrooms").get());

  // Bob is not a member and cannot read
  await assertFails(bobDb.collection("classrooms").doc("class_101").get());

  // Teacher assesses Alice's student progress (outside the app check)
  await assertSucceeds(
    teacherDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .doc(ALICE_UID)
      .set({
        studentUid: ALICE_UID,
        teacherId: TEACHER_UID,
        studentName: "Alice Schmidt",
        progressPercent: 85,
        completedOutsideApp: true,
        teacherNote: "Praktische Java-Aufgabe im Unterricht erfolgreich vorgeführt.",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Alice can read & list her own student progress
  await assertSucceeds(
    aliceDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .doc(ALICE_UID)
      .get()
  );
  await assertSucceeds(
    aliceDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .where("studentUid", "==", ALICE_UID)
      .get()
  );

  // Regression: before writing, the app looks up a progress doc by studentUid.
  // A teacher must additionally constrain by teacherId, otherwise the list rule
  // (teacherId == auth.uid || studentUid == auth.uid) cannot be proven.
  await assertFails(
    teacherDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .where("studentUid", "==", ALICE_UID)
      .limit(1)
      .get()
  );
  await assertSucceeds(
    teacherDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .where("studentUid", "==", ALICE_UID)
      .where("teacherId", "==", TEACHER_UID)
      .limit(1)
      .get()
  );

  // Teacher distributes a checklist (sharedDecks) to class_101
  await assertSucceeds(
    teacherDb
      .collection("classrooms")
      .doc("class_101")
      .collection("sharedDecks")
      .doc("deck_shared_1")
      .set({
        deckCloudId: "deck_shared_1",
        classId: "class_101",
        teacherId: TEACHER_UID,
        title: "Java Grundlagen Checkliste",
        subject: "Informatik",
        bricks: [
          {
            brickKey: "brick_1",
            title: "Schleifen",
            learningGoal: "Ich kann for- und while-Schleifen anwenden.",
            difficulty: 1,
            orderIndex: 1,
            brickType: "THEORY",
          },
        ],
        createdAt: now,
        updatedAt: new Date(Date.now() - 800),
      })
  );

  // Member student Alice can read/list sharedDecks, non-member Bob cannot, Alice cannot write sharedDecks
  await assertSucceeds(
    aliceDb.collection("classrooms").doc("class_101").collection("sharedDecks").get()
  );
  await assertFails(
    bobDb.collection("classrooms").doc("class_101").collection("sharedDecks").doc("deck_shared_1").get()
  );
  await assertFails(
    aliceDb
      .collection("classrooms")
      .doc("class_101")
      .collection("sharedDecks")
      .doc("deck_shared_2")
      .set({
        deckCloudId: "deck_shared_2",
        classId: "class_101",
        teacherId: TEACHER_UID,
        title: "Hack",
        subject: "Informatik",
        bricks: [],
        createdAt: now,
        updatedAt: now,
      })
  );

  // Alice updates her own brickStates (checking off a brick), cannot modify teacherNote
  await assertSucceeds(
    aliceDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .doc(ALICE_UID)
      .update({
        "brickStates.brick_1": {
          brickKey: "brick_1",
          deckCloudId: "deck_shared_1",
          status: "MASTERED",
          teacherReview: "NONE",
          updatedAt: Date.now(),
        },
        progressPercent: 100,
        updatedAt: new Date(Date.now() - 400),
      })
  );
  await assertFails(
    aliceDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .doc(ALICE_UID)
      .update({
        teacherNote: "Selbst gegeben",
        updatedAt: new Date(Date.now() - 300),
      })
  );

  // Reject self-promotion to admin without admin custom claim
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 425),
    })
  );

  // Admin custom claim allows creating/updating role: "admin"
  const adminDb = testEnv.authenticatedContext("admin_001", { role: "admin" }).firestore();
  await assertSucceeds(
    adminDb.collection("users").doc("admin_001").set({
      userId: "admin_001",
      displayName: "System Admin",
      email: "admin@school.de",
      role: "admin",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reading non-existent studentProgress doc by student owner succeeds safely
  await assertSucceeds(
    bobDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .doc(BOB_UID)
      .get()
  );

  // Teacher writes authoritative review to teacherReviews.brick_1 (REJECTED with feedback)
  await assertSucceeds(
    teacherDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .doc(ALICE_UID)
      .update({
        "teacherReviews.brick_1": {
          brickKey: "brick_1",
          deckCloudId: "deck_shared_1",
          status: "IN_PROGRESS",
          teacherReview: "REJECTED",
          teacherFeedback: "Bitte noch while-Schleife üben.",
          updatedAt: Date.now(),
        },
        progressPercent: 0,
        updatedAt: new Date(Date.now() - 200),
      })
  );

  // Teacher confirms brick_1 as MASTERED via teacherReviews without teacherFeedback
  await assertSucceeds(
    teacherDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .doc(ALICE_UID)
      .update({
        "teacherReviews.brick_1": {
          brickKey: "brick_1",
          deckCloudId: "deck_shared_1",
          status: "MASTERED",
          teacherReview: "CONFIRMED",
          updatedAt: Date.now(),
        },
        progressPercent: 100,
        updatedAt: new Date(Date.now() - 100),
      })
  );

  // Student Alice CANNOT forge teacherReviews on update
  await assertFails(
    aliceDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .doc(ALICE_UID)
      .update({
        "teacherReviews.brick_1": {
          brickKey: "brick_1",
          deckCloudId: "deck_shared_1",
          status: "MASTERED",
          teacherReview: "CONFIRMED",
          updatedAt: Date.now(),
        },
        updatedAt: new Date(Date.now() - 50),
      })
  );

  // Already-enrolled Alice CANNOT inject Bob into classroom memberUids
  await assertFails(
    aliceDb.collection("classrooms").doc("class_101").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 40),
    })
  );

  // Non-member Bob CANNOT create studentProgress directly in class_101
  await assertFails(
    bobDb
      .collection("classrooms")
      .doc("class_101")
      .collection("studentProgress")
      .doc(BOB_UID)
      .set({
        studentUid: BOB_UID,
        teacherId: TEACHER_UID,
        studentName: "Bob",
        progressPercent: 100,
        completedOutsideApp: true,
        teacherNote: "Gefälscht",
        updatedAt: new Date(Date.now() - 30),
      })
  );

  // Admin-only claim cannot create teacher classrooms or orphan join codes
  await assertFails(
    adminDb.collection("classrooms").doc("class_admin_fake").set({
      classId: "class_admin_fake",
      teacherId: "admin_001",
      teacherName: "Admin",
      name: "Admin Fake Class",
      subject: "Informatik",
      joinCode: "ADM-999",
      memberUids: [],
      createdAt: new Date(Date.now() - 20),
      updatedAt: new Date(Date.now() - 20),
    })
  );
  await assertFails(
    teacherDb.collection("classroomCodes").doc("ORPHAN-1").set({
      joinCode: "ORPHAN-1",
      classId: "nonexistent_class",
      teacherId: TEACHER_UID,
      name: "Orphan",
      subject: "Informatik",
      createdAt: new Date(Date.now() - 10),
    })
  );
});
