package com.bonustrack02.data.repository

import com.bonustrack02.domain.model.LotteryDraw
import com.bonustrack02.domain.model.LotteryDrawSnapshot
import com.bonustrack02.domain.repository.LotteryDrawRepository
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject

class LotteryDrawRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
) : LotteryDrawRepository {
    private val draws get() = firestore.collection("draws")

    override suspend fun getLatestDraw(): LotteryDrawSnapshot = readWithCache { source ->
        val result = draws.orderBy("round", Query.Direction.DESCENDING)
            .limit(1)
            .get(source)
            .await()
        val document = result.documents.firstOrNull()
            ?: throw NoSuchElementException("No published lottery draw")
        LotteryDrawSnapshot(document.toDraw(), result.metadata.isFromCache)
    }

    override suspend fun getDraw(round: Int): LotteryDrawSnapshot {
        require(round > 0)
        val reference = draws.document(round.toString())
        val cached = try {
            reference.get(Source.CACHE).await()
        } catch (error: FirebaseFirestoreException) {
            // A document not present in the local cache produces UNAVAILABLE.
            if (error.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw error
            null
        }
        if (cached != null && cached.exists()) {
            return LotteryDrawSnapshot(cached.toDraw(), isFromCache = true)
        }
        return readWithCache { source ->
            val document = reference.get(source).await()
            LotteryDrawSnapshot(document.toDraw(), document.metadata.isFromCache)
        }
    }

    // Firestore persists previously read draws on Android. Bound the initial server wait
    // so that an offline user can still compare against those saved results promptly.
    private suspend fun readWithCache(
        read: suspend (Source) -> LotteryDrawSnapshot,
    ): LotteryDrawSnapshot {
        return withTimeoutOrNull(10_000) {
            try {
                read(Source.DEFAULT)
            } catch (error: FirebaseFirestoreException) {
                if (error.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw error
                null
            }
        } ?: read(Source.CACHE)
    }

    private fun DocumentSnapshot.toDraw(): LotteryDraw {
        check(exists()) { "Lottery draw does not exist: $id" }
        val round = (get("round") as? Long)?.toIntExact()
            ?: error("Missing draw round")
        check(id == round.toString()) { "Mismatched draw round" }
        val numbers = (get("numbers") as? List<*>)?.map {
            (it as? Long)?.toIntExact() ?: error("Invalid lottery number")
        } ?: error("Missing lottery numbers")
        return LotteryDraw(
            round = round,
            drawDate = LocalDate.parse(getString("drawDate") ?: error("Missing draw date")),
            numbers = numbers.sorted(),
            bonusNumber = (get("bonusNumber") as? Long)?.toIntExact()
                ?: error("Missing bonus number"),
        )
    }

    private fun Long.toIntExact(): Int = Math.toIntExact(this)
}
