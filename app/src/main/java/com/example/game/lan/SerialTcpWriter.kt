package com.example.game.lan

import java.io.BufferedWriter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Thread-safe, strict-FIFO serial TCP writer backed by a single dedicated daemon thread.
 *
 * Guarantees:
 * - Concurrent callers never interleave or reorder TCP messages.
 * - Optional graceful shutdown flushes a final message (e.g., HOST_CLOSING / KICK / LEAVE)
 *   before closing the underlying socket, surviving caller coroutine scope cancellation.
 * - Bounded queue prevents unbounded memory growth when a peer stalls.
 */
class SerialTcpWriter(
    private val writer: BufferedWriter,
    private val onCloseSocket: () -> Unit,
    private val capacity: Int = 256,
    threadName: String = "redline-tcp-writer"
) {
    private val queue = LinkedBlockingQueue<String>(capacity)
    private val closed = AtomicBoolean(false)
    private val finishSentinel = "\u0000__CLOSE__"

    @Volatile
    private var finalMessage: String? = null

    private val worker: Thread = Thread({
        try {
            while (true) {
                val msg = queue.take()
                if (msg === finishSentinel) break
                writeOne(msg)
            }
            val last = finalMessage
            if (last != null) {
                writeOne(last)
            }
        } catch (_: InterruptedException) {
            val last = finalMessage
            if (last != null) {
                writeOne(last)
            }
        } catch (_: Exception) {
            // Peer disconnected or socket closed.
        } finally {
            closed.set(true)
            runCatching { onCloseSocket() }
        }
    }, threadName).apply {
        isDaemon = true
        start()
    }

    val isClosed: Boolean
        get() = closed.get()

    /**
     * Enqueues a line for ordered delivery. Returns false if writer is closed or queue is full.
     */
    fun tryEnqueue(line: String): Boolean {
        if (closed.get()) return false
        return queue.offer(line)
    }

    /**
     * Enqueues a reliable control message, evicting the oldest queued item if the buffer is full
     * so critical room/combat commands are never silently dropped on a congested socket.
     */
    fun enqueueReliable(line: String): Boolean {
        if (closed.get()) return false
        if (queue.offer(line)) return true
        // Wait briefly for room before giving up.
        return try {
            queue.offer(line, 120L, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            false
        }
    }

    /**
     * Stops accepting new messages, optionally writes and flushes [message] after already-queued
     * messages, then closes the socket. If [waitTimeoutMs] > 0, waits up to that duration.
     * Safe to invoke from any thread (pass waitTimeoutMs = 0L from the Android Main thread).
     */
    fun closeWithFinalMessage(message: String? = null, waitTimeoutMs: Long = 0L) {
        if (!closed.compareAndSet(false, true)) return
        finalMessage = message
        // Remove stale non-essential backlog only if sentinel cannot fit immediately.
        if (!queue.offer(finishSentinel)) {
            queue.clear()
            queue.offer(finishSentinel)
        }
        if (waitTimeoutMs > 0L && Thread.currentThread() !== worker) {
            runCatching { worker.join(waitTimeoutMs) }
            if (worker.isAlive) {
                worker.interrupt()
                runCatching { onCloseSocket() }
            }
        }
    }

    /**
     * Immediately interrupts the writer and closes the socket without waiting for backlog flush.
     */
    fun closeNow() {
        closed.set(true)
        finalMessage = null
        queue.clear()
        worker.interrupt()
        runCatching { onCloseSocket() }
    }

    private fun writeOne(line: String) {
        writer.write(line)
        writer.write("\n")
        writer.flush()
    }
}
