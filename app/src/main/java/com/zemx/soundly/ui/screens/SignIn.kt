package com.zemx.soundly.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Api
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.JetBrainsMono
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme

/** Soundly mark from design/brand/soundly-icon.svg: five rounded bars on graphite. */
@Composable
fun SoundlyMark(modifier: Modifier = Modifier) {
    Canvas(modifier.size(72.dp).clip(SS.Xl).background(androidx.compose.ui.graphics.Color(0xFF161618))) {
        val k = size.width / 100f
        listOf(22f to (42f to 58f), 36f to (30f to 70f), 50f to (22f to 78f), 64f to (34f to 66f), 78f to (43f to 57f)).forEach { (x, y) ->
            drawLine(androidx.compose.ui.graphics.Color(0xFF1ED760), Offset(x * k, y.first * k), Offset(x * k, y.second * k), 10f * k, StrokeCap.Round)
        }
    }
}

@Composable
fun SignInScreen(vm: AppVm, onDone: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var inviteCode by androidx.compose.runtime.remember(vm.pendingInvite) { androidx.compose.runtime.mutableStateOf(vm.pendingInvite.orEmpty()) }
    var inviteValid by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
    androidx.compose.runtime.LaunchedEffect(inviteCode) {
        val c = inviteCode.trim()
        inviteValid = if (c.length >= 4) vm.checkInviteValid(c) else null
    }
    fun openBrowserGoogle() {
        val q = inviteCode.trim().takeIf { it.isNotBlank() }?.let { "?invite=${android.net.Uri.encode(it)}" }.orEmpty()
        val url = "${vm.api.base}/api/auth/google/start$q"
        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
    }
    SignInContent(
        pairing = vm.pairing,
        error = vm.signInError,
        inviteCode = inviteCode,
        inviteValid = inviteValid,
        onInviteChange = { inviteCode = it.uppercase().take(32) },
        onGoogle = {
            val webClientId = com.zemx.soundly.BuildConfig.GOOGLE_WEB_CLIENT_ID
            if (webClientId.isBlank()) {
                openBrowserGoogle()
            } else {
                scope.launch {
                    try {
                        val cm = androidx.credentials.CredentialManager.create(ctx)
                        val opt = com.google.android.libraries.identity.googleid.GetGoogleIdOption.Builder()
                            .setFilterByAuthorizedAccounts(false)
                            .setServerClientId(webClientId)
                            .build()
                        val req = androidx.credentials.GetCredentialRequest.Builder().addCredentialOption(opt).build()
                        val res = cm.getCredential(ctx, req)
                        val idToken = com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(res.credential.data).idToken
                        vm.googleSignIn(idToken, inviteCode)
                    } catch (_: Exception) {
                        openBrowserGoogle()
                    }
                }
            }
        },
        onStart = vm::startPairing,
        onCancel = vm::cancelPairing,
        onGuest = vm::guestSignIn,
        onSkip = { vm.pendingInvite = null; onDone() },
    )
}

@Composable
fun SignInContent(
    pairing: Api.Pairing?,
    error: String?,
    inviteCode: String = "",
    inviteValid: Boolean? = null,
    onInviteChange: (String) -> Unit = {},
    onGoogle: () -> Unit = {},
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onGuest: () -> Unit,
    onSkip: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(SC.Graphite).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(top = 16.dp)) { SoundlyMark() }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt("Sign in to Soundly", ST.DisplayLgMobile, align = TextAlign.Center, maxLines = 2)
            Txt("Sign in with Google, enter an invite code if you're new, or link with a watch code.", ST.BodyMd, SC.OnSurfaceVariant, align = TextAlign.Center, maxLines = 3)
        }
        if (pairing != null) {
            Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Txt("Your code", ST.LabelMd, SC.OnSurfaceVariant)
                Txt(pairing.code.chunked(3).joinToString(" "), ST.DisplayLgMobile.copy(fontFamily = JetBrainsMono), SC.Primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LoadingBlob(size = 20.dp)
                    Txt("Waiting for approval…", ST.LabelMd, SC.OnSurfaceVariant)
                }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Step("1", "Open soundly.zemx.in in a browser and sign in.")
                Step("2", "Go to Settings and find the Watch section.")
                Step("3", "Type the code above. This screen continues by itself.")
            }
            Pill("Cancel", onCancel, Modifier.fillMaxWidth(), kind = 1)
        } else {
            // New user invite code (optional; pre-filled from /s/invite/<code> deep link)
            Column(Modifier.fillMaxWidth().clip(SS.Lg).background(SC.Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("New user invite code (optional)", ST.LabelMd, SC.OnSurfaceVariant)
                Box(Modifier.fillMaxWidth().clip(SS.Full).background(SC.SurfaceHigh).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (inviteCode.isEmpty()) Txt("Paste invite code", ST.BodyMd, SC.OnSurfaceVariant)
                    androidx.compose.foundation.text.BasicTextField(
                        value = inviteCode,
                        onValueChange = onInviteChange,
                        singleLine = true,
                        textStyle = ST.BodyLg.copy(color = SC.OnSurface, fontFamily = JetBrainsMono),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(SC.Primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (inviteValid != null) {
                    Txt(if (inviteValid) "Invite code is valid" else "Invite code not found or expired", ST.LabelSm, if (inviteValid) SC.Primary else SC.Error)
                }
            }
            Pill("Sign in with Google", onGoogle, Modifier.fillMaxWidth(), icon = "login")
            Pill("Link with watch code", onStart, Modifier.fillMaxWidth(), kind = 1, icon = "devices")
            Pill("Preview as guest", onGuest, Modifier.fillMaxWidth(), kind = 2)
            Txt("Continue with demo data", ST.LabelLg, SC.OnSurfaceVariant, Modifier.tap(onSkip, 0.95f).padding(12.dp))
        }
        if (error != null) Txt(error, ST.LabelMd, SC.Error, align = TextAlign.Center, maxLines = 3)
    }
}

@Composable
private fun Step(n: String, text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(SS.Full).background(SC.SurfaceHigh), contentAlignment = Alignment.Center) { Txt(n, ST.MonoSm, SC.Primary) }
        Txt(text, ST.BodyMd, SC.OnSurface, Modifier.weight(1f), maxLines = 3)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun SignInPreview() = SoundlyTheme { SignInContent(Api.Pairing("482913", "x", 600), null, onStart = {}, onCancel = {}, onGuest = {}, onSkip = {}) }
