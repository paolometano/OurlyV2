const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";
const CAROL_UID = "carol_uid_303";
const SPACE_ID = "space_pair_01";
const INVITE_CODE = "OUR42A";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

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

async function seedPairedSpace() {
  const now = pastTime(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("inviteCodes").doc(INVITE_CODE).set({
      spaceId: SPACE_ID,
      creatorUid: ALICE_UID,
      status: "claimed",
      createdAt: now,
    });
    await db.collection("spaces").doc(SPACE_ID).set({
      creatorUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      inviteCode: INVITE_CODE,
      spaceName: "Alice & Bob",
      relationshipStartDate: "2022-06-15",
      streakCount: 7,
      lastCheckInDate: "2026-12-13",
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      memberAvatars: {},
      memberMoods: { [ALICE_UID]: "Warm" },
      memberLocations: {},
      createdAt: now,
      updatedAt: now,
    });
  });
}

test("Unauthenticated users are denied across all collections", async () => {
  await seedPairedSpace();
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("inviteCodes").doc(INVITE_CODE).get());
  await assertFails(unauth.collection("spaces").doc(SPACE_ID).get());
  await assertFails(unauth.collection("spaces").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(
    unauth.collection("spaces").doc(SPACE_ID).collection("messages").doc("m1").set({
      memberUids: [ALICE_UID, BOB_UID],
      senderUid: ALICE_UID,
      senderName: "Alice",
      text: "Hello",
      reactions: {},
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );
});

test("User profile CRUD enforces owner-only access, no listing, and rejects shadow fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      notificationsEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Shadow field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(1000),
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice M.",
      activeSpaceId: SPACE_ID,
      updatedAt: pastTime(1000),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future Alice",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user read & listing denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());
});

test("Space creation, invite code lookup, and second partner join flow succeed while third party is blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const created = pastTime(8000);

  await assertSucceeds(
    aliceDb.collection("spaces").doc(SPACE_ID).set({
      creatorUid: ALICE_UID,
      memberUids: [ALICE_UID],
      inviteCode: INVITE_CODE,
      spaceName: "Our Space",
      relationshipStartDate: "2024-02-14",
      streakCount: 1,
      memberNames: { [ALICE_UID]: "Alice" },
      memberAvatars: {},
      memberMoods: {},
      memberLocations: {},
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("inviteCodes").doc(INVITE_CODE).set({
      spaceId: SPACE_ID,
      creatorUid: ALICE_UID,
      status: "open",
      createdAt: created,
    })
  );

  // Invite codes cannot be listed/scraped
  await assertFails(bobDb.collection("inviteCodes").get());

  // Bob looks up the exact 6-char code and joins
  await assertSucceeds(bobDb.collection("inviteCodes").doc(INVITE_CODE).get());
  await assertSucceeds(
    bobDb.collection("spaces").doc(SPACE_ID).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      updatedAt: pastTime(2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("inviteCodes").doc(INVITE_CODE).update({ status: "claimed" })
  );

  // Bob can now read the space and list via memberUids filter
  await assertSucceeds(bobDb.collection("spaces").doc(SPACE_ID).get());
  await assertSucceeds(bobDb.collection("spaces").where("memberUids", "array-contains", BOB_UID).get());

  // Unfiltered list on spaces is rejected
  await assertFails(bobDb.collection("spaces").get());

  // Third party Carol cannot read or join an already full 2-partner space
  await assertFails(carolDb.collection("spaces").doc(SPACE_ID).get());
  await assertFails(
    carolDb.collection("spaces").doc(SPACE_ID).update({
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      updatedAt: pastTime(500),
    })
  );
});

test("Shared chat messages support Kotlin payloads, reactions, sender-only delete, and block outsiders", async () => {
  await seedPairedSpace();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const created = pastTime(5000);

  const msgRef = aliceDb.collection("spaces").doc(SPACE_ID).collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      memberUids: [ALICE_UID, BOB_UID],
      senderUid: ALICE_UID,
      senderName: "Alice",
      text: "Good evening!",
      reactions: {},
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob can react to Alice's message
  await assertSucceeds(
    bobDb.collection("spaces").doc(SPACE_ID).collection("messages").doc("msg_1").update({
      reactions: { [BOB_UID]: "❤️" },
      updatedAt: pastTime(1000),
    })
  );

  // Bob cannot edit Alice's text or delete Alice's message
  await assertFails(
    bobDb.collection("spaces").doc(SPACE_ID).collection("messages").doc("msg_1").update({
      text: "Altered",
      updatedAt: pastTime(1000),
    })
  );
  await assertFails(
    bobDb.collection("spaces").doc(SPACE_ID).collection("messages").doc("msg_1").delete()
  );

  // Filtered query matches Kotlin repository; unfiltered fails
  await assertSucceeds(
    bobDb.collection("spaces").doc(SPACE_ID).collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    bobDb.collection("spaces").doc(SPACE_ID).collection("messages").get()
  );

  // Outsider Carol cannot read or write
  await assertFails(
    carolDb.collection("spaces").doc(SPACE_ID).collection("messages").doc("msg_1").get()
  );

  // Alice can delete her own message
  await assertSucceeds(msgRef.delete());
});

test("Plans, Notes, Memories, Anniversaries, Activities, and Notifications enforce parity and isolation", async () => {
  await seedPairedSpace();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const created = pastTime(5000);
  const spaceRef = aliceDb.collection("spaces").doc(SPACE_ID);

  // Plan
  await assertSucceeds(
    spaceRef.collection("plans").doc("plan_1").set({
      memberUids: [ALICE_UID, BOB_UID],
      title: "Sunday Coffee Walk",
      description: "Try the new bakery",
      scheduledDate: "2026-12-20",
      scheduledTime: "10:00 AM",
      location: "Old Town",
      category: "date",
      completed: false,
      createdBy: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    bobDb.collection("spaces").doc(SPACE_ID).collection("plans").doc("plan_1").update({
      completed: true,
      updatedAt: pastTime(1000),
    })
  );

  // Note
  await assertSucceeds(
    spaceRef.collection("notes").doc("note_1").set({
      memberUids: [ALICE_UID, BOB_UID],
      title: "Little reminder",
      content: "Proud of you this week.",
      tint: "blush",
      pinned: true,
      authorUid: ALICE_UID,
      authorName: "Alice",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Memory
  await assertSucceeds(
    spaceRef.collection("memories").doc("mem_1").set({
      memberUids: [ALICE_UID, BOB_UID],
      title: "Sunset by the Pier",
      story: "We stayed until the lights came on.",
      dateLabel: "2026-11-18",
      location: "Dumaguete Boulevard",
      favorite: true,
      authorUid: ALICE_UID,
      authorName: "Alice",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Anniversary
  await assertSucceeds(
    spaceRef.collection("anniversaries").doc("anniv_1").set({
      memberUids: [ALICE_UID, BOB_UID],
      title: "Monthsary",
      dateIso: "2022-06-15",
      recurrence: "monthly",
      note: "Every 15th",
      createdBy: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Activity
  await assertSucceeds(
    spaceRef.collection("activities").doc("act_1").set({
      memberUids: [ALICE_UID, BOB_UID],
      title: "Watch Past Lives together",
      category: "watch",
      completed: false,
      suggestedBy: "Alice",
      createdBy: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Notification
  await assertSucceeds(
    spaceRef.collection("notifications").doc("notif_1").set({
      memberUids: [ALICE_UID, BOB_UID],
      type: "nudge",
      title: "Warm nudge from Alice",
      body: "Thinking of you",
      actorUid: ALICE_UID,
      actorName: "Alice",
      readByUids: [ALICE_UID],
      createdAt: created,
    })
  );
  await assertSucceeds(
    bobDb.collection("spaces").doc(SPACE_ID).collection("notifications").doc("notif_1").update({
      readByUids: [ALICE_UID, BOB_UID],
    })
  );

  // Filtered queries succeed for Bob; Carol is blocked
  for (const col of ["plans", "notes", "memories", "anniversaries", "activities", "notifications"]) {
    await assertSucceeds(
      bobDb.collection("spaces").doc(SPACE_ID).collection(col)
        .where("memberUids", "array-contains", BOB_UID).get()
    );
    await assertFails(
      carolDb.collection("spaces").doc(SPACE_ID).collection(col)
        .where("memberUids", "array-contains", ALICE_UID).get()
    );
  }
});
