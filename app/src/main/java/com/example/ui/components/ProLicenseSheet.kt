package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.license.ProLicenseState
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.OnTallyAmber
import com.example.ui.theme.SignalFail
import com.example.ui.theme.SignalPass
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.theme.TallyAmberBright
import com.example.ui.theme.TallyAmberContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProLicenseSheet(
    licenseState: ProLicenseState,
    onActivate: (String, () -> Unit) -> Unit,
    onRevalidate: () -> Unit,
    onDeactivate: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var licenseInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Header Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                TallyAmberContainer,
                                StudioSurfaceVariant
                            )
                        )
                    )
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(TallyAmber.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WorkspacePremium,
                                contentDescription = null,
                                tint = TallyAmberBright,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "StockRender Pro",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    licenseState.isPcFreeEdition -> "PC Edition • Semua fitur terbuka 100% gratis"
                                    licenseState.isPro -> "Semua fitur mastering & shader terbuka"
                                    else -> "Lisensi tertutup • Bayar sekali via Gumroad"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    SpecPill(
                        text = when {
                            licenseState.isPcFreeEdition -> "PC FULL FREE"
                            licenseState.isPro -> "PRO AKTIF"
                            else -> "GRATIS"
                        },
                        accent = licenseState.isPro
                    )
                }
            }

            // Feature highlights
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = StudioSurfaceVariant,
                border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Fitur Eksklusif Pro",
                        style = MaterialTheme.typography.labelLarge,
                        color = TallyAmber
                    )
                    ProFeatureRow(
                        icon = Icons.Rounded.ColorLens,
                        title = "Color Grading & Vignette Studio",
                        detail = "4 filter sinematik (Cinema Warm, Cyber Cool, Luxury Gold, Noir Matte) aktif langsung di preview & MP4."
                    )
                    ProFeatureRow(
                        icon = Icons.Rounded.HighQuality,
                        title = "Master 4K UHD, 60 fps & 100 Mbps",
                        detail = "Gratis dibatasi hingga 1080p, 30 fps, dan 35 Mbps."
                    )
                    ProFeatureRow(
                        icon = Icons.Rounded.AutoFixHigh,
                        title = "Upscale 4× & Shader Detail Tajam",
                        detail = "Membuka perbesaran 4× serta profil Detail Tajam & Grafis/Vektor."
                    )
                    ProFeatureRow(
                        icon = Icons.Rounded.VerifiedUser,
                        title = "QC & Detektor Similar Content (30 Gambar)",
                        detail = "Saring kemiripan visual antar-batch, pilih 1 terbaik otomatis, plus cek blur, noise, eksposur & banding (Gratis maks 3 gambar)."
                    )
                    ProFeatureRow(
                        icon = Icons.Rounded.Insights,
                        title = "Riset Pasar H-60 & Brief Anti-Similar",
                        detail = "Buka semua 18 niche musiman & evergreen, generator judul/40 keyword SEO tanpa batas, & ekspor CSV Adobe Stock langsung dari pemenang QC."
                    )
                    ProFeatureRow(
                        icon = Icons.Rounded.Description,
                        title = "Export CSV Adobe Stock Batch",
                        detail = "Ekspor semua riwayat render sekaligus ke 1 file CSV siap unggah."
                    )
                }
            }

            if (licenseState.isPro) {
                // Active license info
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = SignalPass.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, SignalPass.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pro_active_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = SignalPass,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (licenseState.isPcFreeEdition) {
                                    "Edisi PC / Waydroid Aktif (Full Free)"
                                } else {
                                    "Lisensi Terverifikasi"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = SignalPass,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (licenseState.isPcFreeEdition) {
                            Text(
                                text = "Semua fitur Pro (4K, 60 fps, Color Grading, Upscale 4×, Riset Pasar H-60, QC 30 file & Ekspor CSV) terbuka gratis khusus di PC.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (licenseState.emailMasked.isNotBlank() && !licenseState.isPcFreeEdition) {
                            Text(
                                text = "Akun: ${licenseState.emailMasked}",
                                style = MonoSpecStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (licenseState.keyMasked.isNotBlank()) {
                            Text(
                                text = "Kode: ${licenseState.keyMasked}",
                                style = MonoSpecStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (licenseState.lastVerifiedMs > 0L) {
                            val dateStr = remember(licenseState.lastVerifiedMs) {
                                SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                                    .format(Date(licenseState.lastVerifiedMs))
                            }
                            Text(
                                text = "Dicek terakhir: $dateStr (offline grace 14 hari)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!licenseState.isPcFreeEdition) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                onClick = onRevalidate,
                                enabled = !licenseState.isVerifying,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pro_revalidate_button")
                            ) {
                                if (licenseState.isVerifying) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cek Ulang")
                                }
                            }
                            OutlinedButton(
                                onClick = onDeactivate,
                                enabled = !licenseState.isVerifying,
                                border = BorderStroke(1.dp, SignalFail.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("pro_deactivate_button")
                            ) {
                                Text("Lepas Lisensi", color = SignalFail)
                            }
                            }
                        }
                    }
                }
            } else {
                // Activation input
                OutlinedTextField(
                    value = licenseInput,
                    onValueChange = { licenseInput = it.replace(Regex("\\s+"), "") },
                    label = { Text("Kode Lisensi Gumroad") },
                    placeholder = { Text("XXXXXXXX-XXXXXXXX-XXXXXXXX-XXXXXXXX") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = TallyAmber
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrectEnabled = false
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TallyAmber,
                        unfocusedBorderColor = StudioBorder,
                        cursorColor = TallyAmber
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pro_license_key_input")
                )

                Button(
                    onClick = {
                        onActivate(licenseInput) {
                            licenseInput = ""
                        }
                    },
                    enabled = licenseInput.isNotBlank() && !licenseState.isVerifying,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TallyAmber,
                        contentColor = OnTallyAmber
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pro_activate_button")
                ) {
                    if (licenseState.isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = OnTallyAmber,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Memverifikasi…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Aktifkan Lisensi Pro", fontWeight = FontWeight.Bold)
                    }
                }

                if (licenseState.checkoutUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(licenseState.checkoutUrl))
                                context.startActivity(intent)
                            }
                        },
                        border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pro_buy_gumroad_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = TallyAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Beli Lisensi di Gumroad", color = TallyAmber)
                    }
                } else if (!licenseState.isConfigured) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = StudioSurfaceVariant,
                        border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Catatan build: GUMROAD_PRODUCT_ID dan GUMROAD_CHECKOUT_URL belum diisi di .env / Secrets. Setelah daftar Gumroad, masukkan ID produk agar aktivasi & tombol beli aktif.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            if (!licenseState.feedbackMessage.isNullOrBlank()) {
                Text(
                    text = licenseState.feedbackMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (licenseState.feedbackIsError) SignalFail else SignalPass,
                    modifier = Modifier.testTag("pro_license_feedback")
                )
            }

            Text(
                text = "Lisensi divalidasi langsung lewat HTTPS ke Gumroad, disimpan terenkripsi di perangkat (tidak ikut backup), dan dilindungi lisensi tertutup.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProFeatureRow(
    icon: ImageVector,
    title: String,
    detail: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TallyAmber,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
