package com.apexmedia.player.combinatorics

/**
 * Deterministic combinatorial test vector generator providing:
 * 1. Exact Cartesian product for exhaustive sub-matrices (Matrices A, B, C, D).
 * 2. IPOG (In-Parameter-Order-General) 2-wise (pairwise) generator for cross-matrix stress testing,
 *    with an explicit mathematical verifier asserting 100% pairwise coverage.
 */
object CombinatoricsGenerator {

    fun <T> cartesianProduct(dimensions: List<List<T>>): List<List<T>> {
        if (dimensions.isEmpty()) return emptyList()
        var acc: List<List<T>> = listOf(emptyList())
        for (dim in dimensions) {
            acc = acc.flatMap { prefix -> dim.map { value -> prefix + value } }
        }
        return acc
    }

    /**
     * Generates a compact 2-wise (pairwise) test suite covering every pair of values
     * across all input parameter domains using the greedy IPOG algorithm.
     */
    fun generatePairwise(domains: List<List<String>>): List<List<String>> {
        if (domains.isEmpty()) return emptyList()
        if (domains.size == 1) return domains[0].map { listOf(it) }

        // Start with full Cartesian product of the first two parameters
        val testSet = mutableListOf<MutableList<String>>()
        for (a in domains[0]) {
            for (b in domains[1]) {
                testSet.add(mutableListOf(a, b))
            }
        }

        // Extend one parameter at a time (Horizontal growth + Vertical growth)
        for (p in 2 until domains.size) {
            val uncoveredPairs = mutableSetOf<Triple<Int, String, String>>()
            for (prevP in 0 until p) {
                for (prevVal in domains[prevP]) {
                    for (curVal in domains[p]) {
                        uncoveredPairs.add(Triple(prevP, prevVal, curVal))
                    }
                }
            }

            // Horizontal growth: pick value covering max uncovered pairs for each existing row
            for (row in testSet) {
                var bestVal = domains[p].first()
                var bestGain = -1
                for (candidate in domains[p]) {
                    var gain = 0
                    for (prevP in 0 until p) {
                        if (Triple(prevP, row[prevP], candidate) in uncoveredPairs) {
                            gain++
                        }
                    }
                    if (gain > bestGain) {
                        bestGain = gain
                        bestVal = candidate
                    }
                }
                row.add(bestVal)
                for (prevP in 0 until p) {
                    uncoveredPairs.remove(Triple(prevP, row[prevP], bestVal))
                }
            }

            // Vertical growth: add new rows until all remaining pairs involving parameter p are covered
            while (uncoveredPairs.isNotEmpty()) {
                val seed = uncoveredPairs.first()
                val newRow = MutableList(p + 1) { idx ->
                    when (idx) {
                        seed.first -> seed.second
                        p -> seed.third
                        else -> ""
                    }
                }
                // Fill remaining unspecified columns greedily to cover as many uncovered pairs with seed.third as possible
                for (col in 0 until p) {
                    if (newRow[col].isNotEmpty()) continue
                    val chosen = domains[col].firstOrNull { candidate ->
                        Triple(col, candidate, seed.third) in uncoveredPairs
                    } ?: domains[col].first()
                    newRow[col] = chosen
                }
                testSet.add(newRow)
                for (prevP in 0 until p) {
                    uncoveredPairs.remove(Triple(prevP, newRow[prevP], newRow[p]))
                }
            }
        }

        return testSet.map { it.toList() }
    }

    /**
     * Verifies that every pair of (dimA=valA, dimB=valB) across all dimension pairs exists in [vectors].
     */
    fun countMissingPairs(domains: List<List<String>>, vectors: List<List<String>>): Int {
        var missing = 0
        for (i in domains.indices) {
            for (j in i + 1 until domains.size) {
                for (vi in domains[i]) {
                    for (vj in domains[j]) {
                        val covered = vectors.any { it[i] == vi && it[j] == vj }
                        if (!covered) missing++
                    }
                }
            }
        }
        return missing
    }
}
