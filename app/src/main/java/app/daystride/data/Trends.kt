package app.daystride.data

enum class Metric(val title: String, val kind: Kind) {
    Steps("Steps", Kind.Steps), Calories("Calories", Kind.Food), Weight("Weight", Kind.Weight),
    Activity("Active time", Kind.Workout), Water("Water", Kind.Water), Sleep("Sleep", Kind.Sleep),
    Protein("Protein", Kind.Food), Carbs("Carbs", Kind.Food), Fat("Fat", Kind.Food), Fiber("Fiber", Kind.Food),
    Distance("Distance", Kind.Workout), Mood("Mood", Kind.Journal);

    fun value(day: Day): Double? = with(day) {
        when (this@Metric) {
            Steps -> steps.toDouble().takeIf { manualSteps != null || reading != null }
            Calories -> kcal.toDouble().takeIf { foods.isNotEmpty() }
            Weight -> weight?.amount
            Water -> water.takeIf { it > 0 }
            Sleep -> sleep.toDouble().takeIf { it > 0 }
            Activity -> active.toDouble().takeIf { workouts.isNotEmpty() }
            Distance -> distance.takeIf { workouts.any { it.distanceKm != null } }
            Protein -> protein.takeIf { foods.any { it.food?.protein != null } }
            Carbs -> carbs.takeIf { foods.any { it.food?.carbs != null } }
            Fat -> fat.takeIf { foods.any { it.food?.fat != null } }
            Fiber -> fiber.takeIf { foods.any { it.food?.fiber != null } }
            Mood -> entries.filter { it.kind == Kind.Journal }.map { it.amount }.average().takeIf { it.isFinite() }
        }
    }

    fun target(p: Preferences): Double? = when (this) {
        Steps -> p.steps.toDouble()
        Calories -> p.calories.toDouble()
        Weight -> p.weightGoalKg
        Activity -> p.activity.toDouble()
        Water -> p.water.toDouble()
        Sleep -> p.sleep.toDouble()
        Protein -> p.protein.toDouble()
        Carbs -> p.carbs.toDouble()
        Fat -> p.fat.toDouble()
        Fiber, Distance, Mood -> null
    }
}

/** Missing days are gaps. An explicitly recorded zero counts in the average. */
data class Series(val metric: Metric, val days: List<Day>) {
    val values = days.map(metric::value)
    val observed = values.filterNotNull()
    val average = observed.takeIf { it.isNotEmpty() }?.average()
    val total = observed.takeIf { it.isNotEmpty() }?.sum()
    val lastIndex = values.indexOfLast { it != null }.takeIf { it >= 0 } ?: values.lastIndex
}
