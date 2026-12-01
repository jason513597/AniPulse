const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCLOUD_PROJECT || process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const SAMPLE_HASH = "a94a8fe5ccb19ba61c4c0873d391e987982fbbd3";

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

test("Unauthenticated user: cannot read or write bookmarks or feeds", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("feeds").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc(SAMPLE_HASH).set({
      userId: ALICE_UID,
      infoHash: SAMPLE_HASH,
      title: "Ubuntu 24.04 LTS",
      magnetUri: `magnet:?xt=urn:btih:${SAMPLE_HASH}`,
      sizeBytes: 5000000000,
      category: "軟體",
      sourceName: "Ubuntu",
      tag: "待下載",
      fileCount: 1,
      trackers: ["https://torrent.ubuntu.com/announce"],
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: valid bookmark create, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const bookmarkRef = aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc(SAMPLE_HASH);

  await assertSucceeds(
    bookmarkRef.set({
      userId: ALICE_UID,
      infoHash: SAMPLE_HASH,
      title: "Ubuntu 24.04.1 Desktop ISO",
      magnetUri: `magnet:?xt=urn:btih:${SAMPLE_HASH}&dn=ubuntu`,
      torrentUrl: "https://releases.ubuntu.com/24.04/ubuntu.torrent",
      sizeBytes: 6123456789,
      category: "開源軟體",
      sourceName: "Internet Archive",
      tag: "系統映像",
      notes: "LTS release",
      fileCount: 2,
      trackers: ["udp://tracker.opentrackr.org:1337/announce"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update on mutable fields only
  await assertSucceeds(
    bookmarkRef.update({
      tag: "已完成",
      notes: "Verified SHA256",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List query matching Kotlin CloudSyncRepository
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").get()
  );

  // Reject immutable createdAt modification
  await assertFails(
    bookmarkRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject Ghost field / @DocumentId `id` key injection on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("otherhash123").set({
      id: "otherhash123",
      userId: ALICE_UID,
      infoHash: "otherhash123",
      title: "Ghost ID",
      magnetUri: "magnet:?xt=urn:btih:otherhash123",
      sizeBytes: 1024,
      category: "軟體",
      sourceName: "Local",
      tag: "待下載",
      fileCount: 1,
      trackers: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("futurehash123").set({
      userId: ALICE_UID,
      infoHash: "futurehash123",
      title: "Future timestamp",
      magnetUri: "magnet:?xt=urn:btih:futurehash123",
      sizeBytes: 1024,
      category: "軟體",
      sourceName: "Local",
      tag: "待下載",
      fileCount: 1,
      trackers: [],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(bookmarkRef.delete());
});

test("Authenticated owner: valid feed create, toggle enabled, and list succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const feedRef = aliceDb.collection("users").doc(ALICE_UID).collection("feeds").doc("feed_ubuntu_1");

  await assertSucceeds(
    feedRef.set({
      userId: ALICE_UID,
      name: "Ubuntu Torrents",
      url: "https://torrent.ubuntu.com/rss",
      feedType: "RSS",
      enabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    feedRef.update({
      enabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("feeds").get()
  );

  // Reject invalid feedType enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("feeds").doc("feed_bad").set({
      userId: ALICE_UID,
      name: "Bad Feed",
      url: "https://example.com/feed",
      feedType: "INVALID_TYPE",
      enabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user isolation: Alice cannot read, list, write, or delete Bob's data", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).collection("bookmarks").doc(SAMPLE_HASH).set({
      userId: BOB_UID,
      infoHash: SAMPLE_HASH,
      title: "Bob Archive",
      magnetUri: `magnet:?xt=urn:btih:${SAMPLE_HASH}`,
      sizeBytes: 2048,
      category: "影音",
      sourceName: "Local",
      tag: "收藏",
      fileCount: 1,
      trackers: [],
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("users").doc(BOB_UID).collection("feeds").doc("bob_feed").set({
      userId: BOB_UID,
      name: "Bob Feed",
      url: "https://example.org/rss.xml",
      feedType: "TORZNAB",
      enabled: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("bookmarks").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("bookmarks").doc(SAMPLE_HASH).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("bookmarks").doc(SAMPLE_HASH).update({ tag: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("bookmarks").doc(SAMPLE_HASH).delete());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("feeds").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("feeds").doc("bob_feed").delete());
});
