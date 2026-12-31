package com.jeiel85.daddypocket.ui.screens

import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination

enum class Tab(val route: String, val label: String) { TODAY("today", "오늘"), HISTORY("history", "내역"), CARDS("cards", "카드값"), MORE("more", "더보기") }

/** 화면 이동. 그림만 그리는 시험에서는 [nav]가 없다. */
class Navigator(private val nav: NavController?) {
    fun back() { nav?.popBackStack() }

    fun tab(tab: Tab) {
        nav?.navigate(tab.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun entry(id: Long = 0, shared: Boolean = false) = to("entry?id=$id&shared=$shared")
    fun paste() = to("paste")
    fun card(id: Long) = to("card/$id")
    fun editCard(id: Long = 0) = to("card/edit?id=$id")
    fun fixed() = to("fixed")
    fun editFixed(id: Long = 0) = to("fixed/edit?id=$id")
    fun plan() = to("plan")
    fun auto() = to("auto")
    fun stats() = to("stats")

    private fun to(route: String) { nav?.navigate(route) { launchSingleTop = true } }
}
