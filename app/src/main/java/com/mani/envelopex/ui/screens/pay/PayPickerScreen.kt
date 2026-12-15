package com.mani.envelopex.ui.screens.pay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.EmptyState
import com.mani.envelopex.ui.components.EnvelopeCard
import com.mani.envelopex.ui.components.LoadingState
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.design.Spacing

@Composable
fun PayPickerScreen(
    onEnvelopeSelected: (String) -> Unit,
    onBack: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: PayPickerViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, _ -> PayPickerViewModel(c) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.pay_choose_envelope_title),
            subtitle = stringResource(R.string.pay_choose_envelope_body),
            trailing = {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.common_close),
                    )
                }
            },
        )
        when {
            state.loading -> LoadingState()
            state.balances.isEmpty() -> EmptyState(
                title = stringResource(R.string.home_no_envelopes),
                body = stringResource(R.string.pay_choose_envelope_empty),
                modifier = Modifier.weight(1f),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(
                    start = Spacing.screen,
                    end = Spacing.screen,
                    top = 4.dp,
                    bottom = 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.balances, key = { it.envelope.id }) { balance ->
                    EnvelopeCard(
                        balance = balance,
                        onClick = { onEnvelopeSelected(balance.envelope.id) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.home_tap_to_pay),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}
