package com.example.ui.screens.services

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.model.BarberService
import com.example.core.model.PlatformSettings
import com.example.core.model.ServiceCategory
import com.example.core.model.ServiceMode
import com.example.ui.components.EditorialEmptyStateCard
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.ObsidianCard
import com.example.ui.components.ScreenTopBar
import com.example.ui.theme.AntiqueGoldContainer
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CopperHighlight
import com.example.ui.theme.HairlineCopper
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.ObsidianVoid

@Composable
fun ServicesCatalogScreen(
    services: List<BarberService>,
    selectedServiceIds: Set<String>,
    currentMode: ServiceMode,
    settings: PlatformSettings,
    onToggleService: (String) -> Unit,
    onContinueToBooking: () -> Unit
) {
    var selectedCategory by rememberSaveable { mutableStateOf("ALL") }

    val filtered = remember(services, selectedCategory) {
        if (selectedCategory == "ALL") services
        else services.filter { it.category == selectedCategory }
    }

    val selectedServices = remember(services, selectedServiceIds) {
        services.filter { it.id in selectedServiceIds }
    }
    val pricing = remember(selectedServices, currentMode, settings) {
        MauriBarberDomainLogic.calculatePricing(selectedServices, currentMode, settings)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
            ScreenTopBar(
                title = stringResource(R.string.services_title),
                subtitle = stringResource(R.string.services_subtitle)
            )

            // Dynamic category pills matching backend ServiceCategory
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedCategory == "ALL",
                        onClick = { selectedCategory = "ALL" },
                        label = { Text("Todos") },
                        modifier = Modifier.testTag("category_chip_all"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AntiqueGoldContainer,
                            selectedLabelColor = ChampagneGold
                        )
                    )
                }
                items(ServiceCategory.entries, key = { it.name }) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat.name,
                        onClick = { selectedCategory = cat.name },
                        label = { Text(cat.labelEs) },
                        modifier = Modifier.testTag("category_chip_${cat.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AntiqueGoldContainer,
                            selectedLabelColor = ChampagneGold
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EditorialEmptyStateCard(
                        title = stringResource(R.string.empty_services_title),
                        body = stringResource(R.string.empty_services_body),
                        modifier = Modifier.testTag("empty_services_card")
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).testTag("services_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filtered, key = { it.id }) { svc ->
                        val isSelected = svc.id in selectedServiceIds
                        ServiceCatalogCard(
                            service = svc,
                            selected = isSelected,
                            onToggle = { onToggleService(svc.id) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }

            if (selectedServices.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, HairlineCopper)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = MauriBarberDomainLogic.formatEuros(pricing.subtotalCents),
                                style = MaterialTheme.typography.titleLarge,
                                color = ChampagneGold,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${pricing.estimatedDurationMinutes} min · ${selectedServices.size} servicio(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GoldPrimaryButton(
                            text = stringResource(R.string.book_selected_cta, selectedServices.size),
                            onClick = onContinueToBooking,
                            modifier = Modifier.weight(1.2f),
                            testTag = "services_book_cta"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceCatalogCard(
    service: BarberService,
    selected: Boolean,
    onToggle: () -> Unit
) {
    ObsidianCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("service_card_${service.id}"),
        copperBorder = selected,
        onClick = onToggle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) AntiqueGoldContainer else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, if (selected) BurnishedGold else HairlineSlate),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.ContentCut,
                        contentDescription = null,
                        tint = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = service.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!service.description.isNullOrBlank()) {
                    Text(
                        text = service.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = CopperHighlight,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${service.durationMinutes} min",
                            style = MaterialTheme.typography.labelMedium,
                            color = CopperHighlight
                        )
                    }
                    Text(
                        text = service.allowedModes.joinToString(" · ") { ServiceMode.fromRaw(it).labelEs },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = MauriBarberDomainLogic.formatEuros(service.basePriceCents),
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.AddCircleOutline,
                    contentDescription = if (selected) "Seleccionado" else "Añadir servicio",
                    tint = if (selected) BurnishedGold else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
