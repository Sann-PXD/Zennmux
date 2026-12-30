package com.zenn.zennmux.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CommandSuggestionsTest {
    @Test
    fun partialPkgInstallSuggestsInstallCommand() {
        val suggestion = suggestionsFor("pkg ins").single()

        assertEquals("pkg install", suggestion.command)
    }

    @Test
    fun partialPackageNameSuggestsRunnablePackageInstall() {
        val suggestion = suggestionsFor("pkg install nod").single()

        assertEquals("nodejs", suggestion.label)
        assertEquals("pkg install nodejs", suggestion.command)
    }

    @Test
    fun emptyPackageQueryListsPopularPackages() {
        val suggestions = suggestionsFor("pkg install ")

        assertEquals(listOf("nodejs", "python", "git", "curl", "vim", "nano", "openssh", "clang"),
            suggestions.map { it.label })
    }
}
