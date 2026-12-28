package it.unimi.thetasmartphone.utils

/**
 * Queue of elements with a maximum life.
 * Only elements that have been in the queue for less than maxLife seconds are kept.
 */
class TimestampQueue<T>(private val maxLife: Double) {
    private val queue = ArrayDeque<Pair<T, Double>>()

    private fun now() = System.currentTimeMillis() / 1000.0

    fun push(element: T) {
        queue.addLast(element to now())
    }

    private fun removeOldElements() {
        val now = now()
        while (queue.isNotEmpty() && now - queue.first().second > maxLife) {
            queue.removeFirst()
        }
    }

    fun peek(): T? {
        removeOldElements()
        return queue.firstOrNull()?.first
    }

    fun toList(): List<T> {
        removeOldElements()
        return queue.toList().map { it.first }
    }

    fun clear() {
        queue.clear()
    }
}