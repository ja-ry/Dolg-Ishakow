package com.dolg.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

class FirebaseRepository {
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    fun currentUid(): String? = auth.currentUser?.uid
    suspend fun signIn(email: String, password: String) = auth.signInWithEmailAndPassword(email.trim(), password).await()
    fun signOut() = auth.signOut()

    suspend fun loadMemberName(uid: String): String {
        val doc = db.collection("members").document(uid).get().await()
        check(doc.exists()) { "Аккаунт не добавлен администратором в список сотрудников" }
        return doc.getString("name") ?: error("У аккаунта не указано имя сотрудника")
    }

    fun listenOperations(onUpdate: (List<Operation>) -> Unit, onError: (String) -> Unit) =
        db.collection("operations").orderBy("createdAt", Query.Direction.DESCENDING).addSnapshotListener { snap, error ->
            if (error != null) { onError(error.localizedMessage ?: "Ошибка загрузки операций"); return@addSnapshotListener }
            onUpdate(snap?.documents.orEmpty().mapNotNull { doc -> doc.toObject(Operation::class.java)?.copy(id = doc.id) })
        }

    suspend fun addOperation(operation: Operation) {
        val uid = currentUid() ?: error("Требуется авторизация")
        require(operation.amountKopecks > 0) { "Сумма должна быть больше нуля" }
        val payload = operation.copy(authorUid = uid)
        db.collection("operations").add(payload).await()
    }

    fun listenMessages(onUpdate: (List<ChatMessage>) -> Unit, onError: (String) -> Unit) =
        db.collection("messages").orderBy("createdAt", Query.Direction.ASCENDING).limitToLast(200)
            .addSnapshotListener { snap, error ->
                if (error != null) { onError(error.localizedMessage ?: "Ошибка чата"); return@addSnapshotListener }
                onUpdate(snap?.documents.orEmpty().mapNotNull { doc -> doc.toObject(ChatMessage::class.java)?.copy(id = doc.id) })
            }

    suspend fun sendMessage(text: String, name: String) {
        val uid = currentUid() ?: error("Требуется авторизация")
        require(text.isNotBlank())
        db.collection("messages").add(ChatMessage(text = text.trim(), senderUid = uid, senderName = name)).await()
    }
}
