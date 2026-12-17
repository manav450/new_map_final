package com.roboexpo.navigator.domain.pathfinding

/** Minimal binary min-heap for the pathfinders' frontier queues. */
internal class BinaryMinHeap<T>(
    private val comparator: Comparator<T>,
) {
    private val values = mutableListOf<T>()

    val isEmpty: Boolean
        get() = values.isEmpty()

    fun add(value: T) {
        values += value
        siftUp(values.lastIndex)
    }

    fun removeMin(): T? {
        if (values.isEmpty()) return null
        if (values.size == 1) return values.removeAt(0)

        val minimum = values[0]
        values[0] = values.removeAt(values.lastIndex)
        siftDown(0)
        return minimum
    }

    private fun siftUp(startIndex: Int) {
        var index = startIndex
        while (index > 0) {
            val parentIndex = (index - 1) / 2
            if (comparator.compare(values[index], values[parentIndex]) >= 0) return
            values.swap(index, parentIndex)
            index = parentIndex
        }
    }

    private fun siftDown(startIndex: Int) {
        var index = startIndex
        while (true) {
            val leftIndex = index * 2 + 1
            if (leftIndex >= values.size) return
            val rightIndex = leftIndex + 1
            val smallestChildIndex = if (
                rightIndex < values.size &&
                comparator.compare(values[rightIndex], values[leftIndex]) < 0
            ) {
                rightIndex
            } else {
                leftIndex
            }
            if (comparator.compare(values[index], values[smallestChildIndex]) <= 0) return
            values.swap(index, smallestChildIndex)
            index = smallestChildIndex
        }
    }

    private fun MutableList<T>.swap(firstIndex: Int, secondIndex: Int) {
        val value = this[firstIndex]
        this[firstIndex] = this[secondIndex]
        this[secondIndex] = value
    }
}
