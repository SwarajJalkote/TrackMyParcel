package dev.trackmyparcel.android.ui.detail

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.android.ui.components.BrowserSyncDialog
import dev.trackmyparcel.android.ui.components.CardTruckRouteBar
import dev.trackmyparcel.android.ui.components.DatePickerTile
import dev.trackmyparcel.android.ui.components.DeliveryCompanySelector
import dev.trackmyparcel.android.ui.components.GlassCircleIconButton
import dev.trackmyparcel.android.ui.components.GradientPrimaryButton
import dev.trackmyparcel.android.ui.components.ParcelDatePickerDialog
import dev.trackmyparcel.android.ui.components.ScanScreenshotButton
import dev.trackmyparcel.android.ui.components.StagePillSelector
import dev.trackmyparcel.android.ui.components.parcelCardStyle
import dev.trackmyparcel.android.ui.theme.AppPalette
import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.SyncError
import dev.trackmyparcel.core.parser.CourierRule
import dev.trackmyparcel.core.parser.ParsedLink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class StepState { COMPLETED, ACTIVE, UPCOMING }

private data class JourneyStep(
    val title: String,
    val subtitle: String,
    val state: StepState,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParcelDetailScreen(
    parcel: Parcel,
    courierLabel: String,
    isClosedEcosystem: Boolean = false,
    onBack: () -> Unit,
    onShare: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onFixTracking: () -> Unit,
    onMarkStage: (ShipmentStage) -> Unit,
    onUpdateUserFields: (
        title: String,
        storeName: String,
        trackingUrl: String,
        trackingNumber: String,
        courierId: CourierId,
        stage: ShipmentStage,
        destination: String,
        orderedIso: String,
        expectedIso: String,
        notes: String
    ) -> Unit,
    courierRules: List<CourierRule> = emptyList(),
    parseInput: (String) -> ParsedLink = { raw ->
        ParsedLink(raw, null, CourierId.GENERIC, "Other", null, null, 0f)
    },
    searchCities: (String) -> List<GeoPlace> = { emptyList() },
    onBrowserSyncExtract: (pageUrl: String, visibleText: String) -> Unit = { _, _ -> },
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val reduceMotion = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    val style = parcelCardStyle(parcel)
    var copied by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var showBrowserSync by remember { mutableStateOf(false) }
    var showConfirmSheet by remember { mutableStateOf(false) }

    // Staggered `.rise` entrances matching HTML (0ms, 80ms, 140ms, 200ms)
    val heroRise = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val idRise = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val resolveRise = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val timelineRise = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(parcel.id.value) {
        if (!reduceMotion) {
            val spec = spring<Float>(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow)
            launch { heroRise.animateTo(1f, spec) }
            launch { delay(80L); idRise.animateTo(1f, spec) }
            launch { delay(140L); resolveRise.animateTo(1f, spec) }
            launch { delay(200L); timelineRise.animateTo(1f, spec) }
        }
    }

    val expected = parcel.effectiveExpectedDate
    val bigEtaText = when {
        parcel.stage == ShipmentStage.DELIVERED && parcel.actualDeliveredDate != null ->
            Formatters.formatDate(parcel.actualDeliveredDate!!)
        expected != null -> Formatters.formatDate(expected)
        else -> parcel.stage.displayLabel
    }
    val subEtaLabel = when {
        parcel.stage == ShipmentStage.DELIVERED -> "Delivered"
        parcel.stage == ShipmentStage.CANCELLED -> "Cancelled"
        parcel.stage == ShipmentStage.RETURNED_TO_SENDER -> "Returned"
        expected != null -> "Arriving"
        else -> "Status"
    }
    val windowText = Formatters.formatWindow(parcel.eta.earliestDate, parcel.eta.latestDate)
    val lastError = parcel.sync.lastError
    val showResolveCard = !parcel.stage.isTerminal && !isClosedEcosystem && lastError != null
    val showClosedEcosystemCard = !parcel.stage.isTerminal && isClosedEcosystem

    val steps = remember(parcel) { buildJourneySteps(parcel, windowText) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header matching HTML: Back | Live tracking | Share + Trash
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                GlassCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart)
                )
                Text(
                    text = "Live tracking",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.align(Alignment.Center)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    GlassCircleIconButton(
                        icon = Icons.Rounded.Share,
                        contentDescription = "Share tracking link",
                        onClick = { onShare(parcel.canonicalUrl ?: parcel.trackingUrl) }
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.07f))
                            .border(1.dp, Color.White.copy(alpha = 0.09f), CircleShape)
                            .clickable { showConfirmSheet = true }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove parcel",
                            tint = Color(0xFFFDA4AF),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 104.dp)
            ) {
                // 1. Hero gradient card (`rounded-[24px]`)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = heroRise.value.coerceIn(0f, 1f)
                            translationY = (1f - heroRise.value) * 30.dp.toPx()
                        }
                        .clip(RoundedCornerShape(24.dp))
                        .background(style.brush)
                        .border(1.dp, AppPalette.CardBorderSubtle, RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Column {
                        Text(
                            text = subEtaLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = Color.White.copy(alpha = 0.75f)
                        )
                        Text(
                            text = bigEtaText,
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp, lineHeight = 42.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = Formatters.parcelHeadline(parcel),
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOfNotNull(
                                "Via $courierLabel",
                                parcel.orderedDate?.let { "Ordered ${Formatters.formatDateAbsolute(it)}" }
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Spacer(Modifier.height(14.dp))
                        CardTruckRouteBar(
                            route = parcel.eta.routeProgress,
                            stage = parcel.stage,
                            isDarkGlass = style.isDarkGlass,
                            truckTint = style.accent,
                            reduceMotion = reduceMotion
                        )
                    }
                }

                // 2. Tracking ID glass card with Copy pill
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.07f),
                    contentColor = Color.White,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .graphicsLayer {
                            alpha = idRise.value.coerceIn(0f, 1f)
                            translationY = (1f - idRise.value) * 30.dp.toPx()
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF6C7CFF).copy(alpha = 0.2f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = Color(0xFFAEB8FF),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tracking ID",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = Color.White.copy(alpha = 0.5f)
                            )
                            Text(
                                text = parcel.trackingNumber ?: parcel.trackingUrl.removePrefix("https://"),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, letterSpacing = 0.4.sp),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val copyValue = parcel.trackingNumber ?: parcel.trackingUrl
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (copied) Color(0xFF34D399).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.1f))
                                .clickable {
                                    clipboard.setText(AnnotatedString(copyValue))
                                    copied = true
                                }
                                .padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                tint = if (copied) Color(0xFF34D399) else Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (copied) "Copied" else "Copy",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = if (copied) Color(0xFF34D399) else Color.White
                            )
                        }
                    }
                }

                // 3. Closed-ecosystem info card (Amazon, Tata 1mg, Flipkart, etc.) OR conditional Resolve warning card
                if (showClosedEcosystemCard) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF6C7CFF).copy(alpha = 0.12f),
                        contentColor = Color.White,
                        border = BorderStroke(1.dp, Color(0xFF93C5FD).copy(alpha = 0.28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = resolveRise.value.coerceIn(0f, 1f)
                                translationY = (1f - resolveRise.value) * 30.dp.toPx()
                            }
                            .clickable(onClick = onFixTracking)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF6C7CFF).copy(alpha = 0.22f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = Color(0xFFBFDBFE),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Tracked in $courierLabel app",
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Private API · tap to update or switch AWB",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                    color = Color.White.copy(alpha = 0.6f),
                                    maxLines = 2
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            if (parcel.trackingUrl.startsWith("https://", ignoreCase = true)) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF6C7CFF).copy(alpha = 0.28f))
                                        .clickable { showBrowserSync = true }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.TravelExplore,
                                        contentDescription = "Fetch via browser",
                                        tint = Color(0xFFBFDBFE),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = "Update",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                } else if (showResolveCard) {
                    val errorCode = when (lastError) {
                        is SyncError.HttpFailure -> "HTTP ${lastError.code}"
                        SyncError.Offline -> "Offline"
                        is SyncError.RateLimited -> "Rate limited"
                        is SyncError.RequiresUserAuthOrCaptcha -> "Sign-in required"
                        SyncError.NotFound -> "Not found"
                        else -> "Sync error"
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFFBBF24).copy(alpha = 0.1f),
                        contentColor = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFFCD34D).copy(alpha = 0.3f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .graphicsLayer {
                                alpha = resolveRise.value.coerceIn(0f, 1f)
                                translationY = (1f - resolveRise.value) * 30.dp.toPx()
                            }
                            .clickable(onClick = onFixTracking)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AppPalette.WarningYellow)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = AppPalette.WarningText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Couldn't auto-fetch",
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Last fetch failed · $errorCode",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = Color.White.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(AppPalette.WarningYellow)
                                    .padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = "Resolve",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = AppPalette.WarningText
                                )
                            }
                        }
                    }
                }

                // 4. Full vertical Journey milestone card (`rounded-[24px]`)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White.copy(alpha = 0.07f),
                    contentColor = Color.White,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = timelineRise.value.coerceIn(0f, 1f)
                            translationY = (1f - timelineRise.value) * 30.dp.toPx()
                        }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Journey",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(14.dp))
                        steps.forEachIndexed { index, step ->
                            JourneyStepRow(
                                step = step,
                                isLast = index == steps.lastIndex,
                                reduceMotion = reduceMotion
                            )
                        }
                    }
            }
            }
        }

        // Bottom-right floating Edit FAB matching HomeScreen's glowing + button
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 18.dp)
                .size(54.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = CircleShape,
                    ambientColor = AppPalette.BrandBlue,
                    spotColor = AppPalette.BrandVioletLight
                )
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(AppPalette.BrandBlue, AppPalette.BrandVioletLight))
                )
                .clickable { showEditSheet = true }
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Edit parcel",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }

    // Edit parcel bottom sheet matching AddParcelSheet design philosophy
    if (showEditSheet) {
        EditParcelBottomSheet(
            parcel = parcel,
            courierRules = courierRules,
            parseInput = parseInput,
            searchCities = searchCities,
            onDismiss = { showEditSheet = false },
            onSave = { title, storeName, trackingUrl, trackingNumber, courierId, stage, dest, orderedIso, expectedIso, notes ->
                showEditSheet = false
                onUpdateUserFields(title, storeName, trackingUrl, trackingNumber, courierId, stage, dest, orderedIso, expectedIso, notes)
            }
        )
    }

    // Opt-in sandboxed browser sync for closed-ecosystem or failed tracking pages
    if (showBrowserSync && parcel.trackingUrl.startsWith("https://", ignoreCase = true)) {
        BrowserSyncDialog(
            initialUrl = parcel.canonicalUrl ?: parcel.trackingUrl,
            onDismiss = { showBrowserSync = false },
            onReadPageText = { pageUrl, visibleText ->
                showBrowserSync = false
                onBrowserSyncExtract(pageUrl, visibleText)
            }
        )
    }

    // Bottom-sheet remove confirmation matching HTML `#confirm`
    if (showConfirmSheet) {
        ModalBottomSheet(
            onDismissRequest = { showConfirmSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            containerColor = Color(0xFF15161F),
            dragHandle = null
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
                    )
                    .padding(horizontal = 20.dp)
                    .padding(top = 24.dp, bottom = 28.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF43F5E).copy(alpha = 0.2f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = Color(0xFFFDA4AF),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Remove this parcel?",
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Do you really want to stop tracking ${parcel.title}? This won't cancel your order.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 20.sp),
                    color = Color.White.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFF43F5E))
                        .clickable {
                            showConfirmSheet = false
                            onDelete()
                        }
                ) {
                    Text(
                        text = "Remove parcel",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable { showConfirmSheet = false }
                ) {
                    Text(
                        text = "Keep tracking",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

private fun buildJourneySteps(parcel: Parcel, windowText: String?): List<JourneyStep> {
    val origin = parcel.eta.routeProgress.originLabel ?: "Source"
    val dest = parcel.eta.routeProgress.destinationLabel ?: "Destination"
    val expected = parcel.effectiveExpectedDate
    val deliverySub = when {
        expected != null && windowText != null ->
            "Expected ${Formatters.formatDate(expected)} ($windowText)"
        expected != null -> "Expected ${Formatters.formatDate(expected)}"
        windowText != null -> "Expected $windowText"
        else -> dest
    }

    val orderedStep = parcel.orderedDate?.let {
        JourneyStep("Order placed", Formatters.formatDateAbsolute(it), StepState.COMPLETED, Icons.Rounded.Check)
    }

    if (parcel.stage == ShipmentStage.DELIVERED) {
        val realEvents = parcel.events.take(4).reversed().map { ev ->
            JourneyStep(
                title = ev.description,
                subtitle = listOfNotNull(ev.location?.label, Formatters.formatRelativeTime(ev.occurredAt)).joinToString(" · "),
                state = StepState.COMPLETED,
                icon = Icons.Rounded.Check
            )
        }
        return if (realEvents.isNotEmpty()) {
            listOfNotNull(orderedStep) + realEvents
        } else {
            listOfNotNull(orderedStep) + listOf(
                JourneyStep("Shipment picked up", origin, StepState.COMPLETED, Icons.Rounded.Check),
                JourneyStep(
                    "Delivered",
                    parcel.actualDeliveredDate?.let { Formatters.formatDate(it) } ?: dest,
                    StepState.COMPLETED,
                    Icons.Rounded.Home
                )
            )
        }
    }

    if (parcel.events.isNotEmpty()) {
        // Show real chronological history (latest active) + upcoming milestones truthfully.
        val recent = parcel.events.take(4).reversed()
        val list = mutableListOf<JourneyStep>()
        orderedStep?.let { list.add(it) }
        recent.forEachIndexed { idx, ev ->
            val isLatest = idx == recent.lastIndex
            list.add(
                JourneyStep(
                    title = ev.description,
                    subtitle = listOfNotNull(
                        ev.location?.label,
                        Formatters.formatRelativeTime(ev.occurredAt)
                    ).joinToString(" · "),
                    state = if (isLatest) StepState.ACTIVE else StepState.COMPLETED,
                    icon = if (isLatest) Icons.Rounded.LocalShipping else Icons.Rounded.Check
                )
            )
        }
        if (parcel.stage != ShipmentStage.OUT_FOR_DELIVERY && !parcel.stage.isTerminal) {
            list.add(JourneyStep("Out for delivery", dest, StepState.UPCOMING, Icons.AutoMirrored.Rounded.DirectionsBike))
        }
        if (!parcel.stage.isTerminal) {
            list.add(JourneyStep("Delivered", deliverySub, StepState.UPCOMING, Icons.Rounded.Home))
        }
        return list
    }

    // Fallback clean 4-step milestone stepper when no carrier scans exist yet.
    return listOfNotNull(orderedStep) + listOf(
        JourneyStep("Shipment picked up", origin, StepState.COMPLETED, Icons.Rounded.Check),
        JourneyStep("In transit · awaiting update", "Courier hasn't sent a new scan", StepState.ACTIVE, Icons.Rounded.LocalShipping),
        JourneyStep("Out for delivery", dest, StepState.UPCOMING, Icons.AutoMirrored.Rounded.DirectionsBike),
        JourneyStep("Delivered", deliverySub, StepState.UPCOMING, Icons.Rounded.Home)
    )
}

@Composable
private fun JourneyStepRow(
    step: JourneyStep,
    isLast: Boolean,
    reduceMotion: Boolean
) {
    val isPing = step.state == StepState.ACTIVE && !reduceMotion
    val pingScale by if (isPing) {
        rememberInfiniteTransition(label = "step_ping").animateFloat(
            initialValue = 1f,
            targetValue = 1.75f,
            animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Restart),
            label = "step_ping_scale"
        )
    } else remember { mutableFloatStateOf(1f) }
    val pingAlpha by if (isPing) {
        rememberInfiniteTransition(label = "step_ping_a").animateFloat(
            initialValue = 0.65f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Restart),
            label = "step_ping_alpha"
        )
    } else remember { mutableFloatStateOf(0f) }

    val lineColor = if (step.state == StepState.COMPLETED) {
        Color(0xFF34D399).copy(alpha = 0.6f)
    } else {
        Color.White.copy(alpha = 0.1f)
    }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (step.state == StepState.UPCOMING) 0.5f else 1f)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(28.dp)) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(28.dp)) {
                if (isPing) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .graphicsLayer {
                                scaleX = pingScale
                                scaleY = pingScale
                                alpha = pingAlpha
                            }
                            .clip(CircleShape)
                            .background(Color(0xFF7C8CFF))
                    )
                }
                when (step.state) {
                    StepState.COMPLETED -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF34D399))
                        ) {
                            Icon(step.icon, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                        }
                    }
                    StepState.ACTIVE -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF6C7CFF))
                        ) {
                            Icon(step.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                    StepState.UPCOMING -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        ) {
                            Icon(step.icon, contentDescription = null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(34.dp)
                        .background(lineColor)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.padding(bottom = if (isLast) 0.dp else 12.dp)) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Text(
                text = step.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = Color.White.copy(alpha = if (step.state == StepState.UPCOMING) 0.9f else 0.5f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditParcelBottomSheet(
    parcel: Parcel,
    courierRules: List<CourierRule>,
    parseInput: (String) -> ParsedLink,
    searchCities: (String) -> List<GeoPlace>,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        storeName: String,
        trackingUrl: String,
        trackingNumber: String,
        courierId: CourierId,
        stage: ShipmentStage,
        destination: String,
        orderedIso: String,
        expectedIso: String,
        notes: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(parcel.id) { mutableStateOf(parcel.title) }
    var storeName by remember(parcel.id) { mutableStateOf(parcel.storeName.orEmpty()) }
    var trackingUrl by remember(parcel.id) { mutableStateOf(parcel.canonicalUrl ?: parcel.trackingUrl) }
    var trackingNumber by remember(parcel.id) { mutableStateOf(parcel.trackingNumber.orEmpty()) }
    var courierId by remember(parcel.id) { mutableStateOf(parcel.courierId) }
    var stage by remember(parcel.id) { mutableStateOf(parcel.stage) }
    var destination by remember(parcel.id) { mutableStateOf(parcel.destination?.label.orEmpty()) }
    var notes by remember(parcel.id) { mutableStateOf(parcel.notes.orEmpty()) }
    var orderedDate by remember(parcel.id) { mutableStateOf(parcel.orderedDate) }
    var expectedOverride by remember(parcel.id) { mutableStateOf(parcel.userExpectedDateOverride) }

    var showOrderedPicker by remember { mutableStateOf(false) }
    var showExpectedPicker by remember { mutableStateOf(false) }
    var ocrNote by remember(parcel.id) { mutableStateOf<String?>(null) }
    var ocrFoundData by remember(parcel.id) { mutableStateOf(false) }

    val citySuggestions = remember(destination) {
        if (destination.length >= 2) searchCities(destination) else emptyList()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
        focusedContainerColor = Color.White.copy(alpha = 0.09f),
        unfocusedBorderColor = Color.White.copy(alpha = 0.09f),
        focusedBorderColor = AppPalette.BrandVioletLight,
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedLabelColor = Color(0xFFAEB8FF),
        unfocusedLabelColor = Color.White.copy(alpha = 0.55f)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Color(0xFF15161F),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Edit parcel", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
                GlassCircleIconButton(Icons.Rounded.Close, contentDescription = "Close", onClick = onDismiss, size = 36.dp)
            }

            ScanScreenshotButton(
                label = "Scan screenshot to autofill",
                onTextExtracted = { text ->
                    val parsed = parseInput(text)
                    val updates = mutableListOf<String>()
                    if (courierId == CourierId.GENERIC && parsed.courierId != CourierId.GENERIC) {
                        courierId = parsed.courierId
                        updates.add(parsed.courierDisplayName)
                    }
                    if (storeName.isBlank() && parsed.extractedStoreName != null) {
                        storeName = parsed.extractedStoreName!!
                        updates.add(storeName)
                    }
                    if (trackingUrl.isBlank()) {
                        (parsed.canonicalUrl ?: parsed.suggestedTrackingUrl)?.let {
                            trackingUrl = it
                            updates.add("Link")
                        }
                    }
                    if (trackingNumber.isBlank() && parsed.trackingNumber != null) {
                        trackingNumber = parsed.trackingNumber!!
                        updates.add("#${trackingNumber}")
                    }
                    parsed.extractedStage?.let {
                        stage = it
                        updates.add(it.displayLabel)
                    }
                    parsed.extractedExpectedDate?.let {
                        expectedOverride = it
                        updates.add("ETA ${Formatters.formatDateAbsolute(it)}")
                    }
                    if (orderedDate == null && parsed.extractedOrderedDate != null) {
                        orderedDate = parsed.extractedOrderedDate
                        updates.add("Ordered ${Formatters.formatDateAbsolute(parsed.extractedOrderedDate!!)}")
                    }
                    if (updates.isNotEmpty()) {
                        ocrFoundData = true
                        ocrNote = "Updated from screenshot: ${updates.joinToString(" · ")}"
                    } else {
                        ocrFoundData = false
                        ocrNote = "No new order details found in that photo."
                    }
                },
                onError = { err ->
                    ocrFoundData = false
                    ocrNote = err
                }
            )

            AnimatedVisibility(visible = ocrNote != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (ocrFoundData) AppPalette.Emerald.copy(alpha = 0.14f)
                            else Color.White.copy(alpha = 0.06f)
                        )
                        .border(
                            1.dp,
                            if (ocrFoundData) AppPalette.Emerald.copy(alpha = 0.35f)
                            else Color.White.copy(alpha = 0.1f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = if (ocrFoundData) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                        contentDescription = null,
                        tint = if (ocrFoundData) AppPalette.Emerald else Color(0xFF93C5FD),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = ocrNote.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ocrFoundData) Color.White else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Product name") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = storeName,
                onValueChange = { storeName = it },
                label = { Text("Company / store (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            if (courierRules.isNotEmpty()) {
                DeliveryCompanySelector(
                    courierRules = courierRules,
                    selectedCourierId = courierId,
                    customCompanyName = storeName,
                    onSelectCourier = { cid, label ->
                        courierId = cid
                        if (cid == CourierId.GENERIC && storeName.isBlank()) {
                            storeName = label
                        }
                    },
                    onCustomCompanyNameChange = { storeName = it }
                )
            }

            StagePillSelector(
                selected = stage,
                onSelect = { stage = it }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                DatePickerTile(
                    label = "Expected date",
                    valueText = expectedOverride?.let { Formatters.formatDateAbsolute(it) }
                        ?: parcel.carrierExpectedDate?.let { "Auto: ${Formatters.formatDateAbsolute(it)}" }
                        ?: "Set date",
                    hasValue = expectedOverride != null,
                    onClick = { showExpectedPicker = true },
                    onClear = { expectedOverride = null },
                    modifier = Modifier.weight(1f)
                )
                DatePickerTile(
                    label = "Ordered date",
                    valueText = orderedDate?.let { Formatters.formatDateAbsolute(it) } ?: "Set date",
                    hasValue = orderedDate != null,
                    onClick = { showOrderedPicker = true },
                    onClear = { orderedDate = null },
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = trackingUrl,
                onValueChange = { trackingUrl = it },
                label = { Text("Tracking URL") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = trackingNumber,
                onValueChange = { trackingNumber = it },
                label = { Text("Tracking / Order ID") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = destination,
                onValueChange = { destination = it },
                label = { Text("Destination city") },
                placeholder = { Text("e.g., Pune, IN") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            AnimatedVisibility(visible = citySuggestions.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    citySuggestions.take(4).forEach { suggestion ->
                        AssistChip(
                            onClick = { destination = suggestion.label },
                            label = { Text(suggestion.label) },
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                maxLines = 2,
                shape = RoundedCornerShape(18.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(4.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(0.78f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(onClick = onDismiss)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                GradientPrimaryButton(
                    text = "Save",
                    enabled = title.isNotBlank(),
                    onClick = {
                        onSave(
                            title,
                            storeName,
                            trackingUrl,
                            trackingNumber,
                            courierId,
                            stage,
                            destination,
                            orderedDate?.toString().orEmpty(),
                            expectedOverride?.toString().orEmpty(),
                            notes
                        )
                    },
                    modifier = Modifier.weight(1.22f)
                )
            }
        }
    }

    if (showExpectedPicker) {
        ParcelDatePickerDialog(
            initialDate = expectedOverride ?: parcel.carrierExpectedDate,
            onSelect = { expectedOverride = it },
            onDismiss = { showExpectedPicker = false }
        )
    }

    if (showOrderedPicker) {
        ParcelDatePickerDialog(
            initialDate = orderedDate,
            onSelect = { orderedDate = it },
            onDismiss = { showOrderedPicker = false }
        )
    }
}
