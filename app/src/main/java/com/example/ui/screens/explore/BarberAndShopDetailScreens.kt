package com.example.ui.screens.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkHistory
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.model.BarberApprovalStatus
import com.example.core.model.BarberProfile
import com.example.core.model.BarberService
import com.example.core.model.Review
import com.example.core.model.ServiceMode
import com.example.core.model.Shop
import com.example.ui.components.BarberAvatar
import com.example.ui.components.EditorialEmptyStateCard
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.ObsidianCard
import com.example.ui.components.RatingStarsRow
import com.example.ui.components.ScreenTopBar
import com.example.ui.components.formatTimestampEs
import com.example.ui.theme.AntiqueGoldContainer
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CopperHighlight
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineCopper
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.WarmCopper
import kotlinx.coroutines.flow.Flow

@Composable
fun BarberProfileScreen(
    barberId: String,
    barberFlow: Flow<BarberProfile?>,
    reviewsFlow: Flow<List<Review>>,
    allServices: List<BarberService>,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: (BarberProfile, Boolean) -> Unit,
    onBookWithBarber: (BarberProfile, ServiceMode) -> Unit
) {
    val barber by barberFlow.collectAsStateWithLifecycle(initialValue = null)
    val reviews by reviewsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        ScreenTopBar(
            title = "Perfil profesional",
            onBack = onBack,
            trailing = {
                barber?.let { b ->
                    IconButton(
                        onClick = { onToggleFavorite(b, isFavorite) },
                        modifier = Modifier.testTag("barber_detail_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorito",
                            tint = if (isFavorite) WarmCopper else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        )

        val current = barber
        if (current == null || BarberApprovalStatus.fromRaw(current.approvalStatus) != BarberApprovalStatus.APPROVED) {
            Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                EditorialEmptyStateCard(
                    title = "Profesional no disponible",
                    body = "Este perfil no está aprobado o ya no se encuentra visible en Mauri Barber.",
                    actionLabel = "Volver al mapa",
                    onAction = onBack
                )
            }
            return
        }

        val offeredServices = allServices.filter { it.id in current.serviceIds }
        val preferredMode = if (current.serviceModes.contains(ServiceMode.HOME.name)) {
            ServiceMode.HOME
        } else {
            ServiceMode.SHOP
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Header Card
            item {
                ObsidianCard(copperBorder = true) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BarberAvatar(
                            photoUrl = current.photoUrl,
                            displayName = current.displayName,
                            size = 86.dp,
                            onlineDot = current.online
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = current.displayName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = "Barbero aprobado",
                                tint = BurnishedGold,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        RatingStarsRow(
                            rating = current.ratingAvg,
                            count = current.ratingCount,
                            starSize = 18.dp
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (current.available && current.online) EmeraldContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = if (current.available && current.online) "Disponible ahora" else "Conectado · Según agenda",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (current.available && current.online) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                            current.yearsExperience?.let { years ->
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = AntiqueGoldContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.WorkHistory,
                                            contentDescription = null,
                                            tint = ChampagneGold,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "$years años exp.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ChampagneGold
                                        )
                                    }
                                }
                            }
                        }

                        if (!current.bio.isNullOrBlank()) {
                            Text(
                                text = current.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            current.serviceModes.forEach { rawMode ->
                                val m = ServiceMode.fromRaw(rawMode)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, HairlineSlate)
                                ) {
                                    Text(
                                        text = m.labelEs,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CopperHighlight,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, HairlineSlate)
                            ) {
                                Text(
                                    text = "Radio ${current.maxRadiusKm.toInt()} km",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Portfolio gallery (only real uploaded photos)
            if (current.portfolioUrls.isNotEmpty()) {
                item {
                    Text("Trabajos recientes", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(current.portfolioUrls) { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = "Trabajo de ${current.displayName}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 160.dp, height = 180.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, HairlineCopper, RoundedCornerShape(14.dp))
                            )
                        }
                    }
                }
            }

            // Server-priced services
            item {
                Text("Servicios y precios", style = MaterialTheme.typography.titleMedium)
            }
            if (offeredServices.isEmpty()) {
                item {
                    ObsidianCard {
                        Text(
                            text = "Este profesional aún no tiene servicios activos asignados en Firestore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(offeredServices, key = { it.id }) { svc ->
                    ObsidianCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(svc.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${svc.durationMinutes} min",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = MauriBarberDomainLogic.formatEuros(svc.basePriceCents),
                                style = MaterialTheme.typography.titleMedium,
                                color = ChampagneGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Verified customer reviews
            item {
                Text(
                    text = "Valoraciones verificadas (${reviews.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (reviews.isEmpty()) {
                item {
                    ObsidianCard {
                        Text(
                            text = "Todavía no hay valoraciones publicadas para este barbero.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(reviews, key = { it.id }) { review ->
                    ObsidianCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RatingStarsRow(rating = review.rating.toDouble())
                                Text(
                                    text = formatTimestampEs(review.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!review.comment.isNullOrBlank()) {
                                Text(
                                    text = review.comment,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, HairlineSlate)
        ) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                GoldPrimaryButton(
                    text = "Reservar con ${current.displayName.substringBefore(" ")}",
                    icon = Icons.Filled.CalendarMonth,
                    testTag = "book_with_barber_button",
                    onClick = { onBookWithBarber(current, preferredMode) }
                )
            }
        }
    }
}

@Composable
fun ShopDetailScreen(
    shop: Shop?,
    shopBarbers: List<BarberProfile>,
    allServices: List<BarberService>,
    onBack: () -> Unit,
    onOpenBarber: (String) -> Unit,
    onBookAtShop: (Shop, String?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        ScreenTopBar(title = "Barbería", onBack = onBack)

        if (shop == null || !shop.active) {
            Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                EditorialEmptyStateCard(
                    title = "Barbería no disponible",
                    body = "No se encontró el establecimiento o ya no está activo.",
                    actionLabel = "Volver",
                    onAction = onBack
                )
            }
            return
        }

        val shopServices = allServices.filter { it.allowedModes.contains(ServiceMode.SHOP.name) }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ObsidianCard(copperBorder = true) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Storefront, contentDescription = null, tint = BurnishedGold)
                            Text(
                                text = shop.name,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (shop.verified) {
                                Icon(Icons.Filled.Verified, contentDescription = "Verificada", tint = EmeraldOnline)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = WarmCopper,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${shop.address}, ${shop.postalCode} ${shop.city}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!shop.phoneNumber.isNullOrBlank()) {
                            Text(
                                text = "Tel: ${shop.phoneNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ChampagneGold
                            )
                        }
                    }
                }
            }

            if (shop.openingHours.isNotEmpty()) {
                item {
                    Text("Horario de apertura", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    ObsidianCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            shop.openingHours.entries.forEach { (day, hours) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(day, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = CopperHighlight, modifier = Modifier.size(14.dp))
                                        Text(hours, style = MaterialTheme.typography.bodySmall, color = CopperHighlight)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Profesionales en este salón", style = MaterialTheme.typography.titleMedium)
            }
            if (shopBarbers.isEmpty()) {
                item {
                    ObsidianCard {
                        Text(
                            text = "No hay barberos aprobados vinculados a esta barbería en este momento.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(shopBarbers, key = { it.id }) { barber ->
                    ObsidianCard(onClick = { onOpenBarber(barber.id) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            BarberAvatar(
                                photoUrl = barber.photoUrl,
                                displayName = barber.displayName,
                                size = 48.dp,
                                onlineDot = barber.online
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(barber.displayName, style = MaterialTheme.typography.titleSmall)
                                RatingStarsRow(rating = barber.ratingAvg, count = barber.ratingCount)
                            }
                            Text(
                                text = "Ver perfil",
                                style = MaterialTheme.typography.labelMedium,
                                color = BurnishedGold
                            )
                        }
                    }
                }
            }

            if (shopServices.isNotEmpty()) {
                item {
                    Text("Servicios disponibles en salón", style = MaterialTheme.typography.titleMedium)
                }
                items(shopServices, key = { it.id }) { svc ->
                    ObsidianCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(svc.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${svc.durationMinutes} min",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = MauriBarberDomainLogic.formatEuros(svc.basePriceCents),
                                style = MaterialTheme.typography.titleMedium,
                                color = ChampagneGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }

        Surface(color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, HairlineSlate)) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                GoldPrimaryButton(
                    text = "Reservar en esta barbería",
                    icon = Icons.Filled.CalendarMonth,
                    testTag = "book_at_shop_button",
                    onClick = { onBookAtShop(shop, shopBarbers.firstOrNull()?.id) }
                )
            }
        }
    }
}
