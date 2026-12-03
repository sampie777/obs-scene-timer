package nl.sajansen.obsscenetimer.obs

import nl.sajansen.obsscenetimer.objects.TScene
import java.util.RandomAccess

object OBSState {
    var currentScene: TScene = TScene("No scene selected")
    private val sceneList = ThreadSafeList<TScene>()
    val scenes: MutableList<TScene> = sceneList

    @Volatile
    var clientActivityStatus: OBSClientStatus? = null
    @Volatile
    var connectionStatus: OBSConnectionStatus = OBSConnectionStatus.UNKNOWN

    fun scenesSnapshot(): List<TScene> = sceneList.snapshot()

    fun replaceScenes(newScenes: Collection<TScene>) {
        sceneList.replaceAll(newScenes)
    }
}

private class ThreadSafeList<T> : AbstractMutableList<T>(), RandomAccess {
    private val lock = Any()

    @Volatile
    private var current: List<T> = emptyList()

    fun snapshot(): List<T> = current

    fun replaceAll(elements: Collection<T>) {
        synchronized(lock) {
            current = elements.toList()
        }
    }

    override val size: Int
        get() = current.size

    override fun get(index: Int): T = current[index]

    override fun add(index: Int, element: T) {
        synchronized(lock) {
            current = current.toMutableList().apply { add(index, element) }
        }
    }

    override fun addAll(elements: Collection<T>): Boolean {
        if (elements.isEmpty()) return false
        synchronized(lock) {
            current = current.toMutableList().apply { addAll(elements) }
        }
        return true
    }

    override fun addAll(index: Int, elements: Collection<T>): Boolean {
        if (elements.isEmpty()) return false
        synchronized(lock) {
            current = current.toMutableList().apply { addAll(index, elements) }
        }
        return true
    }

    override fun set(index: Int, element: T): T {
        synchronized(lock) {
            val next = current.toMutableList()
            val previous = next.set(index, element)
            current = next
            return previous
        }
    }

    override fun removeAt(index: Int): T {
        synchronized(lock) {
            val next = current.toMutableList()
            val removed = next.removeAt(index)
            current = next
            return removed
        }
    }

    override fun remove(element: T): Boolean {
        synchronized(lock) {
            val next = current.toMutableList()
            val removed = next.remove(element)
            if (removed) {
                current = next
            }
            return removed
        }
    }

    override fun removeAll(elements: Collection<T>): Boolean {
        synchronized(lock) {
            val next = current.toMutableList()
            val changed = next.removeAll(elements)
            if (changed) {
                current = next
            }
            return changed
        }
    }

    override fun retainAll(elements: Collection<T>): Boolean {
        synchronized(lock) {
            val next = current.toMutableList()
            val changed = next.retainAll(elements)
            if (changed) {
                current = next
            }
            return changed
        }
    }

    override fun clear() {
        synchronized(lock) {
            current = emptyList()
        }
    }

    override fun iterator(): MutableIterator<T> = SnapshotIterator(current.listIterator())

    override fun listIterator(): MutableListIterator<T> = SnapshotIterator(current.listIterator())

    override fun listIterator(index: Int): MutableListIterator<T> = SnapshotIterator(current.listIterator(index))

    private class SnapshotIterator<T>(private val delegate: ListIterator<T>) : MutableListIterator<T> {
        override fun hasNext(): Boolean = delegate.hasNext()
        override fun next(): T = delegate.next()
        override fun hasPrevious(): Boolean = delegate.hasPrevious()
        override fun previous(): T = delegate.previous()
        override fun nextIndex(): Int = delegate.nextIndex()
        override fun previousIndex(): Int = delegate.previousIndex()
        override fun remove() = throw UnsupportedOperationException("Snapshot iterator does not support remove")
        override fun set(element: T) = throw UnsupportedOperationException("Snapshot iterator does not support set")
        override fun add(element: T) = throw UnsupportedOperationException("Snapshot iterator does not support add")
    }
}