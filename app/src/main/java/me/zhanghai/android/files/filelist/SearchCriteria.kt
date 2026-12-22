/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import java8.nio.file.Path

enum class SearchObjects { ANY, FILES, FOLDERS }

/**
 * What the search dialog asks for. [include] and [exclude] are lists separated by commas: a plain
 * word is part of the name, `.ext` is the end of the name, and `*` and `?` are wildcards for the
 * whole name. Everything is matched ignoring case. An empty include matches every name.
 */
data class SearchCriteria(
    val include: String,
    val exclude: String,
    val recursive: Boolean,
    val objects: SearchObjects
) {
    fun matcher(): Matcher = Matcher(this)

    class Matcher(criteria: SearchCriteria) {
        private val includes = parse(criteria.include)
        private val excludes = parse(criteria.exclude)
        val objects = criteria.objects

        /**
         * What the providers are asked for, to cut down what they send back: the one word of an
         * include list that has only one (the matching here is the exact one), else everything.
         */
        val providerQuery: String =
            criteria.include.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                .singleOrNull()?.takeIf { !it.contains('*') && !it.contains('?') } ?: ""

        fun includes(name: String): Boolean = includes.isEmpty() || includes.any { it(name) }

        /** A name that matches, or a folder above the path (up to [root]) that does. */
        fun isExcluded(root: Path, path: Path): Boolean {
            if (excludes.isEmpty()) {
                return false
            }
            var current: Path? = path
            while (current != null && current != root) {
                val name = current.fileName?.toString()
                if (name != null && excludes.any { it(name) }) {
                    return true
                }
                current = current.parent
            }
            return false
        }

        fun acceptsObject(isDirectory: Boolean): Boolean =
            when (objects) {
                SearchObjects.ANY -> true
                SearchObjects.FILES -> !isDirectory
                SearchObjects.FOLDERS -> isDirectory
            }

        private fun parse(text: String): List<(String) -> Boolean> =
            text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { token ->
                when {
                    token.contains('*') || token.contains('?') -> {
                        val regex = Regex(
                            token.map {
                                when (it) {
                                    '*' -> ".*"
                                    '?' -> "."
                                    else -> Regex.escape(it.toString())
                                }
                            }.joinToString(""),
                            RegexOption.IGNORE_CASE
                        )
                        val matches: (String) -> Boolean = { name -> regex.matches(name) }
                        matches
                    }
                    token.length > 1 && token.startsWith('.') -> {
                        val matches: (String) -> Boolean = { name -> name.endsWith(token, true) }
                        matches
                    }
                    else -> {
                        val matches: (String) -> Boolean = { name -> name.contains(token, true) }
                        matches
                    }
                }
            }
    }
}
