package io.github.jamieharwood.moonphase.ui // pragma: allowlist secret

import androidx.compose.runtime.Composable
import io.github.jamieharwood.moonphase.data.Pro // pragma: allowlist secret

/** Amazon builds include Pro, so the purchase dialog is omitted. */
@Composable
fun ProDialog(
    state: Pro.State,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
    onDebugToggle: () -> Unit,
    onDismiss: () -> Unit,
) = Unit

/** Amazon builds never lock cards; kept so shared dashboard code still compiles. */
@Composable
fun LockedCard(title: String, teaser: String, onUnlock: () -> Unit) = Unit
