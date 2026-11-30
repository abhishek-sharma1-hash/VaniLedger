package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map

/**
 * Real-time cloud sync & Email/Password authentication repository.
 *
 * Schema strictly mirrors firestore.rules and firebase-blueprint.json:
 * - /users/{userId}
 * - /users/{userId}/transactions/{transactionId}
 * - /users/{userId}/inventory/{itemId}
 * - /users/{userId}/customers/{customerId}
 */
class FirestoreSyncRepository(
    private val db: FirebaseFirestore = Firebase.firestore,
    private val auth: FirebaseAuth = Firebase.auth
) {

    fun currentUser(): FirebaseUser? = auth.currentUser

    fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    // -------------------------------------------------------------------------
    // Authentication (Email & Password + Account Deletion)
    // -------------------------------------------------------------------------

    suspend fun signUpWithEmail(email: String, password: String): Result<FirebaseUser> {
        return try {
            val result = auth.createUserWithEmailAndPassword(email.trim(), password).awaitTask()
            val user = result.user ?: return Result.failure(IllegalStateException("Account creation did not return a user."))
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapAuthErrorToUserMessage(e), e))
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser> {
        return try {
            val result = auth.signInWithEmailAndPassword(email.trim(), password).awaitTask()
            val user = result.user ?: return Result.failure(IllegalStateException("Sign-in did not return a user."))
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapAuthErrorToUserMessage(e), e))
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return try {
            auth.sendPasswordResetEmail(email.trim()).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapAuthErrorToUserMessage(e), e))
        }
    }

    /**
     * Permanently deletes the shopkeeper's cloud data (transactions, inventory,
     * customers, profile) and then deletes their authentication account.
     */
    suspend fun deleteAccountAndAllData(passwordForReauth: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("No signed-in account found."))
        val uid = user.uid
        return try {
            val email = user.email.orEmpty()
            if (email.isNotBlank() && passwordForReauth.isNotBlank()) {
                val credential = EmailAuthProvider.getCredential(email, passwordForReauth)
                user.reauthenticate(credential).awaitTask()
            }

            // Delete subcollections first while user is still authenticated
            deleteCollectionDocs(uid, COLLECTION_TRANSACTIONS)
            deleteCollectionDocs(uid, COLLECTION_INVENTORY)
            deleteCollectionDocs(uid, COLLECTION_CUSTOMERS)

            // Delete root profile doc
            runCatching {
                db.collection(COLLECTION_USERS).document(uid).delete().awaitTask()
            }

            // Delete auth account
            user.delete().awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapAuthErrorToUserMessage(e), e))
        }
    }

    private suspend fun deleteCollectionDocs(userId: String, subcollection: String) {
        val colRef = db.collection(COLLECTION_USERS).document(userId).collection(subcollection)
        val snapshot = runCatching { colRef.get().awaitTask() }.getOrNull() ?: return
        snapshot.documents.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { doc -> batch.delete(doc.reference) }
            batch.commit().awaitTask()
        }
    }

    fun signOut() {
        auth.signOut()
    }

    // -------------------------------------------------------------------------
    // Real-Time Listeners (strictly gated by authenticated userId)
    // -------------------------------------------------------------------------

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        return db.collection(COLLECTION_USERS)
            .document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null else snapshot.toUserProfile()
            }
    }

    fun observeTransactions(userId: String): Flow<List<LedgerTransaction>> {
        return db.collection(COLLECTION_USERS)
            .document(userId)
            .collection(COLLECTION_TRANSACTIONS)
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .snapshots()
            .map { querySnapshot ->
                querySnapshot.documents.mapNotNull { it.toLedgerTransaction() }
            }
    }

    fun observeInventory(userId: String): Flow<List<InventoryItem>> {
        return db.collection(COLLECTION_USERS)
            .document(userId)
            .collection(COLLECTION_INVENTORY)
            .snapshots()
            .map { querySnapshot ->
                querySnapshot.documents.mapNotNull { it.toInventoryItem() }
            }
    }

    fun observeCustomers(userId: String): Flow<List<CustomerProfile>> {
        return db.collection(COLLECTION_USERS)
            .document(userId)
            .collection(COLLECTION_CUSTOMERS)
            .snapshots()
            .map { querySnapshot ->
                querySnapshot.documents.mapNotNull { it.toCustomerProfile() }
            }
    }

    // -------------------------------------------------------------------------
    // Profile CRUD (/users/{userId})
    // -------------------------------------------------------------------------

    suspend fun hasCompletedProfile(userId: String): Result<Boolean> {
        val path = "$COLLECTION_USERS/$userId"
        return try {
            val snapshot = db.collection(COLLECTION_USERS).document(userId).get().awaitTask()
            val profile = if (snapshot.exists()) snapshot.toUserProfile() else null
            Result.success(profile?.isRegistrationComplete == true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.GET, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    suspend fun saveUserProfile(userId: String, profile: UserProfile): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId"
        return try {
            val docRef = db.collection(COLLECTION_USERS).document(userId)
            val existingSnapshot = docRef.get().awaitTask()
            val safeEmail = profile.email.trim()
                .ifBlank { auth.currentUser?.email.orEmpty().trim() }
                .take(150)

            val safeFullName = profile.fullName.trim().ifBlank { "Shopkeeper" }.take(100)
            val safeUsername = profile.username.trim().ifBlank { safeEmail.substringBefore("@").ifBlank { "shopkeeper" } }.take(50)
            val safePhone = profile.phoneNumber.trim().ifBlank { "0000000000" }.take(20)
            val safeDob = profile.dateOfBirth.trim().ifBlank { "01/01/1990" }.take(30)
            val safeStoreName = profile.storeName.trim().ifBlank { "My Kirana Store" }.take(120)
            val safeStoreCategory = profile.storeCategory.trim().ifBlank { "Kirana & Grocery" }.take(80)
            val safeStoreAddress = profile.storeAddress.trim().ifBlank { "Main Market" }.take(250)
            val safeStoreCity = profile.storeCity.trim().ifBlank { "India" }.take(80)
            val safeUpiId = profile.upiId.trim().take(100)
            val safeGstin = profile.gstin.trim().take(20)
            val safePhoto = profile.profilePhotoBase64.take(145_000)

            if (!existingSnapshot.exists()) {
                val safeProvider = if (profile.authProvider == "Google") "Google" else "Email"
                val createPayload = hashMapOf<String, Any?>(
                    "userId" to userId,
                    "fullName" to safeFullName,
                    "username" to safeUsername,
                    "email" to safeEmail,
                    "phoneNumber" to safePhone,
                    "dateOfBirth" to safeDob,
                    "authProvider" to safeProvider,
                    "storeName" to safeStoreName,
                    "storeCategory" to safeStoreCategory,
                    "storeAddress" to safeStoreAddress,
                    "storeCity" to safeStoreCity,
                    "upiId" to safeUpiId,
                    "gstin" to safeGstin,
                    "profilePhotoBase64" to safePhoto,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).awaitTask()
            } else {
                val updatePayload = hashMapOf<String, Any?>(
                    "fullName" to safeFullName,
                    "username" to safeUsername,
                    "email" to safeEmail,
                    "phoneNumber" to safePhone,
                    "dateOfBirth" to safeDob,
                    "storeName" to safeStoreName,
                    "storeCategory" to safeStoreCategory,
                    "storeAddress" to safeStoreAddress,
                    "storeCity" to safeStoreCity,
                    "upiId" to safeUpiId,
                    "gstin" to safeGstin,
                    "profilePhotoBase64" to safePhoto,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).awaitTask()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    suspend fun updateProfilePhoto(userId: String, photoBase64: String, fallbackProfile: UserProfile): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId"
        return try {
            val docRef = db.collection(COLLECTION_USERS).document(userId)
            val snapshot = docRef.get().awaitTask()
            if (snapshot.exists()) {
                docRef.update(
                    mapOf(
                        "profilePhotoBase64" to photoBase64.take(145_000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()
                Result.success(Unit)
            } else {
                saveUserProfile(userId, fallbackProfile.copy(profilePhotoBase64 = photoBase64))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    // -------------------------------------------------------------------------
    // Customer Profiles CRUD (/users/{userId}/customers/{customerId})
    // -------------------------------------------------------------------------

    suspend fun saveCustomerProfile(
        userId: String,
        customer: CustomerProfile,
        isExisting: Boolean = false
    ): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$COLLECTION_CUSTOMERS/${customer.id}"
        return try {
            val docRef = db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(COLLECTION_CUSTOMERS)
                .document(customer.id)

            val safeName = customer.name.trim().take(100)
            val safePhone = customer.phone.trim().take(20)
            val safeAddress = customer.address.trim().take(250)
            val safeNotes = customer.notes.trim().take(300)

            val createPayload = hashMapOf<String, Any?>(
                "userId" to userId,
                "name" to safeName,
                "phone" to safePhone,
                "address" to safeAddress,
                "notes" to safeNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (isExisting) {
                val updatePayload = mapOf(
                    "name" to safeName,
                    "phone" to safePhone,
                    "address" to safeAddress,
                    "notes" to safeNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                try {
                    docRef.update(updatePayload).awaitTask()
                } catch (_: Exception) {
                    docRef.set(createPayload).awaitTask()
                }
            } else {
                docRef.set(createPayload).awaitTask()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    suspend fun deleteCustomerAndTransactions(
        userId: String,
        customerId: String?,
        transactionIds: List<String>
    ): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$COLLECTION_CUSTOMERS/${customerId ?: "by_name"}"
        return try {
            val userDoc = db.collection(COLLECTION_USERS).document(userId)
            if (!customerId.isNullOrBlank()) {
                runCatching {
                    userDoc.collection(COLLECTION_CUSTOMERS).document(customerId).delete().awaitTask()
                }
            }
            if (transactionIds.isNotEmpty()) {
                val txCol = userDoc.collection(COLLECTION_TRANSACTIONS)
                transactionIds.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { txId -> batch.delete(txCol.document(txId)) }
                    batch.commit().awaitTask()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    suspend fun updateCustomerNameAcrossTransactions(
        userId: String,
        oldName: String,
        newName: String,
        newPhone: String,
        transactions: List<LedgerTransaction>
    ): Result<Unit> {
        val matching = transactions.filter { it.customerName.trim().equals(oldName.trim(), ignoreCase = true) }
        if (matching.isEmpty()) return Result.success(Unit)
        val path = "$COLLECTION_USERS/$userId/$COLLECTION_TRANSACTIONS"
        return try {
            val colRef = db.collection(COLLECTION_USERS).document(userId).collection(COLLECTION_TRANSACTIONS)
            matching.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { tx ->
                    batch.update(
                        colRef.document(tx.id),
                        mapOf(
                            "customerName" to newName.trim().take(100),
                            "customerPhone" to newPhone.trim().ifBlank { tx.customerPhone }.take(20),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().awaitTask()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    // -------------------------------------------------------------------------
    // Transactions + Atomic Live Inventory Deduction
    // -------------------------------------------------------------------------

    suspend fun addTransactionAndDeductStock(
        userId: String,
        transaction: LedgerTransaction,
        deductions: List<StockDeductionPreview>
    ): Result<Unit> {
        val txPath = "$COLLECTION_USERS/$userId/$COLLECTION_TRANSACTIONS/${transaction.id}"
        return try {
            val userDoc = db.collection(COLLECTION_USERS).document(userId)
            val txRef = userDoc.collection(COLLECTION_TRANSACTIONS).document(transaction.id)

            val txPayload = hashMapOf<String, Any?>(
                "userId" to userId,
                "customerName" to transaction.customerName.trim().take(100),
                "customerPhone" to transaction.customerPhone.trim().take(20),
                "amount" to transaction.amount.coerceIn(0.01, 100_000_000.0),
                "type" to transaction.type.name,
                "itemsNote" to transaction.itemsNote.trim().ifBlank { "Store items" }.take(500),
                "reminderSent" to transaction.reminderSent,
                "timestampMillis" to transaction.timestampMillis.coerceAtLeast(1L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(txRef, txPayload)

            deductions.forEach { deduction ->
                val invRef = userDoc.collection(COLLECTION_INVENTORY).document(deduction.itemId)
                batch.update(
                    invRef,
                    mapOf(
                        "quantity" to deduction.remainingQuantity.coerceIn(0.0, 1_000_000.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            try {
                batch.commit().awaitTask()
            } catch (batchErr: Exception) {
                if (batchErr is CancellationException) throw batchErr
                // Fallback if an inventory item doc was created locally first: still persist transaction & update existing inventory docs
                txRef.set(txPayload).awaitTask()
                deductions.forEach { deduction ->
                    runCatching {
                        userDoc.collection(COLLECTION_INVENTORY)
                            .document(deduction.itemId)
                            .update(
                                mapOf(
                                    "quantity" to deduction.remainingQuantity.coerceIn(0.0, 1_000_000.0),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            .awaitTask()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.CREATE, txPath)
            Result.failure(IllegalStateException(message, e))
        }
    }

    suspend fun markReminderSent(
        userId: String,
        transactionId: String,
        customerPhone: String
    ): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$COLLECTION_TRANSACTIONS/$transactionId"
        return try {
            db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(COLLECTION_TRANSACTIONS)
                .document(transactionId)
                .update(
                    mapOf(
                        "reminderSent" to true,
                        "customerPhone" to customerPhone.trim().take(20),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    suspend fun deleteTransaction(userId: String, transactionId: String): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$COLLECTION_TRANSACTIONS/$transactionId"
        return try {
            db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(COLLECTION_TRANSACTIONS)
                .document(transactionId)
                .delete()
                .awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    suspend fun clearAllTransactions(userId: String, transactionIds: List<String>): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$COLLECTION_TRANSACTIONS"
        return try {
            val colRef = db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(COLLECTION_TRANSACTIONS)

            transactionIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { txId ->
                    batch.delete(colRef.document(txId))
                }
                batch.commit().awaitTask()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    // -------------------------------------------------------------------------
    // Inventory CRUD (/users/{userId}/inventory/{itemId})
    // -------------------------------------------------------------------------

    suspend fun saveInventoryItem(
        userId: String,
        item: InventoryItem,
        isExisting: Boolean = false
    ): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$COLLECTION_INVENTORY/${item.id}"
        return try {
            val docRef = db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(COLLECTION_INVENTORY)
                .document(item.id)

            val safeName = item.name.trim().take(120)
            val safeAliases = item.aliases.trim().take(200)
            val safeCategory = item.category.trim().ifBlank { "Other" }.take(80)
            val safeQuantity = item.quantity.coerceIn(0.0, 1_000_000.0)
            val safeUnit = item.unit.trim().ifBlank { "kg" }.take(30)
            val safeUnitPrice = item.unitPrice.coerceIn(0.0, 10_000_000.0)
            val safeLowThreshold = item.lowStockThreshold.coerceIn(0.0, 1_000_000.0)
            val safeExpiry = item.expiryDateMillis?.coerceAtLeast(0L)

            val createPayload = hashMapOf<String, Any?>(
                "userId" to userId,
                "name" to safeName,
                "aliases" to safeAliases,
                "category" to safeCategory,
                "quantity" to safeQuantity,
                "unit" to safeUnit,
                "unitPrice" to safeUnitPrice,
                "lowStockThreshold" to safeLowThreshold,
                "expiryDateMillis" to safeExpiry,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (isExisting) {
                val updatePayload = hashMapOf<String, Any?>(
                    "name" to safeName,
                    "aliases" to safeAliases,
                    "category" to safeCategory,
                    "quantity" to safeQuantity,
                    "unit" to safeUnit,
                    "unitPrice" to safeUnitPrice,
                    "lowStockThreshold" to safeLowThreshold,
                    "expiryDateMillis" to safeExpiry,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                try {
                    docRef.update(updatePayload).awaitTask()
                } catch (_: Exception) {
                    docRef.set(createPayload).awaitTask()
                }
            } else {
                docRef.set(createPayload).awaitTask()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    suspend fun updateInventoryQuantity(
        userId: String,
        itemId: String,
        newQuantity: Double
    ): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$COLLECTION_INVENTORY/$itemId"
        return try {
            db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(COLLECTION_INVENTORY)
                .document(itemId)
                .update(
                    mapOf(
                        "quantity" to newQuantity.coerceIn(0.0, 1_000_000.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    suspend fun deleteInventoryItem(userId: String, itemId: String): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$COLLECTION_INVENTORY/$itemId"
        return try {
            db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(COLLECTION_INVENTORY)
                .document(itemId)
                .delete()
                .awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(IllegalStateException(message, e))
        }
    }

    // -------------------------------------------------------------------------
    // Safe Snapshot Deserialization
    // -------------------------------------------------------------------------

    private fun DocumentSnapshot.toUserProfile(): UserProfile {
        return UserProfile(
            fullName = getString("fullName").orEmpty(),
            username = getString("username").orEmpty(),
            email = getString("email").orEmpty(),
            phoneNumber = getString("phoneNumber").orEmpty(),
            dateOfBirth = getString("dateOfBirth").orEmpty(),
            authProvider = getString("authProvider").orEmpty().ifBlank { "Email" },
            storeName = getString("storeName").orEmpty(),
            storeCategory = getString("storeCategory").orEmpty().ifBlank { "Kirana & Grocery" },
            storeAddress = getString("storeAddress").orEmpty(),
            storeCity = getString("storeCity").orEmpty(),
            upiId = getString("upiId").orEmpty(),
            gstin = getString("gstin").orEmpty(),
            profilePhotoBase64 = getString("profilePhotoBase64").orEmpty()
        )
    }

    private fun DocumentSnapshot.toLedgerTransaction(): LedgerTransaction? {
        val customerName = getString("customerName") ?: return null
        val amount = getDouble("amount") ?: return null
        val typeRaw = getString("type") ?: TransactionType.CREDIT.name
        val type = runCatching { TransactionType.valueOf(typeRaw) }.getOrDefault(TransactionType.CREDIT)
        val estimatedUpdated = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time
        val timestampMillis = getLong("timestampMillis") ?: estimatedUpdated ?: System.currentTimeMillis()
        return LedgerTransaction(
            id = id,
            customerName = customerName,
            customerPhone = getString("customerPhone").orEmpty(),
            amount = amount,
            type = type,
            itemsNote = getString("itemsNote").orEmpty(),
            timestampMillis = timestampMillis,
            reminderSent = getBoolean("reminderSent") ?: false
        )
    }

    private fun DocumentSnapshot.toInventoryItem(): InventoryItem? {
        val name = getString("name") ?: return null
        val quantity = getDouble("quantity") ?: return null
        val updatedMillis = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: System.currentTimeMillis()
        return InventoryItem(
            id = id,
            name = name,
            aliases = getString("aliases").orEmpty(),
            category = getString("category").orEmpty().ifBlank { "Grains & Flour" },
            quantity = quantity,
            unit = getString("unit").orEmpty().ifBlank { "kg" },
            unitPrice = getDouble("unitPrice") ?: 0.0,
            lowStockThreshold = getDouble("lowStockThreshold") ?: 5.0,
            expiryDateMillis = getLong("expiryDateMillis"),
            updatedAtMillis = updatedMillis
        )
    }

    private fun DocumentSnapshot.toCustomerProfile(): CustomerProfile? {
        val name = getString("name") ?: return null
        val updatedMillis = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: System.currentTimeMillis()
        return CustomerProfile(
            id = id,
            name = name,
            phone = getString("phone").orEmpty(),
            address = getString("address").orEmpty(),
            notes = getString("notes").orEmpty(),
            updatedAtMillis = updatedMillis
        )
    }

    companion object {
        private const val COLLECTION_USERS = "users"
        private const val COLLECTION_TRANSACTIONS = "transactions"
        private const val COLLECTION_INVENTORY = "inventory"
        private const val COLLECTION_CUSTOMERS = "customers"
    }
}
