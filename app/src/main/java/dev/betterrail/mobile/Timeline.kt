package dev.betterrail.mobile

internal data class Entry(val key: String, val line: Line, val steps: List<Line> = emptyList())

// The host flattens tool calls into trailing arrows. Remove only markers
// backed by actual results. Keep free text, user prompts and code intact.
internal fun timeline(lines: List<Line>): List<Entry> = buildList {
    val counts = mutableMapOf<String, Int>()
    fun append(line: Line, steps: List<Line> = emptyList()) {
        if (line.historyIndex >= 0) {
            add(Entry("history:" + line.historyIndex, line, steps))
            return
        }
        val base = (if (steps.isEmpty()) "text" else "steps") +
            ":" + line.label.hashCode() + ":" + line.text.hashCode()
        val n = counts.getOrDefault(base, 0)
        counts[base] = n + 1
        add(Entry("$base:$n", line, steps))
    }
    var steps = mutableListOf<Line>()
    fun flush() {
        if (steps.isNotEmpty()) append(steps.first(), steps)
        steps = mutableListOf()
    }
    lines.forEachIndexed { index, line ->
        if (line.tool) {
            steps.add(line)
        } else {
            var body = line.text
            if (line.agent && lines.getOrNull(index + 1)?.tool == true) {
                val parts = body.split('\n')
                val start = parts.indexOfLast { !it.startsWith("↳ ") } + 1
                val markers = parts.drop(start)
                if (markers.isNotEmpty() && markers.withIndex().all { (offset, marker) ->
                        val result = lines.getOrNull(index + 1 + offset)
                        result?.tool == true && marker == "↳ " + result.label
                    }) {
                    body = parts.take(start).joinToString("\n")
                    if (body.isBlank()) return@forEachIndexed
                }
            }
            flush()
            append(line.copy(text = body))
        }
    }
    flush()
}

internal fun stepCount(n: Int) = "$n " + when {
    n % 100 in 11..14 -> "шагов"
    n % 10 == 1 -> "шаг"
    n % 10 in 2..4 -> "шага"
    else -> "шагов"
}
