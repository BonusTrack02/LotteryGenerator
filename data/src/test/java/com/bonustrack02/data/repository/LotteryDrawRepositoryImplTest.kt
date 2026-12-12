package com.bonustrack02.data.repository

import android.util.SparseArray
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SnapshotMetadata
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class LotteryDrawRepositoryImplTest {
    companion object {
        @BeforeClass
        @JvmStatic
        fun initializeFirestoreErrorCodes() {
            // The enum initializes an Android SparseArray. These JVM tests use its enum
            // constants directly, so the platform-only lookup table is not needed here.
            mockConstruction(SparseArray::class.java).use {
                FirebaseFirestoreException.Code.values()
            }
        }
    }

    private val firestore = mock(FirebaseFirestore::class.java)
    private val collection = mock(CollectionReference::class.java)
    private val reference = mock(DocumentReference::class.java)
    private val repository = LotteryDrawRepositoryImpl(firestore)

    @Before
    fun setUp() {
        `when`(firestore.collection("draws")).thenReturn(collection)
        `when`(collection.document("1249")).thenReturn(reference)
    }

    @Test
    fun repeatedCachedRoundReadsNeverRequestTheServer() = runBlocking<Unit> {
        doReturn(completedTask(drawDocument(1249, true))).`when`(reference).get(Source.CACHE)

        repeat(2) {
            val result = repository.getDraw(1249)
            assertEquals(1249, result.draw.round)
            assertTrue(result.isFromCache)
        }

        verify(reference, times(2)).get(Source.CACHE)
        verify(reference, never()).get(Source.DEFAULT)
        verify(reference, never()).get(Source.SERVER)
    }

    @Test
    fun cacheMissFetchesOnceAndSubsequentReadUsesTheSavedDocument() = runBlocking<Unit> {
        val missing = firestoreError(FirebaseFirestoreException.Code.UNAVAILABLE)
        doReturn(
            failedTask<DocumentSnapshot>(missing),
            completedTask(drawDocument(1249, true)),
        ).`when`(reference).get(Source.CACHE)
        doReturn(completedTask(drawDocument(1249, false))).`when`(reference).get(Source.DEFAULT)

        assertFalse(repository.getDraw(1249).isFromCache)
        assertTrue(repository.getDraw(1249).isFromCache)

        verify(reference, times(2)).get(Source.CACHE)
        verify(reference, times(1)).get(Source.DEFAULT)
        verify(reference, never()).get(Source.SERVER)
    }

    @Test
    fun cachedNonexistentDocumentStillChecksTheServer() = runBlocking<Unit> {
        val absent = mock(DocumentSnapshot::class.java)
        `when`(absent.exists()).thenReturn(false)
        doReturn(completedTask(absent)).`when`(reference).get(Source.CACHE)
        doReturn(completedTask(drawDocument(1249, false))).`when`(reference).get(Source.DEFAULT)

        assertEquals(1249, repository.getDraw(1249).draw.round)
        verify(reference, times(1)).get(Source.DEFAULT)
    }

    @Test
    fun refreshingLatestDrawStillRequestsTheServerFirst() = runBlocking<Unit> {
        val query = mock(Query::class.java)
        val result = mock(QuerySnapshot::class.java)
        val metadata = mock(SnapshotMetadata::class.java)
        val latestDocument = drawDocument(1250, false)
        `when`(collection.orderBy("round", Query.Direction.DESCENDING)).thenReturn(query)
        `when`(query.limit(1)).thenReturn(query)
        `when`(result.documents).thenReturn(listOf(latestDocument))
        `when`(result.metadata).thenReturn(metadata)
        `when`(metadata.isFromCache).thenReturn(false)
        doReturn(completedTask(result)).`when`(query).get(Source.DEFAULT)

        val latest = repository.getLatestDraw()

        assertEquals(1250, latest.draw.round)
        assertFalse(latest.isFromCache)
        verify(query, times(1)).get(Source.DEFAULT)
        verify(query, never()).get(Source.CACHE)
    }

    @Test
    fun unexpectedCacheFailureDoesNotTriggerAServerRequest() = runBlocking<Unit> {
        val error = firestoreError(FirebaseFirestoreException.Code.INTERNAL)
        doReturn(failedTask<DocumentSnapshot>(error)).`when`(reference).get(Source.CACHE)

        try {
            repository.getDraw(1249)
            fail("Expected the cache failure")
        } catch (actual: FirebaseFirestoreException) {
            assertSame(error, actual)
        }
        verify(reference, never()).get(Source.DEFAULT)
    }

    @Test
    fun cancelledCacheReadDoesNotTriggerAServerRequest() = runBlocking<Unit> {
        doReturn(failedTask<DocumentSnapshot>(CancellationException("Cancelled"))).`when`(reference).get(Source.CACHE)

        try {
            repository.getDraw(1249)
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            // Cancellation must not become a cache miss and start another request.
        }
        verify(reference, never()).get(Source.DEFAULT)
    }

    private fun drawDocument(round: Int, fromCache: Boolean): DocumentSnapshot {
        val document = mock(DocumentSnapshot::class.java)
        val metadata = mock(SnapshotMetadata::class.java)
        `when`(document.exists()).thenReturn(true)
        `when`(document.id).thenReturn(round.toString())
        `when`(document.get("round")).thenReturn(round.toLong())
        `when`(document.getString("drawDate")).thenReturn("2026-11-07")
        `when`(document.get("numbers")).thenReturn(listOf(2L, 11L, 16L, 25L, 34L, 35L))
        `when`(document.get("bonusNumber")).thenReturn(14L)
        `when`(document.metadata).thenReturn(metadata)
        `when`(metadata.isFromCache).thenReturn(fromCache)
        return document
    }

    private fun firestoreError(code: FirebaseFirestoreException.Code): FirebaseFirestoreException =
        mock(FirebaseFirestoreException::class.java).also { `when`(it.code).thenReturn(code) }

    @Suppress("UNCHECKED_CAST")
    private fun <T> completedTask(result: T): Task<T> =
        (mock(Task::class.java) as Task<T>).also {
            `when`(it.isComplete).thenReturn(true)
            `when`(it.result).thenReturn(result)
        }

    @Suppress("UNCHECKED_CAST")
    private fun <T> failedTask(error: Exception): Task<T> =
        (mock(Task::class.java) as Task<T>).also {
            `when`(it.isComplete).thenReturn(true)
            `when`(it.exception).thenReturn(error)
        }
}
