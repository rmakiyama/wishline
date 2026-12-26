package com.rmakiyama.wishline.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.rmakiyama.wishline.AppViewModel
import com.rmakiyama.wishline.core.ui.component.WlBottomBar
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import com.rmakiyama.wishline.feature.archive.navigation.archiveDetailEntry
import com.rmakiyama.wishline.feature.archive.navigation.archiveEntry
import com.rmakiyama.wishline.feature.home.navigation.homeEntry
import com.rmakiyama.wishline.feature.home.navigation.selectionEntry
import com.rmakiyama.wishline.feature.onboarding.navigation.onboardingEntry
import com.rmakiyama.wishline.feature.pool.navigation.poolEntry
import dev.zacsweers.metrox.viewmodel.metroViewModel

@Composable
fun WishlineNavGraph(
    appViewModel: AppViewModel = metroViewModel(),
) {
    val startRoute by appViewModel.startRoute.collectAsStateWithLifecycle()

    // Paint the surface color until the onboarding flag has been read from the database.
    val start = startRoute
    if (start == null) {
        Box(Modifier.fillMaxSize().background(WlTheme.colorScheme.surface))
        return
    }
    WishlineNavGraph(startRoute = start)
}

@Composable
private fun WishlineNavGraph(startRoute: Route) {
    val backStack = rememberNavBackStack(NavKeyConfiguration, startRoute)
    val currentTab = TopLevelDestination.of(backStack.lastOrNull())

    Scaffold(
        modifier = Modifier.clearFocusOnTap(),
        bottomBar = {
            if (currentTab != null) {
                WlBottomBar(
                    current = currentTab,
                    onSelect = { backStack.switchTab(it) },
                )
            }
        },
    ) { paddingValues ->
        NavDisplay(
            backStack = backStack,
            modifier = Modifier
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues),
            // A back gesture can land just after a screen has popped itself, and HOME has to stay.
            onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = entryProvider {
                onboardingEntry(
                    onFinished = {
                        // Onboarding is shown once; HOME replaces it so back does not return here.
                        backStack.clear()
                        backStack.add(HomeRoute)
                    },
                )
                // Guarded both ways: a tap during the transition would otherwise push a second
                // selection, or pop HOME and leave nothing to show.
                homeEntry(
                    onSelectClick = {
                        if (backStack.lastOrNull() != SelectionRoute) backStack.add(SelectionRoute)
                    },
                    // On top of HOME rather than the archive, so back returns to the cards still open.
                    onCardClosed = { id ->
                        if (backStack.lastOrNull() == HomeRoute) backStack.add(ArchiveDetailRoute(id.value))
                    },
                )
                // HOME stays below, so leaving lands on it.
                selectionEntry(
                    onFinished = {
                        if (backStack.lastOrNull() == SelectionRoute) backStack.removeLastOrNull()
                    },
                )
                poolEntry(
                    onCardClosed = { id ->
                        if (backStack.lastOrNull() == PoolRoute) backStack.add(ArchiveDetailRoute(id.value))
                    },
                )
                // Guarded like the selection above.
                archiveEntry(
                    onCardClick = { id ->
                        if (backStack.lastOrNull() == ArchiveRoute) backStack.add(ArchiveDetailRoute(id.value))
                    },
                )
                archiveDetailEntry(
                    onBack = {
                        if (backStack.lastOrNull() is ArchiveDetailRoute) backStack.removeLastOrNull()
                    },
                )
            },
        )
    }
}

/**
 * A tap that nothing on the screen takes ends the text input. The iPhone keyboard has no key for that: Done adds the
 * wish and stays for the next one. On HOME the keyboard also covers the tabs.
 */
@Composable
private fun Modifier.clearFocusOnTap(): Modifier {
    val focusManager = LocalFocusManager.current
    return pointerInput(focusManager) {
        detectTapGestures { focusManager.clearFocus() }
    }
}
