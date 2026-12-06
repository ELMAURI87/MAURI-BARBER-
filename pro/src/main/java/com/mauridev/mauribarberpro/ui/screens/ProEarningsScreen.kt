package com.mauridev.mauribarberpro.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mauridev.mauribarberpro.data.model.BarberPayoutStatus
import com.mauridev.mauribarberpro.data.model.BarberProfile
import com.mauridev.mauribarberpro.data.model.PaymentRecord
import com.mauridev.mauribarberpro.data.model.ProEarningsSummary
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import com.mauridev.mauribarberpro.ui.theme.ProAmber
import com.mauridev.mauribarberpro.ui.theme.ProCopper
import com.mauridev.mauribarberpro.ui.theme.ProEmerald
import com.mauridev.mauribarberpro.ui.theme.ProGold
import com.mauridev.mauribarberpro.ui.theme.ProObsidian
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceDark
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceElevated

@Composable
fun ProEarningsScreen(
    barberProfile: BarberProfile,
    payoutStatus: BarberPayoutStatus?,
    summary: ProEarningsSummary,
    payments: List<PaymentRecord>,
    isOpeningStripe: Boolean,
    onStartStripeOnboarding: ((String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val payoutsReady = barberProfile.stripePayoutsEnabled || payoutStatus?.payoutsEnabled == true
    val detailsDone = barberProfile.stripeOnboardingComplete || payoutStatus?.detailsSubmitted == true

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ProObsidian)
            .statusBarsPadding(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Ingresos y Liquidaciones", style = MaterialTheme.typography.headlineMedium, color = ProGold)
                Text(
                    "Datos confirmados por el backend de Mauri Barber (EUR)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Daily / Weekly / Monthly Confirmed Net KPIs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EarningsKpiCard(
                    label = "Hoy",
                    value = ProDomainLogic.formatEuro(summary.dailyNetCents),
                    accent = ProEmerald,
                    modifier = Modifier.weight(1f)
                )
                EarningsKpiCard(
                    label = "Semana",
                    value = ProDomainLogic.formatEuro(summary.weeklyNetCents),
                    accent = ProGold,
                    modifier = Modifier.weight(1f)
                )
                EarningsKpiCard(
                    label = "Mes",
                    value = ProDomainLogic.formatEuro(summary.monthlyNetCents),
                    accent = ProCopper,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Detailed Breakdown Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Resumen confirmado", style = MaterialTheme.typography.titleMedium, color = ProGold)
                    BreakdownRow("Servicios realizados", "${summary.completedServicesCount}")
                    BreakdownRow("Cobros en efectivo (neto)", ProDomainLogic.formatEuro(summary.cashNetCents))
                    BreakdownRow("Pagos online (neto)", ProDomainLogic.formatEuro(summary.onlineNetCents))
                    BreakdownRow("Comisiones de la plataforma", ProDomainLogic.formatEuro(summary.totalCommissionCents))
                    BreakdownRow(
                        "Total neto acumulado",
                        ProDomainLogic.formatEuro(summary.totalNetCents),
                        highlight = ProEmerald
                    )
                }
            }
        }

        // Stripe Connect Express Hosted Onboarding Card (NEVER collects IBAN in app)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                border = BorderStroke(1.dp, if (payoutsReady) ProEmerald else ProGold.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (payoutsReady) Icons.Filled.Verified else Icons.Filled.AccountBalance,
                                contentDescription = null,
                                tint = if (payoutsReady) ProEmerald else ProGold
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Stripe Connect · Cobros", style = MaterialTheme.typography.titleMedium)
                        }
                        Surface(
                            color = (if (payoutsReady) ProEmerald else ProAmber).copy(alpha = 0.18f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = when {
                                    payoutsReady -> "Activo"
                                    detailsDone -> "En revisión"
                                    else -> "Pendiente"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (payoutsReady) ProEmerald else ProAmber,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = if (payoutsReady) {
                            "Tu cuenta de transferencias en Stripe Connect está verificada y lista para recibir liquidaciones en EUR."
                        } else {
                            "Completa el alta de cobros y tu cuenta bancaria directamente en el entorno seguro de Stripe Connect. MAURI BARBER PRO nunca solicita ni almacena tus credenciales bancarias."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            onStartStripeOnboarding { url ->
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            }
                        },
                        enabled = !isOpeningStripe,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ProGold,
                            contentColor = ProObsidian
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("pro_stripe_connect_button")
                    ) {
                        if (isOpeningStripe) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = ProObsidian)
                        } else {
                            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (payoutsReady) "Gestionar cuenta en Stripe Connect"
                                else "Completar alta en Stripe Connect"
                            )
                        }
                    }
                }
            }
        }

        // Confirmed Settlements & Payment Movements List
        item {
            Text(
                text = "Movimientos y liquidaciones (${payments.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (payments.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.ReceiptLong, contentDescription = null, tint = ProGold, modifier = Modifier.size(34.dp))
                        Text("Aún no hay cobros registrados", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Cuando finalices servicios, cada liquidación confirmada por el servidor aparecerá aquí.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(payments, key = { it.id }) { payment ->
                val isCash = payment.method == "CASH"
                val confirmed = payment.status in ProDomainLogic.CONFIRMED_PAYMENT_STATUSES
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isCash) Icons.Filled.Payments else Icons.Filled.CreditCard,
                                contentDescription = null,
                                tint = if (confirmed) ProEmerald else ProAmber
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isCash) "Pago en efectivo" else "Pago online Stripe",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${ProDomainLogic.formatDateTimeEs(payment.createdAt?.toDate()?.time ?: 0L)} · ${payment.status}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Comisión: ${ProDomainLogic.formatEuro(payment.commissionCents)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = ProDomainLogic.formatEuro(payment.barberNetCents),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (confirmed) ProEmerald else ProAmber,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Bruto ${ProDomainLogic.formatEuro(payment.amountCents)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EarningsKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ProSurfaceElevated),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BreakdownRow(
    label: String,
    value: String,
    highlight: Color? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = highlight ?: MaterialTheme.colorScheme.onSurface,
            fontWeight = if (highlight != null) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}
