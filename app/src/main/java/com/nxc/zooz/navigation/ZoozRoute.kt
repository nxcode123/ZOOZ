package com.nxc.zooz.navigation

sealed class ZoozRoute(val route: String) {
    data object Home : ZoozRoute("home")
    data object About : ZoozRoute("about")
    data object Settings : ZoozRoute("settings") {
        const val routePattern = "settings?containerId={containerId}"
        fun route(containerId: String? = null): String {
            return if (containerId.isNullOrBlank()) {
                "settings"
            } else {
                "settings?containerId=$containerId"
            }
        }
    }

    data object EditorSettings : ZoozRoute("editor_settings")

    data class Wizard(
        val isNewContainer: Boolean = true,
        val targetContainerId: String? = null
    ) : ZoozRoute(
        if (targetContainerId.isNullOrBlank()) {
            "wizard?isNewContainer=$isNewContainer"
        } else {
            "wizard?isNewContainer=$isNewContainer&targetContainerId=$targetContainerId"
        }
    ) {
        companion object {
            const val ROUTE_PATTERN = "wizard?isNewContainer={isNewContainer}&targetContainerId={targetContainerId}"
            fun route(isNewContainer: Boolean, targetContainerId: String? = null): String {
                return if (targetContainerId.isNullOrBlank()) {
                    "wizard?isNewContainer=$isNewContainer"
                } else {
                    "wizard?isNewContainer=$isNewContainer&targetContainerId=$targetContainerId"
                }
            }
        }
    }

    data class Terminal(
        val containerId: String,
        val initialWorkDir: String? = null
    ) : ZoozRoute(
        if (initialWorkDir.isNullOrBlank()) {
            "terminal/$containerId"
        } else {
            "terminal/$containerId?initialWorkDir=${java.net.URLEncoder.encode(initialWorkDir, "UTF-8")}"
        }
    ) {
        companion object {
            const val ROUTE_PATTERN = "terminal/{containerId}?initialWorkDir={initialWorkDir}"
            fun route(containerId: String, initialWorkDir: String? = null): String {
                return if (initialWorkDir.isNullOrBlank()) {
                    "terminal/$containerId"
                } else {
                    "terminal/$containerId?initialWorkDir=${java.net.URLEncoder.encode(initialWorkDir, "UTF-8")}"
                }
            }
        }
    }

    data class Editor(
        val containerId: String
    ) : ZoozRoute("editor/$containerId") {
        companion object {
            const val ROUTE_PATTERN = "editor/{containerId}"
            fun route(containerId: String): String = "editor/$containerId"
        }
    }

    data class Desktop(
        val containerId: String
    ) : ZoozRoute("desktop/$containerId") {
        companion object {
            const val ROUTE_PATTERN = "desktop/{containerId}"
            fun route(containerId: String): String = "desktop/$containerId"
        }
    }

    data object GuiViewer : ZoozRoute("gui/{containerId}") {
        const val ROUTE_PATTERN = "gui/{containerId}"
        fun route(containerId: String): String = "gui/$containerId"
    }

    data object Browser : ZoozRoute("browser") {
        const val ROUTE_PATTERN = "browser"
        fun route(): String = "browser"
    }
}
