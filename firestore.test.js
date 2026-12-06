const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_erp_owner";
const BOB_UID = "bob_other_user";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

test("Unauthenticated user cannot read or write any ERP collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("products").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_1")
      .set({
        userId: ALICE_UID,
        name: "Unauthorized Product",
        categoryId: "cat_1",
        categoryName: "Electronics",
        purchasePrice: 100,
        sellingPrice: 150,
        stockQty: 10,
        reorderLevel: 2,
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's tenant data", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .doc("cat_1")
      .set({
        userId: ALICE_UID,
        name: "Hardware",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("categories").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .doc("cat_1")
      .update({ name: "Hijacked", updatedAt: pastDate(1000) })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .doc("cat_1")
      .delete()
  );
});

test("Product validation rejects negative stock, negative prices, extra ghost fields, and @DocumentId 'id'", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(5000);

  // Valid product create
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_1")
      .set({
        userId: ALICE_UID,
        name: "Wireless Scanner",
        sku: "SKU-101",
        categoryId: "cat_1",
        categoryName: "Hardware",
        purchasePrice: 1200,
        sellingPrice: 1850,
        stockQty: 25,
        reorderLevel: 5,
        unit: "pcs",
        lastStockUpdatedAt: now,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Valid partial stock update
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_1")
      .update({
        stockQty: 20,
        lastStockUpdatedAt: pastDate(1000),
        updatedAt: pastDate(1000),
      })
  );

  // Reject negative stock
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_1")
      .update({
        stockQty: -1,
        updatedAt: pastDate(1000),
      })
  );

  // Reject @DocumentId 'id' inside payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_2")
      .set({
        id: "prod_2",
        userId: ALICE_UID,
        name: "Invalid ID Field",
        categoryId: "cat_1",
        categoryName: "Hardware",
        purchasePrice: 10,
        sellingPrice: 20,
        stockQty: 5,
        reorderLevel: 1,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Reject shadow/ghost field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("products")
      .doc("prod_3")
      .set({
        userId: ALICE_UID,
        name: "Ghost",
        categoryId: "cat_1",
        categoryName: "Hardware",
        purchasePrice: 10,
        sellingPrice: 20,
        stockQty: 5,
        reorderLevel: 1,
        isVerified: true,
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Sales invoice and purchase terminal state rules and audit log immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sales_invoices")
      .doc("inv_1")
      .set({
        userId: ALICE_UID,
        invoiceNumber: "INV-1001",
        customerId: "cust_1",
        customerName: "Walk-in Customer",
        customerPhone: "",
        employeeId: "emp_1",
        employeeName: "Admin",
        items: [
          {
            productId: "prod_1",
            productName: "Scanner",
            quantity: 2,
            unitPrice: 1850,
            lineTotal: 3700,
          },
        ],
        totalAmount: 3700,
        amountPaid: 1000,
        paymentStatus: "PENDING",
        paymentMethod: "UPI",
        invoiceDate: now,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Partial payment update allowed on PENDING invoice
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sales_invoices")
      .doc("inv_1")
      .update({
        amountPaid: 3700,
        paymentStatus: "PAID",
        paymentMethod: "UPI",
        updatedAt: pastDate(1000),
      })
  );

  // Cannot update an already PAID invoice (only PENDING -> PAID/CANCELLED or CANCELLED lock)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sales_invoices")
      .doc("inv_1")
      .update({
        amountPaid: 0,
        paymentStatus: "PENDING",
        updatedAt: pastDate(500),
      })
  );

  // Audit log is append-only
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("audit_logs")
      .doc("log_1")
      .set({
        userId: ALICE_UID,
        actorName: "Admin",
        actorRole: "ADMIN",
        action: "CREATE_INVOICE",
        entityType: "sales_invoice",
        entityId: "inv_1",
        summary: "Created INV-1001",
        createdAt: now,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("audit_logs")
      .doc("log_1")
      .delete()
  );
});

test("Future timestamp rejected on create", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const future = new Date(Date.now() + 60000);

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("expenses")
      .doc("exp_1")
      .set({
        userId: ALICE_UID,
        employeeName: "Admin",
        category: "Rent",
        description: "Office Rent",
        amount: 25000,
        paymentMethod: "BANK_TRANSFER",
        expenseDate: future,
        createdAt: future,
        updatedAt: future,
      })
  );
});

test("Storefront integrations and synced orders enforce schema, ownership, and status updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("storefront_integrations")
      .doc("store_web_1")
      .set({
        userId: ALICE_UID,
        storeName: "NexERP Official Webstore",
        platform: "CUSTOM_REST",
        endpointUrl: "https://shop.example.com/api/orders",
        apiKeyHeader: "Bearer test-token",
        autoSyncEnabled: true,
        autoProcessOrders: true,
        ordersProcessedCount: 0,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Invalid platform rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("storefront_integrations")
      .doc("store_bad")
      .set({
        userId: ALICE_UID,
        storeName: "Bad Store",
        platform: "UNKNOWN_PLATFORM",
        autoSyncEnabled: true,
        autoProcessOrders: true,
        ordersProcessedCount: 0,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Create valid synced storefront order
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("storefront_orders")
      .doc("ord_web_9001")
      .set({
        userId: ALICE_UID,
        externalOrderId: "WEB-9001",
        integrationId: "store_web_1",
        storeName: "NexERP Official Webstore",
        customerName: "Ananya Verma",
        customerPhone: "+91 98111 00001",
        customerEmail: "ananya@example.com",
        items: [
          {
            productId: "prod_scanner_01",
            sku: "NX-101",
            productName: "2D Wireless Barcode Scanner",
            quantity: 1,
            unitPrice: 2499,
            lineTotal: 2499,
          },
        ],
        totalAmount: 2499,
        paymentStatus: "PAID",
        paymentMethod: "UPI",
        syncStatus: "PENDING",
        orderedAt: now,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Allowed update to PROCESSED + linkedInvoiceId
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("storefront_orders")
      .doc("ord_web_9001")
      .update({
        syncStatus: "PROCESSED",
        linkedInvoiceId: "inv_web_ord_web_9001",
        updatedAt: pastDate(1000),
      })
  );

  // Cross-user isolation blocks Bob
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("storefront_orders")
      .get()
  );

  // Disallow mutating totalAmount or externalOrderId after creation
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("storefront_orders")
      .doc("ord_web_9001")
      .update({
        totalAmount: 1,
        updatedAt: pastDate(500),
      })
  );
});

test("Business settings allow company verification and onboarding fields while rejecting invalid status enums", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(4000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("business")
      .set({
        userId: ALICE_UID,
        businessName: "Kaveri Electronics Pvt Ltd",
        businessAddress: "42 Indiranagar, Bengaluru",
        businessPhone: "+91 98450 11223",
        businessEmail: "billing@kaverielectronics.in",
        currencySymbol: "₹",
        themeMode: "SYSTEM",
        activeRole: "ADMIN",
        companyType: "HYBRID",
        registrationNumber: "29AABCU9603R1ZM",
        taxId: "AABCU9603R",
        websiteUrl: "https://kaverielectronics.in",
        verificationStatus: "VERIFIED",
        companySetupCompleted: true,
        onboardingCompleted: false,
        startupStage: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("business")
      .update({
        onboardingCompleted: true,
        updatedAt: pastDate(1000),
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("business")
      .update({
        verificationStatus: "FAKE_STATUS",
        updatedAt: pastDate(500),
      })
  );
});


