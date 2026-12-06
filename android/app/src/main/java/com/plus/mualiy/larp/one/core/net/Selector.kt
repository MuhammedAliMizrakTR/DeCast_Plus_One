package com.plus.mualiy.larp.one.core.net

import com.plus.mualiy.larp.one.core.store.AccountStore

/**
 * Country selection: rank → verify → learn (see docs/RE-ANALYSIS.md §5).
 *
 * Ranking priority:
 *  1. endpoints previously verified in the target country (learned cache)
 *  2. known-alive endpoints (cheap to verify)
 *  3. fresh scan results
 *  4. untested candidates (new prefixes may reach new countries!)
 */
object Selector {

    data class RankedCandidate(
        val endpoint: Endpoints.Candidate,
        val score: Double,
        val reason: String,
        val knownLoc: String?,
        val knownColo: String?,
        val rttMs: Double?,
    )

    fun rank(
        country: String,
        store: AccountStore,
        freshScan: List<EndpointScanner.Result> = emptyList(),
        untested: List<Endpoints.Candidate> = emptyList(),
    ): List<RankedCandidate> {
        val cc = country.uppercase()
        val cache = store.loadEndpointCache()
        val ranked = LinkedHashMap<String, RankedCandidate>()

        fun key(c: Endpoints.Candidate) = c.label

        for ((label, e) in cache) {
            if (e.loc != null && e.loc.uppercase() == cc && e.alive) {
                ranked[label] = RankedCandidate(
                    candidateOf(label), 1000.0 - (e.rttMs ?: 0.0),
                    "learned: verified in target country", e.loc, e.colo, e.rttMs,
                )
            }
        }
        for ((label, e) in cache) {
            if (label in ranked || !e.alive) continue
            ranked[label] = RankedCandidate(
                candidateOf(label), 400.0 - (e.rttMs ?: 0.0),
                "learned: alive, country unverified", e.loc, e.colo, e.rttMs,
            )
        }
        for (r in freshScan) {
            val label = r.candidate.label
            if (!r.alive || label in ranked) continue
            ranked[label] = RankedCandidate(
                r.candidate, 200.0 - (r.rttMs ?: 0.0),
                "fresh scan: alive", null, null, r.rttMs,
            )
        }
        for (c in untested) {
            val label = key(c)
            if (label in ranked) continue
            ranked[label] = RankedCandidate(c, 10.0, "untested candidate", null, null, null)
        }
        return ranked.values.sortedByDescending { it.score }
    }

    fun candidateOf(label: String): Endpoints.Candidate {
        val clean = label.removePrefix("[").substringBefore("]")
        val ip: String
        val port: Int
        if (label.startsWith("[")) {
            ip = clean
            port = label.substringAfter("]:").toIntOrNull() ?: 2408
        } else {
            ip = label.substringBefore(":")
            port = label.substringAfter(":").toIntOrNull() ?: 2408
        }
        return Endpoints.Candidate(ip, port, "")
    }

    /** Countries known from the learned cache (for the picker UI). */
    fun availableCountries(store: AccountStore): List<Pair<String, Int>> =
        store.loadEndpointCache().values
            .mapNotNull { it.loc?.uppercase() }
            .groupingBy { it }.eachCount()
            .toList().sortedBy { it.first }
}
