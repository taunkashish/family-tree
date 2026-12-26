package com.example.data.graph

import com.example.domain.model.MemberProfile

/**
 * Inverted prefix and token index over full names and nicknames for fast O(k) lookup.
 */
class NameSearchIndex {
    private val prefixToMemberIds = HashMap<String, MutableSet<String>>()
    private val memberTokens = HashMap<String, Set<String>>()

    fun rebuild(profiles: Collection<MemberProfile>) {
        prefixToMemberIds.clear()
        memberTokens.clear()
        profiles.forEach { indexMember(it) }
    }

    fun indexMember(profile: MemberProfile) {
        removeMember(profile.id)
        val tokens = extractTokens(profile)
        memberTokens[profile.id] = tokens
        for (token in tokens) {
            for (len in 1..token.length) {
                val prefix = token.substring(0, len)
                prefixToMemberIds.getOrPut(prefix) { LinkedHashSet() }.add(profile.id)
            }
        }
    }

    fun removeMember(memberId: String) {
        val oldTokens = memberTokens.remove(memberId) ?: return
        for (token in oldTokens) {
            for (len in 1..token.length) {
                val prefix = token.substring(0, len)
                val set = prefixToMemberIds[prefix] ?: continue
                set.remove(memberId)
                if (set.isEmpty()) {
                    prefixToMemberIds.remove(prefix)
                }
            }
        }
    }

    fun searchIds(rawQuery: String): Set<String> {
        val normalizedParts = rawQuery.trim().lowercase()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        if (normalizedParts.isEmpty()) return emptySet()

        var candidateIds: MutableSet<String>? = null
        for (part in normalizedParts) {
            val matches = prefixToMemberIds[part] ?: emptySet()
            if (candidateIds == null) {
                candidateIds = matches.toMutableSet()
            } else {
                candidateIds.retainAll(matches)
            }
            if (candidateIds.isEmpty()) break
        }
        return candidateIds ?: emptySet()
    }

    private fun extractTokens(profile: MemberProfile): Set<String> {
        val tokens = LinkedHashSet<String>()
        val combined = listOf(profile.fullName, profile.nickName)
        for (field in combined) {
            val cleaned = field.trim().lowercase()
            if (cleaned.isNotEmpty()) {
                tokens.add(cleaned)
                cleaned.split(Regex("[\\s,._-]+"))
                    .filter { it.isNotBlank() }
                    .forEach { tokens.add(it) }
            }
        }
        return tokens
    }
}
