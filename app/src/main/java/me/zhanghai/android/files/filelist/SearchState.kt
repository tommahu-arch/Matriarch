/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

class SearchState(val isSearching: Boolean, val criteria: SearchCriteria?) {
    val query: String
        get() = criteria?.include.orEmpty()
}
