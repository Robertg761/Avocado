package app.daystride.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "counter")
data class CounterSample(
    @PrimaryKey val id: Int = 1,
    val day: Long,
    val value: Int,
    val boot: Int,
    val timestamp: Long,
)

/** The first event establishes a baseline. Attribute each subsequent batch to its event date. */
fun CounterSample.increment(previous: CounterSample?): Int = when {
    previous == null || boot != previous.boot -> 0
    value < previous.value -> 0
    else -> value - previous.value
}
