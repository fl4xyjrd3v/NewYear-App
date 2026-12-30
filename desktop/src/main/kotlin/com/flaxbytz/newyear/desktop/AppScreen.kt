package com.flaxbytz.newyear.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.composemediaplayer.VideoPlayerSurface

private val colors get() = NewYearColors

/** Warna disko untuk elemen ke-[index]; di luar mode disko warna aslinya. */
private fun AppController.disco(index: Int, fallback: Color): Color =
    discoHue?.let { Color.hsv((it + index * 47f) % 360f, 0.5f, 1f) } ?: fallback

@Composable
internal fun AppScreen(controller: AppController) {
    MaterialTheme(colorScheme = NewYearColors) {
        Surface(Modifier.fillMaxSize(), color = colors.surface, contentColor = colors.onSurface) {
            val countdown = controller.countdown
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(countdown.background))) {
                MainContent(controller, countdown)
                EffectsLayer(controller.fireworks, controller.celebrationFx)
                FlashOverlay(controller)
                Messages(controller, Modifier.align(Alignment.BottomCenter))
                Dialogs(controller)
            }
        }
    }
}

@Composable
private fun MainContent(controller: AppController, countdown: Countdown) {
    // Guncangan: sekali tepat saat tahun berganti, lalu berulang sebagai pengganti getaran.
    val burst = remember { Animatable(0f) }
    LaunchedEffect(controller.burst) {
        if (controller.burst > 0) {
            burst.snapTo(0f)
            burst.animateTo(
                0f,
                keyframes {
                    durationMillis = 700
                    14f at 100
                    -14f at 200
                    10f at 300
                    -10f at 400
                    6f at 500
                    -6f at 600
                },
            )
        }
    }
    val rumble = remember { Animatable(0f) }
    LaunchedEffect(controller.shaking) {
        if (controller.shaking) {
            repeat(9) {
                rumble.animateTo(3f, tween(35, easing = LinearEasing))
                rumble.animateTo(-3f, tween(35, easing = LinearEasing))
            }
        }
        rumble.snapTo(0f)
    }

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { translationX = (burst.value + rumble.value) * density }
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Header(controller)
            Text(
                if (countdown.year == 0) {
                    "Menyinkronkan waktu…"
                } else if (countdown.afterMidnight) {
                    "Selamat Tahun Baru ${countdown.year}! 🎆"
                } else {
                    "Siap menyambut ${countdown.year}? 🎆"
                },
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.titleLarge,
                color = controller.disco(1, colors.onSurface),
            )
            Text(
                countdown.clock,
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.displaySmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                color = controller.disco(2, colors.onSurface),
            )
            if (countdown.year != 0) {
                Text(
                    if (countdown.afterMidnight) {
                        "${countdown.year} sudah berjalan selama:"
                    } else {
                        "1 Januari ${countdown.year} dalam:"
                    },
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = controller.disco(3, colors.onSurfaceVariant),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(controller, 4, countdown.days, "HARI", Modifier.weight(1f))
                Tile(controller, 5, countdown.hours, "JAM", Modifier.weight(1f))
                Tile(controller, 6, countdown.minutes, "MENIT", Modifier.weight(1f))
                Tile(controller, 7, countdown.seconds, "DETIK", Modifier.weight(1f), highlight = true)
            }
            Surface(
                Modifier.padding(top = 18.dp),
                shape = RoundedCornerShape(18.dp),
                color = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
            ) {
                Text(
                    countdown.date,
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = controller.disco(8, colors.onSecondaryContainer),
                )
            }
            countdown.status?.let {
                Text(
                    it,
                    Modifier.padding(top = 14.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = controller.disco(9, colors.tertiary),
                )
            }
            VideoCard(controller, countdown.year)
            Text(
                "© ${countdown.footerYear} Flaxbytz, All Rights Reserved",
                Modifier.fillMaxWidth().padding(vertical = 28.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = controller.disco(12, colors.onSurfaceVariant),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Header(controller: AppController) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "NewYear",
            Modifier.weight(1f),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = controller.disco(0, colors.primary),
        )
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(colors.surfaceContainerHigh)
                .combinedClickable(onLongClick = controller::askLogout, onClick = controller::showProfile),
            contentAlignment = Alignment.Center,
        ) {
            val photo = controller.photo
            if (photo != null) {
                Image(photo, "Foto profil Google", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text(controller.account?.name?.take(1)?.uppercase() ?: "👤")
            }
        }
        Spacer(Modifier.width(8.dp))
        var expanded by remember { mutableStateOf(false) }
        Box {
            TextButton(onClick = { expanded = true }) { Text("⋮", fontSize = 24.sp) }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                fun choose(action: () -> Unit) {
                    expanded = false
                    action()
                }
                DropdownMenuItem(text = { Text("Tentang") }, onClick = { choose(controller::showAbout) })
                if (controller.isDeveloper) {
                    DropdownMenuItem(
                        text = { Text("Fitur Developer") },
                        leadingIcon = { Checkbox(controller.developerMode, onCheckedChange = null) },
                        onClick = { choose(controller::toggleDeveloperMode) },
                    )
                }
                if (controller.developerMode) {
                    DropdownMenuItem(text = { Text("Demo Perayaan") }, onClick = { choose(controller::startDemo) })
                    DropdownMenuItem(text = { Text("Reset Demo") }, onClick = { choose(controller::resetDemo) })
                }
            }
        }
    }
}

/** Sama dengan OvershootInterpolator Android (tegangan 2). */
private val Overshoot = Easing { fraction ->
    val t = fraction - 1f
    t * t * (3f * t + 2f) + 1f
}

@Composable
private fun Tile(
    controller: AppController,
    index: Int,
    value: String,
    unit: String,
    modifier: Modifier,
    highlight: Boolean = false,
) {
    val scale = remember { Animatable(1f) }
    suspend fun pulse(target: Float) {
        scale.snapTo(1f)
        scale.animateTo(target, tween(110))
        scale.animateTo(1f, tween(190, easing = Overshoot))
    }
    LaunchedEffect(controller.burst) { if (controller.burst > 0) pulse(1.2f) }
    if (highlight) LaunchedEffect(controller.secondPulse) { if (controller.secondPulse > 0) pulse(1.12f) }

    val content = if (highlight) colors.onTertiaryContainer else colors.onSurfaceVariant
    val background = controller.discoHue?.let { Color.hsv((it + index * 47f + 180f) % 360f, 0.7f, 0.32f) }
        ?: if (highlight) colors.tertiaryContainer else colors.surfaceContainerHigh
    val stroke = controller.discoHue?.let { Color.hsv((it + index * 47f + 90f) % 360f, 0.8f, 1f) }
        ?: if (highlight) colors.tertiary else colors.outlineVariant
    Card(
        modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = background, contentColor = content),
        border = BorderStroke(1.dp, stroke),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                value,
                style = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                color = controller.disco(index, if (highlight) colors.onTertiaryContainer else colors.primary),
                maxLines = 1,
            )
            Text(unit, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.4.sp)
        }
    }
}

@Composable
private fun VideoCard(controller: AppController, year: Int) {
    Card(
        Modifier.fillMaxWidth().padding(top = 24.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer, contentColor = colors.onSurface),
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "🎵 Temani hitung mundur",
                Modifier.padding(start = 8.dp, bottom = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                color = controller.disco(10, colors.onSurface),
            )
            Box(
                Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(20.dp)).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                val video = controller.video
                if (video != null) {
                    VideoPlayerSurface(video, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                } else {
                    Text(
                        "Video belum ada. Taruh berkasnya di:\n${controller.videoHint}",
                        Modifier.padding(16.dp),
                        textAlign = TextAlign.Center,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            if (year != 0) {
                Text(
                    "Video ini akan otomatis diputar saat jam 23.58.59 pada 31 Desember ${year - 1}.",
                    Modifier.padding(start = 8.dp, top = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = controller.disco(11, colors.onSurfaceVariant),
                )
            }
        }
    }
}

/** Kilatan putih saat tahun berganti, dan kedipan pengganti senter. */
@Composable
private fun FlashOverlay(controller: AppController) {
    val burst = remember { Animatable(0f) }
    LaunchedEffect(controller.burst) {
        if (controller.burst > 0) {
            burst.snapTo(0.9f)
            burst.animateTo(0f, tween(900))
        }
    }
    val alpha = maxOf(burst.value, if (controller.flash) 0.3f else 0f)
    if (alpha > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = alpha)))
}

/** Padanan Toast dan Snackbar Android. */
@Composable
private fun Messages(controller: AppController, modifier: Modifier) {
    Column(modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        controller.toast?.let {
            Surface(shape = RoundedCornerShape(24.dp), color = Color(0xFF323232), contentColor = Color.White) {
                Text(it, Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            }
        }
        controller.snack?.let { snack ->
            Surface(
                Modifier.padding(top = 12.dp).widthIn(max = 640.dp).fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = if (snack.error) colors.errorContainer else colors.inverseSurface,
                contentColor = if (snack.error) colors.onErrorContainer else colors.inverseOnSurface,
                shadowElevation = 6.dp,
            ) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(snack.message, Modifier.weight(1f).padding(vertical = 14.dp))
                    if (snack.actionLabel.isNotEmpty()) {
                        TextButton(onClick = snack.onAction) {
                            Text(
                                snack.actionLabel,
                                color = if (snack.error) colors.onErrorContainer else colors.inversePrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Dialog yang hanya bisa ditutup lewat tombolnya, kecuali [onDismiss] diberikan. */
@Composable
private fun Prompt(
    title: String,
    message: String,
    confirm: Pair<String, () -> Unit>?,
    dismiss: Pair<String, () -> Unit>? = null,
    onDismiss: () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            if (confirm != null) Button(onClick = confirm.second) { Text(confirm.first) }
        },
        dismissButton = {
            if (dismiss != null) TextButton(onClick = dismiss.second) { Text(dismiss.first) }
        },
    )
}

@Composable
private fun Dialogs(controller: AppController) {
    val quit: Pair<String, () -> Unit> = "Keluar" to controller::quit
    when (val dialog = controller.dialog) {
        null -> Unit
        AppDialog.Codec -> Prompt(
            "Codec video belum terpasang",
            if (isWindows) {
                "Video hitung mundur memakai AV1. Pasang AV1 Video Extension (gratis) dari Microsoft Store."
            } else {
                "Video hitung mundur memakai AV1. Kalau setuju, NewYear memasang ${Codecs.installSummary}. " +
                    "Sistem akan meminta kata sandi. Kalau tidak, aplikasi ditutup."
            },
            confirm = "Pasang" to controller::installCodecs,
            dismiss = if (isWindows) "Lanjut tanpa video" to controller::skipCodecs else quit,
        )
        is AppDialog.CodecStore -> Prompt(
            "Pasang lewat Microsoft Store",
            if (dialog.stillMissing) {
                "AV1 Video Extension belum terdeteksi. Tunggu pemasangan selesai, lalu cek lagi."
            } else {
                "Tekan Dapatkan di Microsoft Store. Setelah selesai, kembali ke sini lalu tekan Cek lagi."
            },
            confirm = "Cek lagi" to controller::recheckCodecs,
            dismiss = "Lanjut tanpa video" to controller::skipCodecs,
        )
        AppDialog.CodecInstalling -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Memasang codec…") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(32.dp))
                    Spacer(Modifier.width(16.dp))
                    Text("Masukkan kata sandi bila diminta, lalu tunggu sampai selesai.")
                }
            },
            confirmButton = {},
        )
        is AppDialog.CodecFailed -> Prompt(
            "Pemasangan codec gagal",
            dialog.detail.ifBlank { "Kata sandi dibatalkan atau pemasang paket tidak bisa dijalankan." },
            confirm = "Coba lagi" to controller::installCodecs,
            dismiss = quit,
        )
        AppDialog.Login -> if (controller.build.googleConfigured) {
            Prompt(
                "Masuk untuk melanjutkan",
                "Gunakan akun Google untuk menampilkan nama dan foto profil di aplikasi ini. " +
                    "Login dibuka di browser.",
                confirm = "Lanjutkan dengan Google" to controller::signIn,
                dismiss = quit,
            )
        } else {
            Prompt(
                "Konfigurasi Google Login",
                "Build ini dibuat tanpa client ID Google untuk desktop, jadi login belum bisa dipakai. " +
                    "Login Google diperlukan untuk membuka aplikasi.",
                confirm = quit,
            )
        }
        AppDialog.LoginWaiting -> Prompt(
            "Menunggu login",
            "Selesaikan login Google di browser.",
            confirm = null,
            dismiss = "Batal" to controller::cancelSignIn,
        )
        is AppDialog.LoginFailed -> Prompt(
            "Login belum berhasil",
            "Pilih akun Google untuk melanjutkan, atau keluar dari aplikasi.\n\n${dialog.detail}",
            confirm = "Coba lagi" to controller::signIn,
            dismiss = quit,
        )
        AppDialog.Profile -> Prompt(
            "Akun Google",
            "${controller.account?.name.orEmpty()}\n${controller.account?.email.orEmpty()}",
            confirm = "Tutup" to controller::closeDialog,
            dismiss = "Keluar" to controller::askLogout,
            onDismiss = controller::closeDialog,
        )
        AppDialog.Logout -> Prompt(
            "Keluar dari akun?",
            "Nama dan foto akun akan dihapus dari perangkat ini.",
            confirm = "Keluar" to controller::logout,
            dismiss = "Batal" to controller::closeDialog,
            onDismiss = controller::closeDialog,
        )
        AppDialog.About -> Prompt(
            "Tentang",
            "NewYear\nIdentifier: com.flaxbytz.newyear\nVersi ${controller.build.version}\n" +
                "MIT License • Open source",
            confirm = "Tutup" to controller::closeDialog,
            dismiss = "Lihat kode sumber di GitHub" to {
                SystemControl.openUrl("https://github.com/fl4xyjrd3v/NewYear-App")
            },
            onDismiss = controller::closeDialog,
        )
        is AppDialog.End -> Prompt(
            "⭐ Aplikasi ini akan dihapus",
            "Perayaan selesai. NewYear akan dihapus dari komputer ini dalam ${dialog.secondsLeft} detik; " +
                "sistem meminta konfirmasi lebih dulu.",
            confirm = "Hapus(${dialog.secondsLeft})" to controller::uninstall,
            dismiss = "Batalkan" to controller::keepInstalled,
        )
        AppDialog.Stay -> Prompt(
            "Kamu yakin?",
            "Aplikasi ini dirancang akhir tahun dan dihapus ketika sudah tahun baru, jika kamu ingin " +
                "aplikasi ini terpasang, maka akan menghitung mundur untuk tahun depan.",
            confirm = "Oke" to controller::startNextYear,
            dismiss = "Hapus" to controller::uninstall,
        )
        is AppDialog.Reply -> {
            var text by remember(dialog) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = controller::closeDialog,
                title = { Text("Balas") },
                text = { OutlinedTextField(text, onValueChange = { text = it }, singleLine = true) },
                confirmButton = {
                    Button(onClick = { controller.sendReply(dialog.index, text) }) { Text("Kirim") }
                },
                dismissButton = { TextButton(onClick = controller::closeDialog) { Text("Batal") } },
            )
        }
    }
}
