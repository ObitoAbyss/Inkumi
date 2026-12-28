package mihon.core.navigation.util

import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope

/**
 * Consumes all pointer input on exiting entries (`PostExit`) so accidental taps during the
 * 250ms predictive-back commit fade-out cannot trigger actions on the leaving screen.
 */
@Composable
fun <T : Any> rememberLeavingEntryInputNavEntryDecorator(): NavEntryDecorator<T> {
    return remember { LeavingEntryInputNavEntryDecorator() }
}

private class LeavingEntryInputNavEntryDecorator<T : Any> : NavEntryDecorator<T>(
    decorate = { entry ->
        val transition = LocalNavAnimatedContentScope.current.transition
        val isLeaving = transition.targetState == EnterExitState.PostExit
        Box(
            propagateMinConstraints = true,
            modifier = if (isLeaving) {
                Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            } else {
                Modifier
            },
        ) {
            entry.Content()
        }
    },
)
