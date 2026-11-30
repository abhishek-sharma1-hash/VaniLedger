const { describe, it, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "shopkeepers-voice-ledger";
const OWNER_UID = "shopkeeper_ramesh_01";
const OTHER_UID = "shopkeeper_suresh_02";

let testEnv;

function getServerTimestamp(db) {
  const fv = db?.app?.firebase_?.firestore?.FieldValue;
  return fv ? fv.serverTimestamp() : new Date(Date.now() - 1000);
}

function validProfilePayload(db, uid = OWNER_UID, photo = "") {
  return {
    userId: uid,
    fullName: "Ramesh Agarwal",
    username: "ramesh_kirana",
    email: "ramesh@kirana.in",
    phoneNumber: "9876543210",
    dateOfBirth: "15/08/1988",
    authProvider: "Email",
    storeName: "Shree Ganesh Kirana Store",
    storeCategory: "Kirana & Grocery",
    storeAddress: "Shop 12, Main Market Road",
    storeCity: "Jaipur",
    upiId: "ganeshkirana@okaxis",
    gstin: "",
    profilePhotoBase64: photo,
    createdAt: getServerTimestamp(db),
    updatedAt: getServerTimestamp(db),
  };
}

function validTransactionPayload(db, uid = OWNER_UID) {
  return {
    userId: uid,
    customerName: "Ramesh Kumar",
    customerPhone: "9876543210",
    amount: 180.0,
    type: "CREDIT",
    itemsNote: "2 kg atta aur 1 packet doodh",
    reminderSent: false,
    timestampMillis: Date.now(),
    createdAt: getServerTimestamp(db),
    updatedAt: getServerTimestamp(db),
  };
}

function validInventoryPayload(db, uid = OWNER_UID, expiryMillis = Date.now() + 86400000 * 5) {
  return {
    userId: uid,
    name: "Aashirvaad Atta",
    aliases: "atta, flour, aata",
    category: "Grains & Flour",
    quantity: 25.0,
    unit: "kg",
    unitPrice: 45.0,
    lowStockThreshold: 5.0,
    expiryDateMillis: expiryMillis,
    createdAt: getServerTimestamp(db),
    updatedAt: getServerTimestamp(db),
  };
}

function validCustomerPayload(db, uid = OWNER_UID) {
  return {
    userId: uid,
    name: "Ramesh Kumar",
    phone: "9876543210",
    address: "Gali No. 4, Gandhi Nagar",
    notes: "Monthly settlement on 1st",
    createdAt: getServerTimestamp(db),
    updatedAt: getServerTimestamp(db),
  };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync("firestore.rules", "utf8"),
      host: "127.0.0.1",
      port: 8085,
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv.cleanup();
});

describe("Global Default Deny & Unauthenticated Access", () => {
  it("denies access to unknown collections even when signed in", async () => {
    const db = testEnv.authenticatedContext(OWNER_UID).firestore();
    await assertFails(db.doc("admin_panel/config").set({ role: "admin" }));
    await assertFails(db.doc("admin_panel/config").get());
  });

  it("denies all unauthenticated reads and writes", async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore();
    await assertFails(anonDb.doc(`users/${OWNER_UID}`).get());
    await assertFails(anonDb.doc(`users/${OWNER_UID}`).set(validProfilePayload(anonDb)));
    await assertFails(anonDb.collection(`users/${OWNER_UID}/transactions`).get());
    await assertFails(anonDb.collection(`users/${OWNER_UID}/inventory`).get());
    await assertFails(anonDb.collection(`users/${OWNER_UID}/customers`).get());
  });
});

describe("/users/{userId} Profile & Photo Rules", () => {
  it("allows owner to create, read, update profile details, update profilePhotoBase64, and delete account doc", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const ref = ownerDb.doc(`users/${OWNER_UID}`);

    await assertSucceeds(ref.set(validProfilePayload(ownerDb)));
    await assertSucceeds(ref.get());

    // Partial photo-only update matching FirestoreSyncRepository.updateProfilePhoto
    await assertSucceeds(
      ref.update({
        profilePhotoBase64: "data_base64_compact_thumbnail_sample",
        updatedAt: getServerTimestamp(ownerDb),
      })
    );

    await assertSucceeds(
      ref.update({
        fullName: "Ramesh K. Agarwal",
        storeName: "Shree Ganesh Super Kirana",
        upiId: "ganeshsuper@okaxis",
        updatedAt: getServerTimestamp(ownerDb),
      })
    );

    await assertSucceeds(ref.delete());
  });

  it("blocks oversized profilePhotoBase64 (> 150,000 chars)", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const ref = ownerDb.doc(`users/${OWNER_UID}`);
    const hugePhoto = "A".repeat(150001);

    await assertFails(ref.set(validProfilePayload(ownerDb, OWNER_UID, hugePhoto)));
  });

  it("blocks listing /users collection to prevent user enumeration", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    await assertSucceeds(ownerDb.doc(`users/${OWNER_UID}`).set(validProfilePayload(ownerDb)));
    await assertFails(ownerDb.collection("users").get());
  });

  it("blocks cross-user read, write, and delete", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

    await assertSucceeds(ownerDb.doc(`users/${OWNER_UID}`).set(validProfilePayload(ownerDb)));
    await assertFails(otherDb.doc(`users/${OWNER_UID}`).get());
    await assertFails(
      otherDb.doc(`users/${OWNER_UID}`).update({
        storeName: "Hacked",
        updatedAt: getServerTimestamp(otherDb),
      })
    );
    await assertFails(otherDb.doc(`users/${OWNER_UID}`).delete());
  });

  it("blocks ghost fields, immutable createdAt/userId tampering, and future timestamps", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const ref = ownerDb.doc(`users/${OWNER_UID}`);

    await assertFails(ref.set({ ...validProfilePayload(ownerDb), isAdmin: true }));

    const futureDate = new Date(Date.now() + 10 * 60 * 1000);
    await assertFails(ref.set({ ...validProfilePayload(ownerDb), createdAt: futureDate }));

    await assertSucceeds(ref.set(validProfilePayload(ownerDb)));

    await assertFails(
      ref.update({
        createdAt: new Date(Date.now() - 60000),
        updatedAt: getServerTimestamp(ownerDb),
      })
    );

    await assertFails(
      ref.update({
        authProvider: "Google",
        updatedAt: getServerTimestamp(ownerDb),
      })
    );
    await assertFails(
      ref.update({
        role: "admin",
        updatedAt: getServerTimestamp(ownerDb),
      })
    );
  });
});

describe("/users/{userId}/customers/{customerId} Rules", () => {
  it("allows owner full CRUD on customer profiles and cross-transaction rename sync", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const custRef = ownerDb.doc(`users/${OWNER_UID}/customers/cust-ramesh-01`);
    const txRef = ownerDb.doc(`users/${OWNER_UID}/transactions/tx-ramesh-01`);

    await assertSucceeds(custRef.set(validCustomerPayload(ownerDb)));
    await assertSucceeds(ownerDb.collection(`users/${OWNER_UID}/customers`).get());

    await assertSucceeds(
      custRef.update({
        name: "Ramesh Kumar Sharma",
        phone: "9988776655",
        address: "New Market, Jaipur",
        notes: "Regular buyer",
        updatedAt: getServerTimestamp(ownerDb),
      })
    );

    // Verify customer name/phone rename sync across transactions
    await assertSucceeds(txRef.set(validTransactionPayload(ownerDb)));
    await assertSucceeds(
      txRef.update({
        customerName: "Ramesh Kumar Sharma",
        customerPhone: "9988776655",
        updatedAt: getServerTimestamp(ownerDb),
      })
    );

    await assertSucceeds(custRef.delete());
  });

  it("blocks invalid customer names, ghost fields, immutable tampering, and cross-user access", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
    const custRef = ownerDb.doc(`users/${OWNER_UID}/customers/cust-02`);

    // Empty name denied
    await assertFails(custRef.set({ ...validCustomerPayload(ownerDb), name: "" }));

    // Ghost field denied
    await assertFails(custRef.set({ ...validCustomerPayload(ownerDb), balance: 999 }));

    // Valid create
    await assertSucceeds(custRef.set(validCustomerPayload(ownerDb)));

    // Tamper createdAt denied
    await assertFails(
      custRef.update({
        name: "Tampered",
        createdAt: new Date(Date.now() - 60000),
        updatedAt: getServerTimestamp(ownerDb),
      })
    );

    // Cross-user access denied
    await assertFails(otherDb.doc(`users/${OWNER_UID}/customers/cust-02`).get());
    await assertFails(otherDb.collection(`users/${OWNER_UID}/customers`).get());
    await assertFails(otherDb.doc(`users/${OWNER_UID}/customers/cust-02`).delete());
  });
});

describe("/users/{userId}/transactions/{transactionId} Rules", () => {
  it("allows owner CRUD, ordered list query, and reminder status update", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const txRef = ownerDb.doc(`users/${OWNER_UID}/transactions/tx-uuid-001`);

    await assertSucceeds(txRef.set(validTransactionPayload(ownerDb)));

    await assertSucceeds(
      ownerDb
        .collection(`users/${OWNER_UID}/transactions`)
        .orderBy("timestampMillis", "desc")
        .get()
    );

    await assertSucceeds(
      txRef.update({
        reminderSent: true,
        customerPhone: "9876543210",
        updatedAt: getServerTimestamp(ownerDb),
      })
    );

    await assertSucceeds(txRef.delete());
  });

  it("blocks invalid amounts, invalid types, ghost fields, and cross-user access", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

    await assertFails(
      ownerDb.doc(`users/${OWNER_UID}/transactions/tx-neg`).set({
        ...validTransactionPayload(ownerDb),
        amount: -50,
      })
    );

    await assertFails(
      ownerDb.doc(`users/${OWNER_UID}/transactions/tx-badtype`).set({
        ...validTransactionPayload(ownerDb),
        type: "TRANSFER",
      })
    );

    await assertFails(
      ownerDb.doc(`users/${OWNER_UID}/transactions/tx-ghost`).set({
        ...validTransactionPayload(ownerDb),
        id: "tx-ghost",
      })
    );

    const validRef = ownerDb.doc(`users/${OWNER_UID}/transactions/tx-valid-1`);
    await assertSucceeds(validRef.set(validTransactionPayload(ownerDb)));

    await assertFails(otherDb.doc(`users/${OWNER_UID}/transactions/tx-valid-1`).get());
    await assertFails(otherDb.collection(`users/${OWNER_UID}/transactions`).get());
    await assertFails(otherDb.doc(`users/${OWNER_UID}/transactions/tx-valid-1`).delete());

    await assertFails(
      validRef.update({
        reminderSent: true,
        createdAt: new Date(Date.now() - 60000),
        updatedAt: getServerTimestamp(ownerDb),
      })
    );
  });
});

describe("/users/{userId}/inventory/{itemId} & Atomic Batch Deduction Rules", () => {
  it("allows owner inventory CRUD, null expiry clearing, and atomic transaction + stock deduction batch", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const invRef = ownerDb.doc(`users/${OWNER_UID}/inventory/inv-atta-001`);

    await assertSucceeds(invRef.set(validInventoryPayload(ownerDb)));
    await assertSucceeds(
      ownerDb
        .doc(`users/${OWNER_UID}/inventory/inv-sugar-002`)
        .set(validInventoryPayload(ownerDb, OWNER_UID, null))
    );
    await assertSucceeds(ownerDb.collection(`users/${OWNER_UID}/inventory`).get());

    const batch = ownerDb.batch();
    const txRef = ownerDb.doc(`users/${OWNER_UID}/transactions/tx-batch-001`);
    batch.set(txRef, validTransactionPayload(ownerDb));
    batch.update(invRef, {
      quantity: 23.0,
      updatedAt: getServerTimestamp(ownerDb),
    });
    await assertSucceeds(batch.commit());

    await assertSucceeds(
      invRef.update({
        name: "Aashirvaad Shudh Atta",
        aliases: "atta, flour",
        category: "Grains & Flour",
        quantity: 20.0,
        unit: "kg",
        unitPrice: 48.0,
        lowStockThreshold: 5.0,
        expiryDateMillis: null,
        updatedAt: getServerTimestamp(ownerDb),
      })
    );

    await assertSucceeds(invRef.delete());
  });

  it("blocks negative quantities, ghost fields, and cross-user inventory access", async () => {
    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
    const invRef = ownerDb.doc(`users/${OWNER_UID}/inventory/inv-milk-001`);

    await assertFails(invRef.set({ ...validInventoryPayload(ownerDb), quantity: -5.0 }));
    await assertFails(invRef.set({ ...validInventoryPayload(ownerDb), extraField: "injected" }));
    await assertSucceeds(invRef.set(validInventoryPayload(ownerDb)));

    await assertFails(
      invRef.update({
        quantity: -1.0,
        updatedAt: getServerTimestamp(ownerDb),
      })
    );

    await assertFails(otherDb.doc(`users/${OWNER_UID}/inventory/inv-milk-001`).get());
    await assertFails(
      otherDb.doc(`users/${OWNER_UID}/inventory/inv-milk-001`).update({
        quantity: 0.0,
        updatedAt: getServerTimestamp(otherDb),
      })
    );
    await assertFails(otherDb.doc(`users/${OWNER_UID}/inventory/inv-milk-001`).delete());
  });
});
