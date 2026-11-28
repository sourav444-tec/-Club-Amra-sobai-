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
const ADMIN_UID = "admin_sourav";
const ADMIN_EMAIL = "souravsanyal58231@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("members").where("visibility", "==", "club").get());
  await assertFails(unauthDb.collection("events").where("visibility", "==", "club").get());
  await assertFails(unauthDb.collection("club_spots").where("visibility", "==", "club").get());
  await assertFails(unauthDb.collection("gallery_items").where("visibility", "==", "club").get());
  await assertFails(unauthDb.collection("member_requests").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("event_registrations").where("userId", "==", ALICE_UID).get());
  await assertFails(
    unauthDb.collection("member_requests").doc(ALICE_UID).set({
      userId: ALICE_UID,
      applicantName: "Alice",
      applicantEmail: "alice@example.com",
      circle: "Music & Dance",
      specialty: "Sitar",
      motivation: "Excited to collaborate",
      status: "pending",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Email spoofing attack with unverified email is rejected for admin operations", async () => {
  const spoofDb = spoofedAdminContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    spoofDb.collection("club_spots").doc("spot_1").set({
      name: "Fake Spot",
      category: "Studio",
      address: "123 Fake St",
      description: "Attempted spoof",
      meetingSchedule: "Fridays",
      latitude: 37.77,
      longitude: -122.41,
      capacity: 30,
      amenities: ["Wi-Fi"],
      visibility: "club",
      createdBy: "spoof_uid",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Member requests: self-submission, PII isolation, and admin approval", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const admDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);

  // Alice cannot submit with status 'approved' or ghost field
  await assertFails(
    aliceDb.collection("member_requests").doc(ALICE_UID).set({
      userId: ALICE_UID,
      applicantName: "Alice",
      applicantEmail: "alice@example.com",
      circle: "Crafts & Arts",
      specialty: "Pottery",
      motivation: "Want to join the clay workshop.",
      status: "approved",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice submits valid pending request
  await assertSucceeds(
    aliceDb.collection("member_requests").doc(ALICE_UID).set({
      userId: ALICE_UID,
      applicantName: "Alice Chen",
      applicantEmail: "alice@example.com",
      circle: "Crafts & Arts",
      specialty: "Block Printing",
      motivation: "I love traditional textile crafts and community workshops.",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can query her own request; Bob cannot read or list Alice's PII request
  await assertSucceeds(aliceDb.collection("member_requests").where("userId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("member_requests").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("member_requests").get());

  // Alice cannot self-approve
  await assertFails(
    aliceDb.collection("member_requests").doc(ALICE_UID).update({
      status: "approved",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can list all requests, approve Alice, and add Alice to members directory
  await assertSucceeds(admDb.collection("member_requests").get());
  await assertSucceeds(
    admDb.collection("member_requests").doc(ALICE_UID).update({
      status: "approved",
      adminNote: "Welcome to MosaicClub!",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    admDb.collection("members").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Chen",
      circle: "Crafts & Arts",
      roleTitle: "Member",
      specialty: "Block Printing",
      bio: "Textile craft enthusiast",
      cityArea: "Arts District",
      visibility: "club",
      status: "active",
      joinedAt: now,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Members directory: query alignment, role escalation block, and self-bio update", async () => {
  const admDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    admDb.collection("members").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Chen",
      circle: "Crafts & Arts",
      roleTitle: "Member",
      specialty: "Block Printing",
      bio: "Initial bio",
      cityArea: "Midtown",
      visibility: "club",
      status: "active",
      joinedAt: now,
      updatedAt: now,
    })
  );

  // Aligned query succeeds; unfiltered query fails
  await assertSucceeds(aliceDb.collection("members").where("visibility", "==", "club").get());
  await assertFails(aliceDb.collection("members").get());

  // Alice can update her own bio/specialty, NOT roleTitle
  await assertSucceeds(
    aliceDb.collection("members").doc(ALICE_UID).update({
      bio: "Updated textile artist bio",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("members").doc(ALICE_UID).update({
      roleTitle: "President",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Club spots, events, and atomic event registrations", async () => {
  const admDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Admin creates spot
  await assertSucceeds(
    admDb.collection("club_spots").doc("spot_courtyard").set({
      name: "Lotus Courtyard Pavilion",
      category: "Pavilion",
      address: "420 Heritage Way",
      description: "Open-air courtyard with lantern canopy and acoustic stage.",
      meetingSchedule: "Thu & Sat · 6:00 PM",
      latitude: 37.7749,
      longitude: -122.4194,
      capacity: 60,
      amenities: ["Stage", "Tea Bar", "Lanterns"],
      visibility: "club",
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin cannot create event pointing to non-existent spot
  await assertFails(
    admDb.collection("events").doc("event_bad").set({
      title: "Orphan Event",
      category: "Music",
      description: "Should fail without valid spotId",
      spotId: "missing_spot",
      spotName: "Nowhere",
      hostName: "Admin",
      eventDateMillis: Date.now() + 86400000,
      dateLabel: "Tomorrow",
      capacity: 20,
      registeredCount: 0,
      status: "upcoming",
      visibility: "club",
      coverKey: "folk_night",
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin creates valid event
  await assertSucceeds(
    admDb.collection("events").doc("event_folk").set({
      title: "Autumn Folk & Oud Evening",
      category: "Music & Dance",
      description: "Acoustic ensemble and storytelling under courtyard lanterns.",
      spotId: "spot_courtyard",
      spotName: "Lotus Courtyard Pavilion",
      hostName: "Sourav Sanyal",
      eventDateMillis: Date.now() + 86400000,
      dateLabel: "Sat, Dec 12 · 6:30 PM",
      capacity: 40,
      registeredCount: 0,
      status: "upcoming",
      visibility: "club",
      coverKey: "folk_night",
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Member cannot directly inflate registeredCount without registration doc
  await assertFails(
    aliceDb.collection("events").doc("event_folk").update({
      registeredCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Atomic batch registration succeeds
  const regBatch = aliceDb.batch();
  const regRef = aliceDb.collection("event_registrations").doc(`event_folk_${ALICE_UID}`);
  const evtRef = aliceDb.collection("events").doc("event_folk");
  regBatch.set(regRef, {
    eventId: "event_folk",
    eventTitle: "Autumn Folk & Oud Evening",
    userId: ALICE_UID,
    attendeeName: "Alice Chen",
    attendeeEmail: "alice@example.com",
    guestCount: 1,
    status: "registered",
    createdAt: new Date(Date.now() - 1000),
    updatedAt: new Date(Date.now() - 1000),
  });
  regBatch.update(evtRef, {
    registeredCount: 1,
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(regBatch.commit());

  // Bob cannot read Alice's registration (PII)
  await assertFails(bobDb.collection("event_registrations").doc(`event_folk_${ALICE_UID}`).get());
  await assertFails(bobDb.collection("event_registrations").get());

  // Admin can list registrations and check Alice in
  await assertSucceeds(admDb.collection("event_registrations").where("eventId", "==", "event_folk").get());
  await assertSucceeds(
    admDb.collection("event_registrations").doc(`event_folk_${ALICE_UID}`).update({
      status: "checked_in",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Gallery items: aligned queries, uploads, and ownership on delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const admDb = adminContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("gallery_items").doc("gal_1").set({
      title: "Lantern Solo",
      caption: "Opening oud piece at the autumn gathering.",
      mediaType: "photo",
      mediaKey: "folk_night",
      mediaUrl: "",
      eventTitle: "Summer Courtyard Night",
      activityDate: "Oct 18, 2026",
      photographerName: "Alice Chen",
      durationLabel: "",
      visibility: "club",
      uploadedBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Aligned list succeeds; unfiltered fails
  await assertSucceeds(bobDb.collection("gallery_items").where("visibility", "==", "club").get());
  await assertFails(bobDb.collection("gallery_items").get());

  // Bob cannot delete Alice's photo; Admin can
  await assertFails(bobDb.collection("gallery_items").doc("gal_1").delete());
  await assertSucceeds(admDb.collection("gallery_items").doc("gal_1").delete());
});
