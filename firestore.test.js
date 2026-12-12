const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const WORKSPACE_ID = "wku_audit_main";
const OWNER_UID = "owner_uid_1";
const ADMIN_UID = "admin_uid_2";
const AUDITOR_UID = "auditor_uid_3";
const PENDING_UID = "pending_uid_4";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

async function seedApprovedUsers() {
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(OWNER_UID).set({
      uid: OWNER_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Department Owner",
      email: "randomuse978@gmail.com",
      requestedRole: "owner",
      role: "owner",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Division Admin",
      email: "admin@example.com",
      requestedRole: "admin",
      role: "admin",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(AUDITOR_UID).set({
      uid: AUDITOR_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Approved Auditor",
      email: "auditor@example.com",
      requestedRole: "auditor",
      role: "auditor",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(PENDING_UID).set({
      uid: PENDING_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Pending Applicant",
      email: "pending@example.com",
      requestedRole: "admin",
      role: "auditor",
      status: "pending_approval",
      createdAt: ts,
      updatedAt: ts,
    });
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
  await assertFails(unauthDb.collection("gibi_gubae_departments").where("workspaceId", "==", WORKSPACE_ID).get());
  await assertFails(unauthDb.collection("system_settings").doc("global").get());
  await assertFails(
    unauthDb.collection("users").doc("anon_1").set({
      uid: "anon_1",
      workspaceId: WORKSPACE_ID,
      displayName: "Anon",
      email: "anon@example.com",
      requestedRole: "auditor",
      role: "auditor",
      status: "pending_approval",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User self-registration enforces pending_approval and prevents self-assigned Owner/Admin or email spoofing", async () => {
  const newUserDb = testEnv.authenticatedContext("new_user_1", {
    email: "newuser@example.com",
    email_verified: true,
  }).firestore();
  const ts = pastDate();

  // Cannot self-approve or self-assign admin
  await assertFails(
    newUserDb.collection("users").doc("new_user_1").set({
      uid: "new_user_1",
      workspaceId: WORKSPACE_ID,
      displayName: "Sneaky User",
      email: "newuser@example.com",
      requestedRole: "admin",
      role: "admin",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Email spoofing with email_verified: false is rejected
  const spoofedOwnerDb = testEnv.authenticatedContext("spoof_1", {
    email: "randomuse978@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofedOwnerDb.collection("users").doc("spoof_1").set({
      uid: "spoof_1",
      workspaceId: WORKSPACE_ID,
      displayName: "Spoofed",
      email: "randomuse978@gmail.com",
      requestedRole: "owner",
      role: "owner",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid pending registration succeeds
  await assertSucceeds(
    newUserDb.collection("users").doc("new_user_1").set({
      uid: "new_user_1",
      workspaceId: WORKSPACE_ID,
      displayName: "Applicant Auditor",
      email: "newuser@example.com",
      requestedRole: "admin",
      role: "auditor",
      status: "pending_approval",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bootstrapped owner with email_verified: true succeeds
  const realOwnerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: "randomuse978@gmail.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    realOwnerDb.collection("users").doc(OWNER_UID).set({
      uid: OWNER_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Owner",
      email: "randomuse978@gmail.com",
      requestedRole: "owner",
      role: "owner",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("RBAC Approval Gate & Single Owner Policy: Only Owner approves/promotes Admins & Auditors, and cannot create a 2nd Owner", async () => {
  await seedApprovedUsers();
  const ts = pastDate();

  // Seed another pending auditor
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc("pending_auditor").set({
      uid: "pending_auditor",
      workspaceId: WORKSPACE_ID,
      displayName: "Pending Auditor",
      email: "pa@example.com",
      requestedRole: "auditor",
      role: "auditor",
      status: "pending_approval",
      createdAt: pastDate(10000),
      updatedAt: pastDate(10000),
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  // Admin CANNOT approve Admin requests OR Auditor requests (Owner-only promotion policy)
  await assertFails(
    adminDb.collection("users").doc(PENDING_UID).update({
      role: "admin",
      status: "approved",
      updatedAt: ts,
    })
  );
  await assertFails(
    adminDb.collection("users").doc("pending_auditor").update({
      status: "approved",
      updatedAt: ts,
    })
  );

  // Single Owner Invariant: Owner CANNOT promote another user to 'owner'
  await assertFails(
    ownerDb.collection("users").doc(PENDING_UID).update({
      role: "owner",
      status: "approved",
      updatedAt: ts,
    })
  );

  // Owner CAN approve Auditor and promote to Admin
  await assertSucceeds(
    ownerDb.collection("users").doc("pending_auditor").update({
      role: "auditor",
      status: "approved",
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(PENDING_UID).update({
      role: "admin",
      status: "approved",
      updatedAt: ts,
    })
  );

  // Pending user cannot read other users' PII
  const pendingDb = testEnv.authenticatedContext("new_unapproved").firestore();
  await assertFails(pendingDb.collection("users").doc(AUDITOR_UID).get());
});

test("Pending user is blocked from organizational data; Approved Auditor succeeds on filtered queries and fails unfiltered", async () => {
  await seedApprovedUsers();
  const ts = pastDate(10000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("gibi_gubae_departments").doc("dept_audit").set({
      workspaceId: WORKSPACE_ID,
      code: "AUDIT",
      amharicName: "ኦዲትና ኢንስፔክሽን ክፍል",
      englishName: "Audit & Inspection Department",
      subDivisions: ["ክዋኔ ኦዲት", "ፋይናንስ ኦዲት"],
      sectors: ["ኢንስፔክሽን", "ፋይናንስ"],
      leaderNamePlaceholder: "[Editable Leader]",
      secretaryNamePlaceholder: "[Editable Secretary]",
      bylawMandates: ["Article 13"],
      allocatedBudget: 0,
      spentBudget: 0,
      executionPercent: 0,
      sortOrder: 10,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  await assertFails(pendingDb.collection("gibi_gubae_departments").where("workspaceId", "==", WORKSPACE_ID).get());

  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();
  // Filtered query matching Kotlin repository succeeds
  await assertSucceeds(auditorDb.collection("gibi_gubae_departments").where("workspaceId", "==", WORKSPACE_ID).get());
  // Unfiltered list query fails
  await assertFails(auditorDb.collection("gibi_gubae_departments").get());
});

test("System Settings and Dynamic Forms are strictly Owner-only for writes", async () => {
  await seedApprovedUsers();
  const ts = pastDate();

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  const settingsPayload = {
    workspaceId: WORKSPACE_ID,
    fiscalYear: "2019 ዓ.ም",
    leaderTitle: "የኦዲትና ኢንስፔክሽን ክፍል ኃላፊ",
    leaderNamePlaceholder: "[Editable Name Placeholder]",
    gaApprovedBudget: 0,
    gaMinutesRef: "",
    totalPlanPointsTarget: 100,
    breadPriceTiers: "10,15,20",
    updatedBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  await assertFails(adminDb.collection("system_settings").doc("global").set(settingsPayload));
  await assertSucceeds(
    ownerDb.collection("system_settings").doc("global").set({ ...settingsPayload, updatedBy: OWNER_UID })
  );

  // Dynamic form builder is Owner-only
  const formPayload = {
    workspaceId: WORKSPACE_ID,
    title: "Custom Asset Spot Check",
    description: "Field checklist",
    targetModule: "finance",
    fields: ["Item Name|text", "Verified|checkbox"],
    active: true,
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(adminDb.collection("dynamic_forms").doc("form_1").set(formPayload));
  await assertSucceeds(
    ownerDb.collection("dynamic_forms").doc("form_1").set({ ...formPayload, createdBy: OWNER_UID })
  );
});

test("Inspection Reports: Auditor creates & edits ONLY own form; cannot edit other auditor's form; Owner overrides resolved reports", async () => {
  await seedApprovedUsers();
  const ts = pastDate(8000);
  const OTHER_AUDITOR_UID = "auditor_uid_other";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(OTHER_AUDITOR_UID).set({
      uid: OTHER_AUDITOR_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Second Auditor",
      email: "auditor2@example.com",
      requestedRole: "auditor",
      role: "auditor",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();
  const otherAuditorDb = testEnv.authenticatedContext(OTHER_AUDITOR_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  const validReport = {
    workspaceId: WORKSPACE_ID,
    meetingTitle: "Executive Committee Regular Meeting",
    meetingDate: "2019-01-15",
    venue: "Main Hall",
    invitedCount: 12,
    presentCount: 10,
    quorumMet: true,
    approvedAgendas: "1. Monthly Plan Review",
    findingExecution: "Executed on schedule",
    findingParticipation: "High engagement",
    findingMinutes: "Signed and filed",
    rootCauses: "None",
    riskRating: "low",
    correctiveActions: "Continue quarterly tracking",
    auditorNamePlaceholder: "[Auditor Name]",
    chairpersonNamePlaceholder: "[Chair Name]",
    status: "submitted",
    createdBy: AUDITOR_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  // Shadow update / extra field rejected
  await assertFails(
    auditorDb.collection("inspection_reports").doc("rep_bad").set({
      ...validReport,
      ghostField: true,
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    auditorDb.collection("inspection_reports").doc("rep_future").set({
      ...validReport,
      createdAt: new Date(Date.now() + 60000),
    })
  );

  // Valid create succeeds
  await assertSucceeds(auditorDb.collection("inspection_reports").doc("rep_1").set(validReport));

  // Author auditor CAN edit full form fields on their OWN inspection report
  await assertSucceeds(
    auditorDb.collection("inspection_reports").doc("rep_1").update({
      meetingTitle: "Updated Regular Inspection",
      venue: "Conference Room B",
      findingExecution: "Updated execution details",
      updatedAt: pastDate(3000),
    })
  );

  // Another auditor CANNOT edit someone else's inspection report
  await assertFails(
    otherAuditorDb.collection("inspection_reports").doc("rep_1").update({
      venue: "Unauthorized Tamper",
      updatedAt: pastDate(2500),
    })
  );

  // Author auditor marks resolved
  await assertSucceeds(
    auditorDb.collection("inspection_reports").doc("rep_1").update({
      status: "resolved",
      updatedAt: pastDate(2000),
    })
  );

  // Auditor CANNOT tamper with overrideHistory even within 5-hour window
  await assertFails(
    auditorDb.collection("inspection_reports").doc("rep_1").update({
      overrideHistory: "Unauthorized auditor override",
      updatedAt: pastDate(1000),
    })
  );

  // Owner CAN override resolved report with overrideHistory log
  await assertSucceeds(
    ownerDb.collection("inspection_reports").doc("rep_1").update({
      riskRating: "medium",
      overrideHistory: "Owner reviewed and adjusted risk level.",
      updatedAt: pastDate(500),
    })
  );

  // Create a second report so we can test both Admin and Owner deletes independently
  await assertSucceeds(auditorDb.collection("inspection_reports").doc("rep_2").set(validReport));

  // Auditors AND Admins CANNOT delete inspection reports (strictly Owner-only)
  await assertFails(auditorDb.collection("inspection_reports").doc("rep_2").delete());
  await assertFails(otherAuditorDb.collection("inspection_reports").doc("rep_2").delete());

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertFails(adminDb.collection("inspection_reports").doc("rep_2").delete());

  // Owner CAN delete inspection reports
  await assertSucceeds(ownerDb.collection("inspection_reports").doc("rep_2").delete());
  await assertSucceeds(ownerDb.collection("inspection_reports").doc("rep_1").delete());
});

test("Role Isolation: Only Owner & Admin add/edit Bread/Merchant/Dynamic Forms/Finance/Budgets/Broadcasts; only Owner deletes", async () => {
  await seedApprovedUsers();
  const ts = pastDate(5000);
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Bread daily report: Auditor DENIED writes; Admin & Owner write/edit; Delete is Owner-only
  const breadPayload = {
    workspaceId: WORKSPACE_ID,
    reportDate: "2019-06-01",
    weekNumber: 1,
    monthLabel: "የካቲት",
    totalIssued: 500,
    givenToNeedy: 20,
    soldCount: 480,
    tierBreakdown: "10 ETB x 480",
    totalRevenueBirr: 4800,
    bankDepositedBirr: 4800,
    auditorOnDuty: "[Auditor]",
    handoverConfirmed: false,
    handoverReceiver: "",
    createdBy: AUDITOR_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(auditorDb.collection("bread_daily_reports").doc("bread_1").set(breadPayload));
  await assertSucceeds(
    adminDb.collection("bread_daily_reports").doc("bread_1").set({ ...breadPayload, createdBy: ADMIN_UID })
  );
  await assertSucceeds(
    adminDb.collection("bread_daily_reports").doc("bread_1").update({
      tierBreakdown: "12 ETB x 480",
      totalRevenueBirr: 5760,
      updatedAt: pastDate(2000),
    })
  );
  // Auditor CANNOT edit or confirm shift handover
  await assertFails(
    auditorDb.collection("bread_daily_reports").doc("bread_1").update({
      handoverConfirmed: true,
      handoverReceiver: "[Unauthorized]",
      updatedAt: pastDate(1500),
    })
  );
  // Auditor & Admin CANNOT delete recorded bread slip
  await assertFails(auditorDb.collection("bread_daily_reports").doc("bread_1").delete());
  await assertFails(adminDb.collection("bread_daily_reports").doc("bread_1").delete());
  // Admin CAN confirm shift handover
  await assertSucceeds(
    adminDb.collection("bread_daily_reports").doc("bread_1").update({
      handoverConfirmed: true,
      handoverReceiver: "[Next Shift]",
      updatedAt: pastDate(1000),
    })
  );
  // Owner CAN delete recorded bread slip
  await assertSucceeds(ownerDb.collection("bread_daily_reports").doc("bread_1").delete());

  // Merchant credit log: Auditor DENIED; Admin & Owner write/edit; Delete is Owner-only
  const merchantPayload = {
    workspaceId: WORKSPACE_ID,
    dailyReportId: "bread_1",
    reportDate: "2019-06-01",
    merchantName: "Vendor A",
    grade: "Grade 1",
    breadCount: 100,
    breadBirr: 1000,
    unpaidCreditToday: 200,
    yesterdayCreditCollected: 150,
    settled: false,
    createdBy: AUDITOR_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(auditorDb.collection("bread_merchant_logs").doc("merch_1").set(merchantPayload));
  await assertSucceeds(
    adminDb.collection("bread_merchant_logs").doc("merch_1").set({ ...merchantPayload, createdBy: ADMIN_UID })
  );
  await assertSucceeds(
    adminDb.collection("bread_merchant_logs").doc("merch_1").update({
      breadCount: 120,
      breadBirr: 1200,
      updatedAt: pastDate(1200),
    })
  );
  await assertFails(auditorDb.collection("bread_merchant_logs").doc("merch_1").delete());
  await assertFails(adminDb.collection("bread_merchant_logs").doc("merch_1").delete());
  await assertSucceeds(ownerDb.collection("bread_merchant_logs").doc("merch_1").delete());

  // Dynamic form submission: Auditor DENIED; Admin/Owner write/edit; Delete is Owner-only
  const subPayload = {
    workspaceId: WORKSPACE_ID,
    formId: "form_1",
    formTitle: "Spot Check",
    answers: "Item: Chair\nVerified: Yes",
    submittedBy: AUDITOR_UID,
    submitterName: "Approved Auditor",
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(auditorDb.collection("dynamic_form_submissions").doc("sub_1").set(subPayload));
  await assertSucceeds(
    adminDb.collection("dynamic_form_submissions").doc("sub_1").set({ ...subPayload, submittedBy: ADMIN_UID, submitterName: "Admin" })
  );
  await assertSucceeds(
    adminDb.collection("dynamic_form_submissions").doc("sub_1").update({
      answers: "Item: Table\nVerified: Yes",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(auditorDb.collection("dynamic_form_submissions").doc("sub_1").delete());
  await assertFails(adminDb.collection("dynamic_form_submissions").doc("sub_1").delete());
  await assertSucceeds(ownerDb.collection("dynamic_form_submissions").doc("sub_1").delete());

  // Finance ledger: Auditor denied, Admin allowed, Delete is Owner-only
  const financePayload = {
    workspaceId: WORKSPACE_ID,
    entryType: "expense",
    category: "Supplies",
    departmentId: "dept_audit",
    departmentName: "Audit",
    description: "Stationery",
    amount: 350,
    entryDate: "2019-06-01",
    minutesRef: "MIN-01",
    unplannedFlag: false,
    settledFlag: false,
    createdBy: AUDITOR_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(auditorDb.collection("finance_ledger").doc("fin_1").set(financePayload));
  await assertSucceeds(
    adminDb.collection("finance_ledger").doc("fin_1").set({ ...financePayload, createdBy: ADMIN_UID })
  );
  await assertFails(adminDb.collection("finance_ledger").doc("fin_1").delete());
  await assertSucceeds(ownerDb.collection("finance_ledger").doc("fin_1").delete());

  // Budget request: Auditor denied, Admin allowed
  const budgetPayload = {
    workspaceId: WORKSPACE_ID,
    departmentId: "dept_audit",
    departmentName: "Audit",
    lineItem: "Printing",
    requestedAmount: 1000,
    purpose: "Forms",
    minutesRef: "MIN-02",
    status: "pending",
    auditorCompliant: false,
    createdBy: AUDITOR_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(auditorDb.collection("budget_requests").doc("req_1").set(budgetPayload));
  await assertSucceeds(
    adminDb.collection("budget_requests").doc("req_1").set({ ...budgetPayload, createdBy: ADMIN_UID })
  );

  // Broadcast creation: Auditor denied, Admin allowed, Auditor can mark read receipt, Delete is Owner-only
  const noticePayload = {
    workspaceId: WORKSPACE_ID,
    title: "Shift Handover Notice",
    message: "Please verify all unpaid Dube before handover.",
    targetTeam: "bread_shift",
    priority: "urgent",
    createdBy: AUDITOR_UID,
    authorName: "Auditor",
    readByUids: [],
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(auditorDb.collection("broadcasts").doc("b_1").set(noticePayload));
  await assertSucceeds(
    adminDb.collection("broadcasts").doc("b_1").set({ ...noticePayload, createdBy: ADMIN_UID, authorName: "Admin" })
  );
  await assertSucceeds(
    auditorDb.collection("broadcasts").doc("b_1").update({
      readByUids: [AUDITOR_UID],
      updatedAt: pastDate(500),
    })
  );
  await assertFails(adminDb.collection("broadcasts").doc("b_1").delete());
  await assertSucceeds(ownerDb.collection("broadcasts").doc("b_1").delete());
});

test("Owner-Only User Database & Password Reset: only Owner can list users or reset another user's password", async () => {
  await seedApprovedUsers();
  const ts = pastDate(2000);
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();

  // Owner CAN list the workspace user database
  await assertSucceeds(ownerDb.collection("users").where("workspaceId", "==", WORKSPACE_ID).get());
  // Admin & Auditor CANNOT list the user database or read another user's profile
  await assertFails(adminDb.collection("users").where("workspaceId", "==", WORKSPACE_ID).get());
  await assertFails(auditorDb.collection("users").where("workspaceId", "==", WORKSPACE_ID).get());
  await assertFails(adminDb.collection("users").doc(AUDITOR_UID).get());

  // Self CAN read own profile and set own portalPasswordHash
  await assertSucceeds(auditorDb.collection("users").doc(AUDITOR_UID).get());
  await assertSucceeds(
    auditorDb.collection("users").doc(AUDITOR_UID).update({
      portalPasswordHash: "pbkdf2_v1$c2FsdA==$aGFzaA==",
      passwordUpdatedAt: ts,
      updatedAt: ts,
    })
  );

  // Admin CANNOT reset Auditor's password
  await assertFails(
    adminDb.collection("users").doc(AUDITOR_UID).update({
      portalPasswordHash: "pbkdf2_v1$c2FsdA==$aGFzaDI=",
      passwordResetBy: ADMIN_UID,
      passwordUpdatedAt: ts,
      updatedAt: ts,
    })
  );

  // Owner CAN reset any user's password and record passwordResetBy
  await assertSucceeds(
    ownerDb.collection("users").doc(AUDITOR_UID).update({
      portalPasswordHash: "pbkdf2_v1$bmV3c2FsdA==$bmV3aGFzaA==",
      passwordResetBy: OWNER_UID,
      passwordUpdatedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
});

test("Official Comprehensive Inspection Form fields are validated on create and reject invalid ratings", async () => {
  await seedApprovedUsers();
  const ts = pastDate(5000);
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();

  const officialFormReport = {
    workspaceId: WORKSPACE_ID,
    documentRefNo: "EOTC/INT-AUDIT/File/2018",
    meetingTitle: "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል — Regular Audit",
    meetingDate: "2018-07-12",
    auditTime: "09:30 AM",
    venue: "WKU Gibi Gubae Hall",
    auditedDepartment: "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
    auditScopeType: "regular",
    invitedCount: 15,
    presentCount: 14,
    quorumMet: true,
    approvedAgendas: "1. Annual plan review\n2. Course schedule compliance",
    findingParticipation: "Quorum met with active attendance.",
    findingMinutes: "Aligned with Kal Awadi bylaws.",
    findingFinancial: "Receipts verified against budget ledger.",
    findingExecution: "85% of prior action items closed.",
    rootCauses: "Delayed receipt submission from sub-team.",
    riskRating: "medium",
    overallAuditRating: "needs_improvement",
    correctiveActions: "1 | Delayed receipts | Submit within 48h | Finance Officer | 2018-08-01",
    auditorNamePlaceholder: "Inspector A",
    auditorTitle: "Operational Auditor",
    auditorSignDate: "2018-07-12",
    chairpersonNamePlaceholder: "Dept Head B",
    approverTitle: "Department Head",
    approverSignDate: "2018-07-12",
    status: "submitted",
    createdBy: AUDITOR_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  await assertSucceeds(auditorDb.collection("inspection_reports").doc("official_1").set(officialFormReport));

  // Invalid overallAuditRating rejected
  await assertFails(
    auditorDb.collection("inspection_reports").doc("official_bad_rating").set({
      ...officialFormReport,
      overallAuditRating: "unknown_rating",
    })
  );

  // Invalid auditScopeType rejected
  await assertFails(
    auditorDb.collection("inspection_reports").doc("official_bad_scope").set({
      ...officialFormReport,
      auditScopeType: "unscheduled",
    })
  );
});

test("Admin Candidates collection is strictly Owner-only for read, create, update, and delete", async () => {
  await seedApprovedUsers();
  const ts = pastDate(4000);
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();

  const candidatePayload = {
    workspaceId: WORKSPACE_ID,
    fullName: "Candidate A",
    email: "candidate.a@example.com",
    phone: "0911223344",
    department: "ትምህርት ክፍል",
    proposedRole: "admin",
    status: "shortlisted",
    notes: "Strong operational audit track record",
    createdBy: OWNER_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  // Non-owners cannot create
  await assertFails(
    adminDb.collection("admin_candidates").doc("cand_1").set({ ...candidatePayload, createdBy: ADMIN_UID })
  );
  await assertFails(
    auditorDb.collection("admin_candidates").doc("cand_1").set({ ...candidatePayload, createdBy: AUDITOR_UID })
  );

  // Owner can create, list, update, and delete
  await assertSucceeds(ownerDb.collection("admin_candidates").doc("cand_1").set(candidatePayload));
  await assertSucceeds(ownerDb.collection("admin_candidates").where("workspaceId", "==", WORKSPACE_ID).get());

  // Admin & Auditor cannot list or read candidates
  await assertFails(adminDb.collection("admin_candidates").where("workspaceId", "==", WORKSPACE_ID).get());
  await assertFails(adminDb.collection("admin_candidates").doc("cand_1").get());
  await assertFails(auditorDb.collection("admin_candidates").doc("cand_1").get());

  // Owner can edit candidate details & status
  await assertSucceeds(
    ownerDb.collection("admin_candidates").doc("cand_1").update({
      status: "nominated",
      notes: "Recommended for upcoming semester Admin role",
      updatedAt: pastDate(1000),
    })
  );

  // Invalid status rejected
  await assertFails(
    ownerDb.collection("admin_candidates").doc("cand_1").update({
      status: "unknown_status",
      updatedAt: pastDate(500),
    })
  );

  // Admin cannot delete; Owner can delete
  await assertFails(adminDb.collection("admin_candidates").doc("cand_1").delete());
  await assertSucceeds(ownerDb.collection("admin_candidates").doc("cand_1").delete());
});

test("Departments support annual budget file metadata and allocatedBudget seeding by Admin/Owner", async () => {
  await seedApprovedUsers();
  const ts = pastDate(4000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();

  await assertSucceeds(
    adminDb.collection("gibi_gubae_departments").doc("dept_edu").set({
      workspaceId: WORKSPACE_ID,
      code: "DEPT-01",
      amharicName: "ትምህርት ክፍል",
      englishName: "Education Department",
      subDivisions: ["መደበኛ ትምህርት"],
      sectors: ["ሥርዓተ ትምህርት"],
      leaderNamePlaceholder: "ኃላፊ",
      secretaryNamePlaceholder: "ጸሐፊ",
      bylawMandates: ["ትምህርት ማስተባበር"],
      allocatedBudget: 0,
      spentBudget: 0,
      executionPercent: 0,
      sortOrder: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin/Owner can attach a budget file and seat annual allocatedBudget
  await assertSucceeds(
    adminDb.collection("gibi_gubae_departments").doc("dept_edu").update({
      allocatedBudget: 45000,
      budgetFileName: "education_budget_plan.csv",
      budgetIntendedAim: "ለስብከተ ወንጌልና መደበኛ ትምህርት ፕሮግራሞች",
      budgetFileSummary: "ስብከተ ወንጌል: 25000\nመጻሕፍት ህትመት: 20000",
      updatedAt: pastDate(1000),
    })
  );

  // Auditor cannot overwrite allocatedBudget or budgetFileName
  await assertFails(
    auditorDb.collection("gibi_gubae_departments").doc("dept_edu").update({
      allocatedBudget: 999999,
      budgetFileName: "tampered.csv",
      updatedAt: pastDate(500),
    })
  );
});

test("Visitor default sign-up stores Full Name, Phone, Sex & ID Number, stays isolated from audit data, and Owner assigns Auditor group or Admin role", async () => {
  await seedApprovedUsers();
  const ts = pastDate(5000);
  const VISITOR_UID = "visitor_uid_9";
  const visitorDb = testEnv.authenticatedContext(VISITOR_UID, {
    email: "visitor@example.com",
    email_verified: true,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Visitor self-registration with Full Name, Phone, Sex, ID Number succeeds
  await assertSucceeds(
    visitorDb.collection("users").doc(VISITOR_UID).set({
      uid: VISITOR_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Abebe Bikila",
      email: "visitor@example.com",
      requestedRole: "visitor",
      role: "visitor",
      status: "approved",
      phone: "0911002233",
      sex: "Male",
      idNumber: "WKU/1045/16",
      assignedGroup: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Visitor CAN read public structure/teachings/plan documents, CANNOT read confidential internal audit/finance/bread collections
  await assertSucceeds(
    visitorDb.collection("gibi_gubae_departments").where("workspaceId", "==", WORKSPACE_ID).get()
  );
  await assertSucceeds(
    visitorDb.collection("spiritual_teachings").where("workspaceId", "==", WORKSPACE_ID).get()
  );
  await assertSucceeds(
    visitorDb.collection("department_annual_documents").where("workspaceId", "==", WORKSPACE_ID).get()
  );
  await assertFails(
    visitorDb.collection("inspection_reports").where("workspaceId", "==", WORKSPACE_ID).get()
  );
  await assertFails(
    visitorDb.collection("finance_ledger").where("workspaceId", "==", WORKSPACE_ID).get()
  );
  await assertFails(
    visitorDb.collection("budget_requests").where("workspaceId", "==", WORKSPACE_ID).get()
  );
  await assertFails(
    visitorDb.collection("bread_daily_reports").where("workspaceId", "==", WORKSPACE_ID).get()
  );

  // Visitor CAN edit own personal fields (phone, sex, idNumber)
  await assertSucceeds(
    visitorDb.collection("users").doc(VISITOR_UID).update({
      phone: "0922334455",
      idNumber: "WKU/1045/17",
      updatedAt: pastDate(3000),
    })
  );

  // Visitor CANNOT self-promote to auditor or set own assignedGroup
  await assertFails(
    visitorDb.collection("users").doc(VISITOR_UID).update({
      role: "auditor",
      assignedGroup: "Operational Audit",
      updatedAt: pastDate(2500),
    })
  );

  // Admin CANNOT promote Visitor to Auditor
  await assertFails(
    adminDb.collection("users").doc(VISITOR_UID).update({
      role: "auditor",
      assignedGroup: "Operational Audit",
      updatedAt: pastDate(2000),
    })
  );

  // Owner CAN promote Visitor to Auditor with an assigned Audit Group
  await assertSucceeds(
    ownerDb.collection("users").doc(VISITOR_UID).update({
      role: "auditor",
      status: "approved",
      assignedGroup: "Financial Audit (ፋይናንስ ኦዲት)",
      updatedAt: pastDate(1500),
    })
  );

  // Owner CAN return user back to Visitor (clearing assignedGroup)
  await assertSucceeds(
    ownerDb.collection("users").doc(VISITOR_UID).update({
      role: "visitor",
      status: "approved",
      assignedGroup: "",
      updatedAt: pastDate(1000),
    })
  );
});

test("User Profile fields (displayName, phone, idNumber, yenesehaAbat) are editable by the user and Owner, but not by other non-owners", async () => {
  await seedApprovedUsers();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  // User CAN edit their own displayName, phone, idNumber, and yenesehaAbat
  await assertSucceeds(
    auditorDb.collection("users").doc(AUDITOR_UID).update({
      displayName: "Auditor Selamawit",
      phone: "0911445566",
      idNumber: "WKU/2041/16",
      yenesehaAbat: "አባ ገብረ ሥላሴ",
      updatedAt: pastDate(3000),
    })
  );

  // Owner CAN edit another user's displayName, phone, idNumber, and yenesehaAbat
  await assertSucceeds(
    ownerDb.collection("users").doc(AUDITOR_UID).update({
      displayName: "Auditor Selamawit T.",
      phone: "0911445577",
      idNumber: "WKU/2041/17",
      yenesehaAbat: "አባ ኃይለ ጊዮርጊስ",
      updatedAt: pastDate(2000),
    })
  );

  // Admin (non-owner) CANNOT edit another user's profile or yenesehaAbat
  await assertFails(
    adminDb.collection("users").doc(AUDITOR_UID).update({
      yenesehaAbat: "Unauthorized Father",
      updatedAt: pastDate(1500),
    })
  );

  // Overlong yenesehaAbat (>120 chars) is rejected
  await assertFails(
    auditorDb.collection("users").doc(AUDITOR_UID).update({
      yenesehaAbat: "x".repeat(121),
      updatedAt: pastDate(1000),
    })
  );
});

test("Spiritual Teachings: Owner and Admin can post & edit, Approved Auditors can read, only Owner can delete", async () => {
  await seedApprovedUsers();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();
  const ts = pastDate(5000);

  await assertFails(
    auditorDb.collection("spiritual_teachings").doc("teach_bad").set({
      workspaceId: WORKSPACE_ID,
      title: "Unauthorized Teaching",
      category: "ትምህርተ ሃይማኖት",
      bodyText: "Should fail",
      authorName: "Auditor",
      authorRole: "admin",
      createdBy: AUDITOR_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.collection("spiritual_teachings").doc("teach_1").set({
      workspaceId: WORKSPACE_ID,
      title: "አምስቱ አዕማደ ምሥጢር",
      category: "ትምህርተ ሃይማኖት",
      bodyText: "የቤተ ክርስቲያን መሠረታዊ ትምህርት",
      audioUrl: "https://example.org/sermon.mp3",
      linkUrl: "https://example.org/lesson",
      linkLabel: "ሙሉ ትምህርት",
      authorName: "Division Admin",
      authorRole: "admin",
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    auditorDb.collection("spiritual_teachings").where("workspaceId", "==", WORKSPACE_ID).get()
  );

  await assertSucceeds(
    ownerDb.collection("spiritual_teachings").doc("teach_1").update({
      title: "አምስቱ አዕማደ ምሥጢር (ክፍል ፩)",
      updatedAt: pastDate(2000),
    })
  );

  await assertFails(adminDb.collection("spiritual_teachings").doc("teach_1").delete());
  await assertSucceeds(ownerDb.collection("spiritual_teachings").doc("teach_1").delete());
});

test("Bread Merchant Sheets: Only Owner & Admin save & update multi-day sheets; only Owner deletes sheets or broadcasts", async () => {
  await seedApprovedUsers();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();
  const ts = pastDate(5000);

  const sheetPayload = {
    workspaceId: WORKSPACE_ID,
    sheetTitle: "የካቲት 1–2 የነጋዴ ዱቤ ቅጽ",
    dateOne: "2019-06-01",
    dateTwo: "2019-06-02",
    d1SoldBread: "120",
    d2SoldBread: "145",
    d1SoldBirr: "1440",
    d2SoldBirr: "1740",
    d1RemainingBirr: "200",
    d2RemainingBirr: "0",
    d1NetIncomeBirr: "1240",
    d2NetIncomeBirr: "1940",
    notes: "Day 1 & 2 reconciled",
    savedByName: "Division Admin",
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  // Auditor CANNOT create multi-day Merchant Credit Sheet
  await assertFails(
    auditorDb.collection("bread_merchant_sheets").doc("sheet_1").set({ ...sheetPayload, createdBy: AUDITOR_UID })
  );

  // Admin CAN save & update multi-day Merchant Credit Sheet
  await assertSucceeds(adminDb.collection("bread_merchant_sheets").doc("sheet_1").set(sheetPayload));
  await assertSucceeds(
    adminDb.collection("bread_merchant_sheets").doc("sheet_1").update({
      d2SoldBread: "150",
      d2NetIncomeBirr: "2000",
      savedByName: "Division Admin",
      updatedAt: pastDate(2000),
    })
  );

  // Auditor and Admin CANNOT delete saved sheet
  await assertFails(auditorDb.collection("bread_merchant_sheets").doc("sheet_1").delete());
  await assertFails(adminDb.collection("bread_merchant_sheets").doc("sheet_1").delete());

  // Owner CAN delete saved sheet
  await assertSucceeds(ownerDb.collection("bread_merchant_sheets").doc("sheet_1").delete());

  // Broadcast posted by Admin can ONLY be deleted by Owner
  await assertSucceeds(
    adminDb.collection("broadcasts").doc("bcast_del_test").set({
      workspaceId: WORKSPACE_ID,
      title: "Post Only Announcement",
      message: "In-app notice body",
      targetTeam: "all",
      priority: "normal",
      createdBy: ADMIN_UID,
      authorName: "Division Admin",
      readByUids: [ADMIN_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(adminDb.collection("broadcasts").doc("bcast_del_test").delete());
  await assertSucceeds(ownerDb.collection("broadcasts").doc("bcast_del_test").delete());
});

test("Inspection 5-Hour Auditor Edit Window: Auditor edits within 4h, CANNOT edit after 5h; Owner/Admin edit anytime", async () => {
  await seedApprovedUsers();
  const within4hTs = new Date(Date.now() - 4 * 60 * 60 * 1000);
  const expiredTs = new Date(Date.now() - (5 * 60 * 60 * 1000 + 5 * 60 * 1000));
  const baseDoc = {
    workspaceId: WORKSPACE_ID,
    meetingTitle: "Past Meeting",
    meetingDate: "2019-06-01",
    venue: "Hall A",
    invitedCount: 10,
    presentCount: 9,
    quorumMet: true,
    approvedAgendas: "Agenda 1",
    findingExecution: "Good",
    findingParticipation: "High",
    findingMinutes: "Signed",
    rootCauses: "None",
    riskRating: "low",
    correctiveActions: "None",
    auditorNamePlaceholder: "Auditor",
    chairpersonNamePlaceholder: "Chair",
    status: "submitted",
    createdBy: AUDITOR_UID,
  };
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("inspection_reports").doc("rep_within_5h").set({
      ...baseDoc,
      createdAt: within4hTs,
      updatedAt: within4hTs,
    });
    await ctx.firestore().collection("inspection_reports").doc("rep_expired").set({
      ...baseDoc,
      createdAt: expiredTs,
      updatedAt: expiredTs,
    });
  });

  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Auditor CAN edit own report at 4 hours (within 5-hour limit)
  await assertSucceeds(
    auditorDb.collection("inspection_reports").doc("rep_within_5h").update({
      venue: "Updated Within 5h",
      updatedAt: pastDate(1000),
    })
  );

  // Auditor edit DENIED after 5 hours
  await assertFails(
    auditorDb.collection("inspection_reports").doc("rep_expired").update({
      venue: "Late Edit Attempt",
      updatedAt: pastDate(1000),
    })
  );

  // Admin can still edit after 5 hours
  await assertSucceeds(
    adminDb.collection("inspection_reports").doc("rep_expired").update({
      venue: "Admin Verified Hall",
      updatedAt: pastDate(500),
    })
  );
});

test("New Roles (sira_asfetsami & maekel): Read-only on records, scoped group chat channels, own profile edits, and new collections", async () => {
  await seedApprovedUsers();
  const ts = pastDate(5000);
  const EXEC_UID = "exec_uid_10";
  const MAEKEL_UID = "maekel_uid_11";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(EXEC_UID).set({
      uid: EXEC_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Executive Member",
      email: "exec@example.com",
      requestedRole: "sira_asfetsami",
      role: "sira_asfetsami",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(MAEKEL_UID).set({
      uid: MAEKEL_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Maekel Rep",
      email: "maekel@example.com",
      requestedRole: "maekel",
      role: "maekel",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();
  const execDb = testEnv.authenticatedContext(EXEC_UID).firestore();
  const maekelDb = testEnv.authenticatedContext(MAEKEL_UID).firestore();

  // Own profile edits (including new department, batch, serviceDepartment, responsibility) succeed
  await assertSucceeds(
    execDb.collection("users").doc(EXEC_UID).update({
      department: "Software Engineering",
      batch: "2016",
      serviceDepartment: "ኦዲትና ኢንስፔክሽን ክፍል",
      responsibility: "ተጠሪ",
      updatedAt: pastDate(1000),
    })
  );

  // Executive can post in sira_asfetsami channel, DENIED in maekel_group
  const execChatPayload = {
    workspaceId: WORKSPACE_ID,
    channel: "sira_asfetsami",
    messageType: "text",
    text: "Executive coordination message",
    senderUid: EXEC_UID,
    senderName: "Executive Member",
    senderRole: "sira_asfetsami",
    createdAt: ts,
    updatedAt: ts,
  };
  await assertSucceeds(execDb.collection("group_chat_messages").doc("chat_exec_1").set(execChatPayload));
  await assertFails(
    execDb.collection("group_chat_messages").doc("chat_exec_bad").set({ ...execChatPayload, channel: "maekel_group" })
  );

  // Plain Admin (NOT in ጽሕፈት ቤት or ስራ አስፈጻሚ) CANNOT read or post in sira_asfetsami, CAN read maekel_group
  await assertFails(
    adminDb.collection("group_chat_messages").where("workspaceId", "==", WORKSPACE_ID).where("channel", "==", "sira_asfetsami").get()
  );
  await assertFails(
    adminDb.collection("group_chat_messages").doc("chat_admin_denied").set({
      ...execChatPayload,
      senderUid: ADMIN_UID,
      senderName: "Division Admin",
      senderRole: "admin",
    })
  );
  await assertSucceeds(
    adminDb.collection("group_chat_messages").where("workspaceId", "==", WORKSPACE_ID).where("channel", "==", "maekel_group").get()
  );

  // ጽሕፈት ቤት member (e.g. Auditor or Admin assigned to ጽሕፈት ቤት) CAN read & post in sira_asfetsami
  const TSIHEFET_UID = "tsihefet_member_12";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(TSIHEFET_UID).set({
      uid: TSIHEFET_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Secretariat Auditor",
      email: "sec@example.com",
      requestedRole: "auditor",
      role: "auditor",
      status: "approved",
      serviceDepartment: "ጽሕፈት ቤት (የክፍላት የበላይ አስተዳዳሪ)",
      createdAt: ts,
      updatedAt: ts,
    });
  });
  const tsihefetDb = testEnv.authenticatedContext(TSIHEFET_UID).firestore();
  await assertSucceeds(
    tsihefetDb.collection("group_chat_messages").where("workspaceId", "==", WORKSPACE_ID).where("channel", "==", "sira_asfetsami").get()
  );
  await assertSucceeds(
    tsihefetDb.collection("group_chat_messages").doc("chat_tsihefet_1").set({
      ...execChatPayload,
      senderUid: TSIHEFET_UID,
      senderName: "Secretariat Auditor",
      senderRole: "auditor",
    })
  );

  // Maekel can post in maekel_group channel, DENIED in sira_asfetsami
  const maekelChatPayload = {
    workspaceId: WORKSPACE_ID,
    channel: "maekel_group",
    messageType: "text",
    text: "Center update message",
    senderUid: MAEKEL_UID,
    senderName: "Maekel Rep",
    senderRole: "maekel",
    createdAt: ts,
    updatedAt: ts,
  };
  await assertSucceeds(maekelDb.collection("group_chat_messages").doc("chat_maekel_1").set(maekelChatPayload));
  await assertFails(
    maekelDb.collection("group_chat_messages").doc("chat_maekel_bad").set({ ...maekelChatPayload, channel: "sira_asfetsami" })
  );

  // Plain Auditor CANNOT post or read group chat messages
  await assertFails(
    auditorDb.collection("group_chat_messages").where("workspaceId", "==", WORKSPACE_ID).where("channel", "==", "sira_asfetsami").get()
  );

  // Plain Admin CANNOT run unfiltered list on group_chat_messages (rules still enforce per-channel isolation)
  await assertFails(
    adminDb.collection("group_chat_messages").where("workspaceId", "==", WORKSPACE_ID).get()
  );

  // Owner CAN read all workspace chat messages (both unfiltered and per-channel) and delete; non-owners CANNOT delete
  await assertSucceeds(
    ownerDb.collection("group_chat_messages").where("workspaceId", "==", WORKSPACE_ID).get()
  );
  await assertSucceeds(
    ownerDb.collection("group_chat_messages").where("workspaceId", "==", WORKSPACE_ID).where("channel", "==", "sira_asfetsami").get()
  );
  await assertSucceeds(
    ownerDb.collection("group_chat_messages").where("workspaceId", "==", WORKSPACE_ID).where("channel", "==", "maekel_group").get()
  );
  await assertFails(execDb.collection("group_chat_messages").doc("chat_exec_1").delete());
  await assertSucceeds(ownerDb.collection("group_chat_messages").doc("chat_exec_1").delete());

  // Development Assets: Admin/Owner write; Executive/Maekel read-only; Owner-only delete
  const devAssetPayload = {
    workspaceId: WORKSPACE_ID,
    itemCode: "DEV-001",
    itemName: "Solar Sound System",
    category: "የድምፅ መሳሪያ",
    unit: "ቁጥር",
    openingQty: 2,
    addedQty: 1,
    damagedOrDisposedQty: 0,
    currentBalanceQty: 3,
    unitValueBirr: 15000,
    totalValueBirr: 45000,
    custodian: "Development Dept",
    condition: "good",
    countDate: "2019-06-01",
    handoverSigned: true,
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(execDb.collection("development_assets").doc("dev_1").set({ ...devAssetPayload, createdBy: EXEC_UID }));
  await assertSucceeds(adminDb.collection("development_assets").doc("dev_1").set(devAssetPayload));
  await assertSucceeds(execDb.collection("development_assets").where("workspaceId", "==", WORKSPACE_ID).get());
  await assertFails(adminDb.collection("development_assets").doc("dev_1").delete());
  await assertSucceeds(ownerDb.collection("development_assets").doc("dev_1").delete());

  // Department Annual Documents: Admin/Owner create/update/delete; Executive/Maekel read-only
  const annualDocPayload = {
    workspaceId: WORKSPACE_ID,
    departmentId: "dept_audit",
    departmentName: "ኦዲትና ኢንስፔክሽን ክፍል",
    fiscalYear: "2019 ዓ.ም",
    documentTitle: "2019 ዓ.ም ዓመታዊ ተግባርና በጀት",
    fileName: "plan_2019.txt",
    extractedPlan: "ዓላማ: የግቢ ጉባኤውን 10 ክፍላት በግልጽነት ማገልገል",
    extractedBudget: "ጠቅላላ በጀት: 50,000 ብር",
    allocatedBudgetBirr: 50000,
    uploadedByName: "Division Admin",
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(maekelDb.collection("department_annual_documents").doc("doc_1").set({ ...annualDocPayload, createdBy: MAEKEL_UID }));
  await assertSucceeds(adminDb.collection("department_annual_documents").doc("doc_1").set(annualDocPayload));
  await assertSucceeds(maekelDb.collection("department_annual_documents").where("workspaceId", "==", WORKSPACE_ID).get());
  await assertFails(maekelDb.collection("department_annual_documents").doc("doc_1").delete());
  await assertFails(execDb.collection("department_annual_documents").doc("doc_1").delete());
  await assertSucceeds(ownerDb.collection("department_annual_documents").doc("doc_1").delete());
});

test("10-Dept Monthly Property Handover Form & Fixed Assets Edit/Delete: Rules enforce schema, monthly check, and Owner-only delete", async () => {
  await seedApprovedUsers();
  const ts = pastDate(5000);
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();

  // 10-Dept Monthly Property Form (development_assets with full EOTC MK handover fields)
  const monthlyPropPayload = {
    workspaceId: WORKSPACE_ID,
    departmentId: "dept_audit",
    departmentName: "ኦዲትና ኢንስፔክሽን ክፍል",
    trackingMonth: "የካቲት",
    itemCode: "REG-2019-01",
    itemName: "መጽሐፈ ቅዳሴ",
    category: "ኦዲትና ኢንስፔክሽን ክፍል",
    factoryNumber: "FAC-1001",
    registrationNumber: "REG-2019-01",
    unit: "ጥራዝ",
    openingQty: 6,
    addedQty: 0,
    damagedOrDisposedQty: 0,
    currentBalanceQty: 6,
    unitValueBirr: 450,
    totalValueBirr: 2700,
    custodian: "ዳዊት አለሙ",
    receiverName: "ዳዊት አለሙ",
    giverName: "ሰለሞን ተስፋዬ",
    giverDepartment: "ንብረት ክፍል",
    jobPosition: "ተጠሪ",
    storeOffice: "የግቢ ጉባኤ ዕቃ ግምጃ ቤት",
    receiverSignature: "D.A.",
    giverSignature: "S.T.",
    observerOne: "ታዛቢ 1",
    observerTwo: "ታዛቢ 2",
    condition: "good",
    countDate: "10-05-18",
    handoverSigned: true,
    monthlyCheckStatus: "pending",
    monthlyCheckNotes: "",
    monthlyCheckedDate: "",
    notes: "Verified against paper sheet",
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  // Auditor cannot create
  await assertFails(
    auditorDb.collection("development_assets").doc("prop_m1").set({ ...monthlyPropPayload, createdBy: AUDITOR_UID })
  );
  // Admin can create with full official form fields
  await assertSucceeds(adminDb.collection("development_assets").doc("prop_m1").set(monthlyPropPayload));
  // Invalid monthlyCheckStatus rejected
  await assertFails(
    ownerDb.collection("development_assets").doc("prop_m1").update({
      monthlyCheckStatus: "invalid_status",
      updatedAt: pastDate(2000),
    })
  );
  // Owner can verify monthly check status & date
  await assertSucceeds(
    ownerDb.collection("development_assets").doc("prop_m1").update({
      monthlyCheckStatus: "verified",
      monthlyCheckedDate: "2019-06-30",
      monthlyCheckNotes: "All 6 books present and in good condition",
      updatedAt: pastDate(1000),
    })
  );
  // Admin cannot delete; Owner can delete
  await assertFails(adminDb.collection("development_assets").doc("prop_m1").delete());
  await assertSucceeds(ownerDb.collection("development_assets").doc("prop_m1").delete());

  // Fixed Assets: Full edit (including assetCode) by Admin/Owner, denied for Auditor, delete strictly Owner-only
  const fixedPayload = {
    workspaceId: WORKSPACE_ID,
    assetCode: "WKU-AST-01",
    assetName: "Wireless Microphone",
    category: "የድምፅና ሚዲያ ዕቃ",
    quantity: 2,
    condition: "good",
    assignedDepartment: "መዝሙርና ሥነ ጥበባት ክፍል",
    handoverSigned: true,
    trimesterCountDate: "2019-03-30",
    yearEndCenterHandover: false,
    notes: "Initial registration",
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertSucceeds(adminDb.collection("fixed_assets").doc("fa_1").set(fixedPayload));
  await assertFails(
    auditorDb.collection("fixed_assets").doc("fa_1").update({
      assetCode: "WKU-AST-99",
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    adminDb.collection("fixed_assets").doc("fa_1").update({
      assetCode: "WKU-AST-02",
      assetName: "Wireless Microphone Pro",
      quantity: 3,
      condition: "needs_repair",
      notes: "Updated after quarterly count",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(adminDb.collection("fixed_assets").doc("fa_1").delete());
  await assertSucceeds(ownerDb.collection("fixed_assets").doc("fa_1").delete());
});

test("Monthly Consolidated Audit Summaries & Course Inspection Reports enforce RBAC, 5-hour auditor window, and Owner-only delete", async () => {
  await seedApprovedUsers();
  const ts = pastDate(5000);
  const expiredTs = new Date(Date.now() - (5 * 60 * 60 * 1000 + 5 * 60 * 1000));
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();

  const summaryPayload = {
    workspaceId: WORKSPACE_ID,
    documentRefNo: "EOTC/INT-AUDIT/SUM-MONTHLY/2019",
    auditMonth: "መስከረም",
    fiscalYear: "2019 ዓ.ም",
    completionDate: "2019-01-30",
    auditedDepartmentsCount: 10,
    executiveSummary: "የ10ሩ ክፍሎች ወርሃዊ ማጠቃለያ",
    coverageNotes: "10 ክፍሎች ሙሉ በሙሉ ታይተዋል",
    deptStatusTable: "1 | ትምህርት ክፍል | መደበኛ | ተሟልቷል | በጣም ጥሩ | ዝቅተኛ",
    quorumParticipationSummary: "ከፍተኛ ተሳትፎ ታይቷል",
    memberQuestionsTable: "1 | ትምህርት ክፍል | የኮርስ ሰዓት | ምላሽ ተሰጥቷል",
    legalitySummary: "ከቃለ ዓዋዲ ጋር ተጣጥሟል",
    financeAssetSummary: "ደረሰኞች ተረጋግጠዋል",
    followUpPlanSummary: "85% አፈጻጸም",
    agendasTable: "1 | ትምህርት ክፍል | 1 | ዕቅድ ግምገማ | ጽድቋል",
    rootCauseSummary: "የጊዜ አጠቃቀም",
    highRiskCount: 1,
    mediumRiskCount: 2,
    lowRiskCount: 7,
    overallCenterRating: "needs_improvement",
    correctiveActionsTable: "1 | ትምህርት ክፍል | ሰነድ ማሟላት | በወቅቱ ማቅረብ | ተጠሪ | 2019-02-15",
    leadAuditorName: "ዋና ኦዲተር",
    leadAuditorTitle: "ዋና ኦዲተር / ተቆጣጣሪ",
    leadAuditorDate: "2019-01-30",
    auditHeadName: "የኦዲት ኃላፊ",
    auditHeadTitle: "የኦዲት አገልግሎት ኃላፊ",
    auditHeadDate: "2019-01-30",
    centerDirectorName: "የማዕከል ኃላፊ",
    centerDirectorTitle: "የማዕከሉ ዋና አመራር",
    centerDirectorDate: "2019-01-30",
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  // Auditor can create & edit OWN monthly summary within 5h; CANNOT edit Admin's summary or expired summary; Admin/Owner edit anytime; Owner-only delete
  await assertSucceeds(
    auditorDb.collection("monthly_audit_summaries").doc("sum_auditor").set({ ...summaryPayload, createdBy: AUDITOR_UID })
  );
  await assertSucceeds(
    auditorDb.collection("monthly_audit_summaries").doc("sum_auditor").update({
      overallCenterRating: "satisfactory",
      updatedAt: pastDate(2000),
    })
  );
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("monthly_audit_summaries").doc("sum_expired").set({
      ...summaryPayload,
      createdBy: AUDITOR_UID,
      createdAt: expiredTs,
      updatedAt: expiredTs,
    });
  });
  await assertFails(
    auditorDb.collection("monthly_audit_summaries").doc("sum_expired").update({
      overallCenterRating: "satisfactory",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(adminDb.collection("monthly_audit_summaries").doc("sum_1").set(summaryPayload));
  await assertSucceeds(auditorDb.collection("monthly_audit_summaries").where("workspaceId", "==", WORKSPACE_ID).get());
  await assertFails(
    auditorDb.collection("monthly_audit_summaries").doc("sum_1").update({
      overallCenterRating: "satisfactory",
      updatedAt: pastDate(1500),
    })
  );
  await assertSucceeds(
    adminDb.collection("monthly_audit_summaries").doc("sum_1").update({
      overallCenterRating: "satisfactory",
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(adminDb.collection("monthly_audit_summaries").doc("sum_1").delete());
  await assertSucceeds(ownerDb.collection("monthly_audit_summaries").doc("sum_1").delete());
  await assertSucceeds(ownerDb.collection("monthly_audit_summaries").doc("sum_auditor").delete());

  // Course Inspection Report: Auditor can create & edit own within 5 hours, cannot delete; Owner can delete
  const coursePayload = {
    workspaceId: WORKSPACE_ID,
    documentRefNo: "DEPT/AUDIT/COURSE/0001/2019",
    reportDate: "2019-02-10",
    sessionTimeRange: "11:30 - 01:00",
    maleStudentCount: 45,
    femaleStudentCount: 38,
    courseTitle: "ትምህርተ ሃይማኖት ፩",
    teacherName: "መምህር ገብረ ሚካኤል",
    batchName: "1ኛ ዓመት",
    auditObjective: "የትምህርት መርሃግብሩን መፈተሽ",
    auditScope: "የትምህርት ክፍለ ጊዜያትና ዝግጅት",
    findingScheduleCompliance: "በሰዓቱ ተጀምሮ ተጠናቋል",
    findingDogmaAlignment: "ሙሉ በሙሉ ተጣጥሟል",
    findingTeacherPreparedness: "ከፍተኛ ዝግጅት",
    findingMaterialsQuality: "መጻሕፍት ተሟልተዋል",
    findingBylawCompliance: "ሕግጋት ተከብረዋል",
    rootCauseOne: "የአዳራሽ መዘግየት",
    rootCauseTwo: "",
    riskRating: "low",
    feedbackStrengths: "ጠንካራ ተሳትፎ",
    feedbackGaps: "የድምፅ ማጉያ እጥረት",
    feedbackRecommendations: "ተጨማሪ ድምፅ ማጉያ ማቅረብ",
    auditorName: "Approved Auditor",
    auditorDate: "2019-02-10",
    approverName: "የክፍሉ ኃላፊ",
    approverDate: "2019-02-10",
    createdBy: AUDITOR_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  await assertSucceeds(auditorDb.collection("course_inspection_reports").doc("ci_1").set(coursePayload));
  await assertSucceeds(
    auditorDb.collection("course_inspection_reports").doc("ci_1").update({
      maleStudentCount: 48,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(auditorDb.collection("course_inspection_reports").doc("ci_1").delete());
  await assertFails(adminDb.collection("course_inspection_reports").doc("ci_1").delete());
  await assertSucceeds(ownerDb.collection("course_inspection_reports").doc("ci_1").delete());
});

test("Strategic Plan Tasks (ኦዲት ክፍል ዕቅድ) are strictly Owner-only for create, update, and delete", async () => {
  await seedApprovedUsers();
  const ts = pastDate(5000);
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();

  const taskPayload = {
    workspaceId: WORKSPACE_ID,
    divisionCode: "DIV1_MAIN",
    taskCode: "SP-01",
    departmentId: "dept_audit",
    titleAmharic: "የ10ሩ ክፍላት ዓመታዊ ዕቅድ ክትትል",
    kpiMetric: "የተከናወኑ ኢንስፔክሽኖች",
    weightPoints: 20,
    targetCount: 10,
    q1Done: 2,
    q2Done: 0,
    q3Done: 0,
    q4Done: 0,
    status: "in_progress",
    notes: "Q1 started",
    createdBy: OWNER_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  // Admin & Auditor CANNOT create strategic plan tasks
  await assertFails(
    adminDb.collection("strategic_plan_tasks").doc("sp_1").set({ ...taskPayload, createdBy: ADMIN_UID })
  );
  await assertFails(
    auditorDb.collection("strategic_plan_tasks").doc("sp_1").set({ ...taskPayload, createdBy: AUDITOR_UID })
  );

  // Owner CAN create, update, and delete strategic plan tasks
  await assertSucceeds(ownerDb.collection("strategic_plan_tasks").doc("sp_1").set(taskPayload));
  await assertSucceeds(auditorDb.collection("strategic_plan_tasks").where("workspaceId", "==", WORKSPACE_ID).get());

  // Admin CANNOT update strategic plan tasks anymore
  await assertFails(
    adminDb.collection("strategic_plan_tasks").doc("sp_1").update({
      q1Done: 5,
      status: "completed",
      updatedAt: pastDate(2000),
    })
  );

  // Owner CAN update and delete
  await assertSucceeds(
    ownerDb.collection("strategic_plan_tasks").doc("sp_1").update({
      q1Done: 4,
      status: "in_progress",
      updatedAt: pastDate(1500),
    })
  );
  await assertFails(adminDb.collection("strategic_plan_tasks").doc("sp_1").delete());
  await assertSucceeds(ownerDb.collection("strategic_plan_tasks").doc("sp_1").delete());
});

test("Password change fast-path works for Owner and Self even on legacy user docs, and denies non-owner resets", async () => {
  await seedApprovedUsers();
  const LEGACY_UID = "legacy_user_77";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(LEGACY_UID).set({
      uid: LEGACY_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Legacy Member",
      email: "legacy@example.com",
      requestedRole: "auditor",
      role: "auditor",
      status: "approved",
      responsibility: "x".repeat(95), // Legacy >60 chars field
      createdAt: pastDate(10000),
      updatedAt: pastDate(10000),
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const legacyDb = testEnv.authenticatedContext(LEGACY_UID).firestore();

  // Owner CAN reset legacy user's password via fast-path
  await assertSucceeds(
    ownerDb.collection("users").doc(LEGACY_UID).update({
      portalPasswordHash: "pbkdf2_v1$c2FsdDE=$aGFzaDE=",
      passwordResetBy: OWNER_UID,
      passwordUpdatedAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Self CAN change own password via fast-path
  await assertSucceeds(
    legacyDb.collection("users").doc(LEGACY_UID).update({
      portalPasswordHash: "pbkdf2_v1$c2FsdDI=$aGFzaDI=",
      passwordUpdatedAt: pastDate(1500),
      updatedAt: pastDate(1500),
    })
  );

  // Admin CANNOT reset another user's password
  await assertFails(
    adminDb.collection("users").doc(LEGACY_UID).update({
      portalPasswordHash: "pbkdf2_v1$c2FsdDM=$aGFzaDM=",
      passwordResetBy: ADMIN_UID,
      passwordUpdatedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Self CANNOT piggyback role escalation onto password fast-path
  await assertFails(
    legacyDb.collection("users").doc(LEGACY_UID).update({
      portalPasswordHash: "pbkdf2_v1$c2FsdDQ=$aGFzaDQ=",
      role: "owner",
      passwordUpdatedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Self CAN clear own portal password
  await assertSucceeds(
    legacyDb.collection("users").doc(LEGACY_UID).update({
      portalPasswordHash: "",
      passwordUpdatedAt: pastDate(400),
      updatedAt: pastDate(400),
    })
  );

  // Owner CAN clear any user's portal password
  await assertSucceeds(
    ownerDb.collection("users").doc(LEGACY_UID).update({
      portalPasswordHash: "",
      passwordResetBy: OWNER_UID,
      passwordUpdatedAt: pastDate(300),
      updatedAt: pastDate(300),
    })
  );

  // Admin CANNOT clear another user's portal password
  await assertFails(
    adminDb.collection("users").doc(LEGACY_UID).update({
      portalPasswordHash: "",
      passwordResetBy: ADMIN_UID,
      passwordUpdatedAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );
});

test("User Notifications & FCM Device Tokens enforce strict per-recipient and per-device isolation", async () => {
  await seedApprovedUsers();
  const ts = pastDate(4000);
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();

  const notifPayload = {
    workspaceId: WORKSPACE_ID,
    recipientUid: AUDITOR_UID,
    category: "system_security",
    title: "የይለፍ ቃል ተቀይሯል",
    body: "የመግቢያ የይለፍ ቃልዎ በኃላፊ ታድሷል።",
    senderName: "Department Owner",
    senderUid: OWNER_UID,
    threadKey: "security_password",
    deepLinkRoute: "profile",
    deepLinkChannel: "",
    deepLinkTargetId: "",
    imageBase64: "",
    read: false,
    createdAt: ts,
    updatedAt: ts,
  };

  // Owner can create a notification for Auditor
  await assertSucceeds(ownerDb.collection("user_notifications").doc("notif_1").set(notifPayload));

  // Invalid category rejected
  await assertFails(
    ownerDb.collection("user_notifications").doc("notif_bad_cat").set({
      ...notifPayload,
      category: "spam_blast",
    })
  );

  // Recipient (Auditor) CAN list, read, and mark own notification as read
  await assertSucceeds(
    auditorDb.collection("user_notifications")
      .where("workspaceId", "==", WORKSPACE_ID)
      .where("recipientUid", "==", AUDITOR_UID)
      .get()
  );
  await assertSucceeds(
    auditorDb.collection("user_notifications").doc("notif_1").update({
      read: true,
      updatedAt: pastDate(1000),
    })
  );

  // Another user (Admin) CANNOT read or mark Auditor's notifications
  await assertFails(adminDb.collection("user_notifications").doc("notif_1").get());
  await assertFails(
    adminDb.collection("user_notifications").doc("notif_1").update({
      read: false,
      updatedAt: pastDate(500),
    })
  );

  // Recipient CAN delete own notification
  await assertSucceeds(auditorDb.collection("user_notifications").doc("notif_1").delete());

  // FCM Device Tokens: strictly per-user isolation
  const tokenPayload = {
    workspaceId: WORKSPACE_ID,
    uid: AUDITOR_UID,
    token: "fcm_sample_device_token_1234567890abcdef",
    platform: "android",
    appVersion: "1.0.0",
    updatedAt: ts,
  };
  await assertSucceeds(auditorDb.collection("user_device_tokens").doc("auditor_tok_1").set(tokenPayload));
  await assertSucceeds(
    auditorDb.collection("user_device_tokens").doc("auditor_tok_1").update({
      token: "fcm_sample_device_token_refreshed_987654321",
      updatedAt: pastDate(1000),
    })
  );
  // Another user (even Owner/Admin) CANNOT read, spoof, or delete Auditor's device token
  await assertFails(adminDb.collection("user_device_tokens").doc("auditor_tok_1").get());
  await assertFails(ownerDb.collection("user_device_tokens").doc("auditor_tok_1").get());
  await assertFails(
    adminDb.collection("user_device_tokens").doc("spoof_tok").set({
      ...tokenPayload,
      uid: AUDITOR_UID,
    })
  );
  await assertFails(adminDb.collection("user_device_tokens").doc("auditor_tok_1").delete());
  // Token owner CAN delete own token on logout
  await assertSucceeds(auditorDb.collection("user_device_tokens").doc("auditor_tok_1").delete());
});

test("Department Annual Documents & workDescription support scheduledTasksJson updates for Sira Asfetsami without broader edits", async () => {
  await seedApprovedUsers();
  const EXEC_UID = "sira_exec_1";
  const ts = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(EXEC_UID).set({
      uid: EXEC_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "Education Dept Exec",
      email: "exec@example.com",
      requestedRole: "sira_asfetsami",
      role: "sira_asfetsami",
      serviceDepartment: "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("gibi_gubae_departments").doc("dept_education").set({
      workspaceId: WORKSPACE_ID,
      code: "EDU",
      amharicName: "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
      englishName: "Education Department",
      subDivisions: ["ኮርስ"],
      sectors: ["ትምህርት"],
      leaderNamePlaceholder: "Leader",
      secretaryNamePlaceholder: "Secretary",
      bylawMandates: ["Article 10"],
      allocatedBudget: 0,
      spentBudget: 0,
      executionPercent: 0,
      workDescription: "",
      sortOrder: 1,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const execDb = testEnv.authenticatedContext(EXEC_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();

  // Owner updates department workDescription from analyzed annual plan
  await assertSucceeds(
    ownerDb.collection("gibi_gubae_departments").doc("dept_education").update({
      workDescription: "በመስከረምና ጥቅምት መደበኛ ኮርስ ማካሄድ",
      updatedAt: pastDate(3000),
    })
  );

  // Owner creates annual document with workDescription + scheduledTasksJson
  await assertSucceeds(
    ownerDb.collection("department_annual_documents").doc("doc_edu_2019").set({
      workspaceId: WORKSPACE_ID,
      departmentId: "dept_education",
      departmentName: "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
      fiscalYear: "2019 ዓ.ም",
      documentTitle: "የዓመቱ ተግባርና በጀት ሰነድ",
      fileName: "edu_plan_2019.docx",
      extractedPlan: "• [መስከረም] ኮርስ መጀመር",
      extractedBudget: "• መጻሕፍት: 5,000.00 ብር",
      allocatedBudgetBirr: 5000,
      workDescription: "በመስከረምና ጥቅምት መደበኛ ኮርስ ማካሄድ",
      scheduledTasksJson: '[{"id":"t1","taskTitle":"ኮርስ መጀመር","scheduledTimeLabel":"መስከረም","status":"pending"}]',
      uploadedByName: "Department Owner",
      createdBy: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Sira Asfetsami CAN toggle scheduledTasksJson completion status
  await assertSucceeds(
    execDb.collection("department_annual_documents").doc("doc_edu_2019").update({
      scheduledTasksJson: '[{"id":"t1","taskTitle":"ኮርስ መጀመር","scheduledTimeLabel":"መስከረም","status":"completed"}]',
      updatedAt: pastDate(1500),
    })
  );

  // Sira Asfetsami CANNOT tamper with allocatedBudgetBirr or extractedPlan
  await assertFails(
    execDb.collection("department_annual_documents").doc("doc_edu_2019").update({
      allocatedBudgetBirr: 999999,
      updatedAt: pastDate(1000),
    })
  );

  // Auditor CANNOT update scheduledTasksJson
  await assertFails(
    auditorDb.collection("department_annual_documents").doc("doc_edu_2019").update({
      scheduledTasksJson: '[{"id":"t1","taskTitle":"ኮርስ መጀመር","scheduledTimeLabel":"መስከረም","status":"completed"}]',
      updatedAt: pastDate(500),
    })
  );
});

test("Multi-photo finance receipts (<=600k), Admin/Owner annual doc delete, and Owner form notifications from any signed-in user", async () => {
  await seedApprovedUsers();
  const ts = pastDate(5000);
  const VISITOR_UID = "visitor_notify_1";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(VISITOR_UID).set({
      uid: VISITOR_UID,
      workspaceId: WORKSPACE_ID,
      displayName: "New Visitor",
      email: "visitor.notify@example.com",
      requestedRole: "visitor",
      role: "visitor",
      status: "approved",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("system_settings").doc("global").set({
      workspaceId: WORKSPACE_ID,
      fiscalYear: "2019 ዓ.ም",
      leaderTitle: "የኦዲትና ኢንስፔክሽን ክፍል ኃላፊ",
      leaderNamePlaceholder: "Owner",
      gaApprovedBudget: 100000,
      totalPlanPointsTarget: 100,
      breadPriceTiers: "9,10,11,12,15",
      ownerUid: OWNER_UID,
      ownerEmail: "randomuse978@gmail.com",
      updatedBy: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("department_annual_documents").doc("doc_del_admin").set({
      workspaceId: WORKSPACE_ID,
      departmentId: "dept_education",
      departmentName: "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
      fiscalYear: "2019 ዓ.ም",
      documentTitle: "የዓመቱ ሰነድ",
      fileName: "plan.docx",
      extractedPlan: "• ዕቅድ",
      extractedBudget: "• በጀት",
      allocatedBudgetBirr: 1000,
      uploadedByName: "Division Admin",
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const auditorDb = testEnv.authenticatedContext(AUDITOR_UID).firestore();
  const visitorDb = testEnv.authenticatedContext(VISITOR_UID).firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();

  // 1. Multi-photo finance_ledger receipt (>250k and <=600k) succeeds; >600k fails
  const baseFinance = {
    workspaceId: WORKSPACE_ID,
    entryType: "expense",
    category: "ደረሰኝ",
    departmentId: "dept_audit",
    departmentName: "ኦዲት ክፍል",
    description: "የመሳሪያ ግዢ ደረሰኝ",
    amount: 1250.5,
    entryDate: "2019-06-02",
    minutesRef: "MIN-99",
    unplannedFlag: false,
    settledFlag: true,
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertSucceeds(
    adminDb.collection("finance_ledger").doc("fin_multi_ok").set({
      ...baseFinance,
      receiptPhotoBase64: "A".repeat(320000),
    })
  );
  await assertFails(
    adminDb.collection("finance_ledger").doc("fin_multi_too_big").set({
      ...baseFinance,
      receiptPhotoBase64: "A".repeat(600001),
    })
  );
  // Admin can update receiptPhotoBase64 on existing entry
  await assertSucceeds(
    adminDb.collection("finance_ledger").doc("fin_multi_ok").update({
      receiptPhotoBase64: "B".repeat(450000),
      updatedAt: pastDate(1000),
    })
  );

  // 2. Auditor & Visitor CANNOT delete department_annual_documents; Admin CAN delete
  await assertFails(auditorDb.collection("department_annual_documents").doc("doc_del_admin").delete());
  await assertFails(visitorDb.collection("department_annual_documents").doc("doc_del_admin").delete());
  await assertSucceeds(adminDb.collection("department_annual_documents").doc("doc_del_admin").delete());

  // 3. Visitor and Pending user CAN send form submission notification to Owner (getOwnerUid()),
  //    but CANNOT notify arbitrary non-owner users
  const ownerAlert = {
    workspaceId: WORKSPACE_ID,
    recipientUid: OWNER_UID,
    category: "system_security",
    title: "አዲስ ቅጽ ቀርቧል",
    body: "አዲስ ተጠቃሚ ተመዝግቧል።",
    senderName: "New Visitor",
    senderUid: VISITOR_UID,
    threadKey: "form_submission_reg",
    deepLinkRoute: "profile",
    deepLinkChannel: "",
    deepLinkTargetId: "",
    imageBase64: "",
    read: false,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertSucceeds(visitorDb.collection("user_notifications").doc("notif_vis_owner").set(ownerAlert));
  await assertSucceeds(
    pendingDb.collection("user_notifications").doc("notif_pend_owner").set({
      ...ownerAlert,
      senderUid: PENDING_UID,
      senderName: "Pending Applicant",
    })
  );
  await assertFails(
    visitorDb.collection("user_notifications").doc("notif_vis_auditor").set({
      ...ownerAlert,
      recipientUid: AUDITOR_UID,
    })
  );
  await assertFails(
    pendingDb.collection("user_notifications").doc("notif_pend_admin").set({
      ...ownerAlert,
      recipientUid: ADMIN_UID,
      senderUid: PENDING_UID,
    })
  );
});


