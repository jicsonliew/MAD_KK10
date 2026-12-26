import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test, { after, before } from "node:test";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import { collection, doc, getDoc, getDocs, onSnapshot, setDoc, updateDoc } from "firebase/firestore";

const projectId = "demo-um-floodwatch";
let testEnvironment;

before(async () => {
  testEnvironment = await initializeTestEnvironment({
    projectId,
    firestore: {
      host: "127.0.0.1",
      port: 8080,
      rules: await readFile(new URL("../firestore.rules", import.meta.url), "utf8"),
    },
  });
});

after(async () => {
  await testEnvironment?.cleanup();
});

function reportDocument(reportId, reporterUid, additions = {}) {
  const timestamp = new Date();
  return {
    reportId,
    zoneId: "zone_fsktm",
    zoneName: "FSKTM",
    reporterUid,
    reporterName: "Aiman Hakim",
    reporterBadge: "Student • FSKTM",
    hazardType: "FLOOD",
    waterDepthLevel: "ANKLE_DEEP",
    estimatedDepthCm: 18,
    severity: "UNSAFE",
    description: "Water across the lower walkway",
    photoAvailable: false,
    photoIsDeviceLocal: true,
    aiVerified: false,
    aiVerificationSource: "UNVERIFIED",
    aiConfidencePercent: 0,
    aiVerificationSummary: "No server-side AI verification is configured.",
    createdAt: timestamp,
    lastVerifiedAt: timestamp,
    ...additions,
  };
}

function waitForSnapshot(reference, matches, timeoutMs = 5_000) {
  return new Promise((resolve, reject) => {
    const timeout = setTimeout(() => {
      unsubscribe();
      reject(new Error("Timed out waiting for the Firestore emulator snapshot"));
    }, timeoutMs);
    const unsubscribe = onSnapshot(reference, (snapshot) => {
      if (!matches(snapshot)) return;
      clearTimeout(timeout);
      unsubscribe();
      resolve(snapshot);
    }, (error) => {
      clearTimeout(timeout);
      unsubscribe();
      reject(error);
    });
  });
}

test("public can read campus reference data while writes are denied", async () => {
  const guest = testEnvironment.unauthenticatedContext().firestore();
  await assertSucceeds(getDoc(doc(guest, "campus_zones", "zone_fsktm")));
  await assertFails(setDoc(doc(guest, "campus_zones", "fake"), { name: "Fake" }));
});

test("guests and unverified UM accounts cannot publish reports", async () => {
  const report = reportDocument("guest-report", "guest");
  const guest = testEnvironment.unauthenticatedContext().firestore();
  const unverified = testEnvironment.authenticatedContext("student-1", {
    email: "aiman@siswa.um.edu.my",
    email_verified: false,
  }).firestore();
  await assertFails(setDoc(doc(guest, "reports", report.reportId), report));
  await assertFails(setDoc(doc(unverified, "reports", report.reportId), report));
});

test("verified UM user can publish a minimal report without private data", async () => {
  const uid = "student-verified";
  const db = testEnvironment.authenticatedContext(uid, {
    email: "aiman@siswa.um.edu.my",
    email_verified: true,
  }).firestore();
  const report = reportDocument("verified-report", uid);
  await assertSucceeds(setDoc(doc(db, "reports", report.reportId), report));
  await assertFails(setDoc(
    doc(db, "reports", "private-data-report"),
    reportDocument("private-data-report", uid, { email: "aiman@siswa.um.edu.my" }),
  ));
  await assertFails(updateDoc(doc(db, "reports", report.reportId), { severity: "SAFE" }));
});

test("a verified user can write only their own single vote document", async () => {
  const reportId = "vote-test-report";
  const authorDb = testEnvironment.authenticatedContext("report-author", {
    email: "staff@um.edu.my",
    email_verified: true,
  }).firestore();
  await assertSucceeds(setDoc(
    doc(authorDb, "reports", reportId),
    reportDocument(reportId, "report-author"),
  ));

  const voterDb = testEnvironment.authenticatedContext("voter-1", {
    email: "voter@siswa.um.edu.my",
    email_verified: true,
  }).firestore();
  const ownVote = doc(voterDb, "reports", reportId, "votes", "voter-1");
  await assertSucceeds(setDoc(ownVote, {
    userId: "voter-1",
    voteType: "STILL_FLOODED",
    updatedAt: new Date(),
  }));
  await assertSucceeds(setDoc(ownVote, {
    userId: "voter-1",
    voteType: "CLEAR",
    updatedAt: new Date(),
  }));
  await assertFails(setDoc(
    doc(voterDb, "reports", reportId, "votes", "another-user"),
    { userId: "another-user", voteType: "CLEAR", updatedAt: new Date() },
  ));
  const votes = await assertSucceeds(getDocs(collection(voterDb, "reports", reportId, "votes")));
  assert.equal(votes.size, 1, "switching a vote should update the same UID document");
});

test("two independent emulator clients receive report and vote changes in real time", async () => {
  const authorUid = "realtime-author";
  const subscriberUid = "realtime-subscriber";
  const authorDb = testEnvironment.authenticatedContext(authorUid, {
    email: "author@siswa.um.edu.my",
    email_verified: true,
  }).firestore();
  const subscriberDb = testEnvironment.authenticatedContext(subscriberUid, {
    email: "subscriber@siswa.um.edu.my",
    email_verified: true,
  }).firestore();
  const reportId = "realtime-emulator-report";
  const reportRef = doc(subscriberDb, "reports", reportId);
  const reportReceived = waitForSnapshot(reportRef, (snapshot) => snapshot.exists());

  await assertSucceeds(setDoc(
    doc(authorDb, "reports", reportId),
    reportDocument(reportId, authorUid),
  ));
  const receivedReport = await reportReceived;
  assert.equal(receivedReport.data().reporterUid, authorUid);

  const votesRef = collection(authorDb, "reports", reportId, "votes");
  const voteReceived = waitForSnapshot(votesRef, (snapshot) => snapshot.size === 1);
  await assertSucceeds(setDoc(doc(subscriberDb, "reports", reportId, "votes", subscriberUid), {
    userId: subscriberUid,
    voteType: "STILL_FLOODED",
    updatedAt: new Date(),
  }));
  const receivedVote = await voteReceived;
  assert.equal(receivedVote.docs[0].data().userId, subscriberUid);
});
