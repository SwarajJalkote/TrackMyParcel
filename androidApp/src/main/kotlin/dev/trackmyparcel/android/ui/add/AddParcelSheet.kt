package dev.trackmyparcel.android.ui.add

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.android.ui.PreviewFetchState
import dev.trackmyparcel.android.ui.components.BrowserSyncDialog
import dev.trackmyparcel.android.ui.components.CourierLogoBadge
import dev.trackmyparcel.android.ui.components.DatePickerTile
import dev.trackmyparcel.android.ui.components.DeliveryCompanySelector
import dev.trackmyparcel.android.ui.components.GlassCircleIconButton
import dev.trackmyparcel.android.ui.components.GradientPrimaryButton
import dev.trackmyparcel.android.ui.components.ParcelDatePickerDialog
import dev.trackmyparcel.android.ui.components.ScanScreenshotButton
import dev.trackmyparcel.android.ui.theme.AppPalette
import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.parser.CourierRule
import dev.trackmyparcel.core.parser.ParsedLink
import dev.trackmyparcel.core.provider.ProviderSnapshot
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddParcelSheet(
    initialInput: String = "",
    defaultDestination: String = "",
    courierRules: List<CourierRule> = emptyList(),
    parseInput: (String) -> ParsedLink,
    previewFetch: suspend (String) -> PreviewFetchState,
    parseBrowserPageText: (pageUrl: String, visibleText: String, fallbackUrl: String) -> ParsedLink,
    searchCities: (String) -> List<GeoPlace>,
    onDismiss: () -> Unit,
    onSubmit: (
        rawInput: String,
        title: String,
        destination: String,
        expectedDateIso: String,
        notes: String,
        orderedDateIso: String,
        overrideCourierId: CourierId?,
        overrideStoreName: String?,
        prefetchedParsed: ParsedLink?,
        prefetchedCapability: ProviderCapability?,
        prefetchedSnapshot: ProviderSnapshot?,
        browserStage: ShipmentStage?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current

    var rawInput by remember(initialInput) { mutableStateOf(initialInput) }
    var title by remember(initialInput) { mutableStateOf("") }
    var destination by remember(initialInput, defaultDestination) { mutableStateOf(defaultDestination) }
    var expectedDate by remember(initialInput) { mutableStateOf<LocalDate?>(null) }
    var orderedDate by remember(initialInput) { mutableStateOf<LocalDate?>(null) }
    var notes by remember(initialInput) { mutableStateOf("") }
    var showDetails by remember(initialInput) { mutableStateOf(false) }

    var showExpectedPicker by remember { mutableStateOf(false) }
    var showOrderedPicker by remember { mutableStateOf(false) }

    var manualCourierOverride by remember(initialInput) { mutableStateOf<CourierId?>(null) }
    var customCompanyName by remember(initialInput) { mutableStateOf("") }

    var previewState by remember(initialInput) { mutableStateOf<PreviewFetchState>(PreviewFetchState.Idle) }
    var browserUrlToOpen by remember { mutableStateOf<String?>(null) }
    var browserNote by remember(initialInput) { mutableStateOf<String?>(null) }
    var browserFoundData by remember(initialInput) { mutableStateOf(false) }
    var browserStage by remember(initialInput) { mutableStateOf<ShipmentStage?>(null) }
    var browserExtractedParsed by remember(initialInput) { mutableStateOf<ParsedLink?>(null) }
    var ocrNote by remember(initialInput) { mutableStateOf<String?>(null) }
    var ocrFoundData by remember(initialInput) { mutableStateOf(false) }
    var skipPreviewForInput by remember(initialInput) { mutableStateOf<String?>(null) }

    val localParsed = remember(rawInput) { parseInput(rawInput) }

    // Create Flow: automatically fetch live details right after pasting/sharing a link or tracking ID.
    LaunchedEffect(rawInput) {
        if (skipPreviewForInput != null && rawInput == skipPreviewForInput) {
            skipPreviewForInput = null
            return@LaunchedEffect
        }
        browserNote = null
        browserFoundData = false
        browserStage = null
        browserExtractedParsed = null
        ocrNote = null
        ocrFoundData = false
        if (rawInput.isBlank()) {
            previewState = PreviewFetchState.Idle
            return@LaunchedEffect
        }
        previewState = PreviewFetchState.Fetching
        delay(350L)
        val fetched = previewFetch(rawInput)
        previewState = fetched

        when (fetched) {
            is PreviewFetchState.Success -> {
                val snap = fetched.snapshot
                if (title.isBlank()) snap.storeName?.let { title = it }
                if (destination.isBlank()) snap.destination?.label?.let { destination = it }
                if (expectedDate == null) snap.carrierExpectedDate?.let { expectedDate = it }
                if (orderedDate == null) snap.orderedDate?.let { orderedDate = it }
                showDetails = true
            }
            is PreviewFetchState.NeedsManualOrBrowser -> {
                if (expectedDate == null && fetched.parsed.extractedExpectedDate != null) {
                    expectedDate = fetched.parsed.extractedExpectedDate
                }
                if (orderedDate == null && fetched.parsed.extractedOrderedDate != null) {
                    orderedDate = fetched.parsed.extractedOrderedDate
                }
                if (fetched.parsed.isClosedEcosystem || fetched.parsed.extractedExpectedDate != null) {
                    showDetails = true
                }
            }
            else -> Unit
        }
    }

    val effectiveParsed = when (val st = previewState) {
        is PreviewFetchState.Success -> st.parsed
        is PreviewFetchState.NeedsManualOrBrowser -> browserExtractedParsed ?: st.parsed
        else -> browserExtractedParsed ?: localParsed
    }
    val selectedCourierId = manualCourierOverride ?: effectiveParsed.courierId
    val successSnapshot = (previewState as? PreviewFetchState.Success)?.snapshot
    val successCapability = (previewState as? PreviewFetchState.Success)?.capability
    val needsBrowserState = previewState as? PreviewFetchState.NeedsManualOrBrowser
    val citySuggestions = remember(destination) {
        if (destination.length >= 2) searchCities(destination) else emptyList()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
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
                Text("Add parcel", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                GlassCircleIconButton(Icons.Rounded.Close, contentDescription = "Close", onClick = onDismiss, size = 36.dp)
            }

            // Glowing purple-outlined Tracking link input with inline Paste pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        width = 1.6.dp,
                        brush = Brush.horizontalGradient(listOf(AppPalette.BrandBlue, AppPalette.BrandViolet)),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                TextField(
                    value = rawInput,
                    onValueChange = { rawInput = it },
                    label = { Text("Tracking link or ID", color = MaterialTheme.colorScheme.primary) },
                    placeholder = { Text("https://example.com/track/...") },
                    singleLine = true,
                    trailingIcon = {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Brush.horizontalGradient(listOf(AppPalette.BrandBlue, AppPalette.BrandViolet)))
                                .clickable { clipboard.getText()?.text?.let { rawInput = it } }
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Text("Paste", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // On-device screenshot OCR (zero storage permissions, Photo Picker + ML Kit)
            ScanScreenshotButton(
                onTextExtracted = { text ->
                    val parsed = parseInput(text)
                    val detectedRef = parsed.canonicalUrl ?: parsed.suggestedTrackingUrl ?: parsed.trackingNumber
                    val detectedUseful = parsed.courierId != CourierId.GENERIC ||
                        parsed.trackingNumber != null ||
                        parsed.canonicalUrl != null ||
                        parsed.extractedExpectedDate != null ||
                        parsed.extractedOrderedDate != null ||
                        parsed.extractedStage != null

                    if (!detectedUseful) {
                        ocrFoundData = false
                        ocrNote = "Couldn't find order details in that photo — enter manually below."
                        showDetails = true
                        return@ScanScreenshotButton
                    }

                    browserExtractedParsed = parsed
                    if (parsed.courierId != CourierId.GENERIC && manualCourierOverride == null) {
                        manualCourierOverride = parsed.courierId
                    }
                    if (customCompanyName.isBlank() && parsed.extractedStoreName != null) {
                        customCompanyName = parsed.extractedStoreName!!
                    }
                    if (title.isBlank() && parsed.extractedStoreName != null) {
                        title = parsed.extractedStoreName!!
                    }
                    parsed.extractedExpectedDate?.let { if (expectedDate == null) expectedDate = it }
                    parsed.extractedOrderedDate?.let { if (orderedDate == null) orderedDate = it }
                    parsed.extractedStage?.let { browserStage = it }

                    if (rawInput.isBlank() && detectedRef != null) {
                        skipPreviewForInput = detectedRef
                        rawInput = detectedRef
                    }
                    ocrFoundData = true
                    browserFoundData = true
                    showDetails = true

                    val summary = listOfNotNull(
                        parsed.courierDisplayName.takeIf { parsed.courierId != CourierId.GENERIC },
                        parsed.trackingNumber?.let { "#$it" },
                        parsed.extractedStage?.displayLabel,
                        parsed.extractedExpectedDate?.let { "ETA ${Formatters.formatDateAbsolute(it)}" },
                        parsed.extractedOrderedDate?.let { "Ordered ${Formatters.formatDateAbsolute(it)}" }
                    ).joinToString(" · ")
                    ocrNote = if (summary.isNotEmpty()) {
                        "Read from screenshot: $summary"
                    } else {
                        "Screenshot scanned — review the fields below."
                    }
                },
                onError = { err ->
                    ocrFoundData = false
                    ocrNote = err
                }
            )

            AnimatedVisibility(
                visible = ocrNote != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (ocrFoundData) AppPalette.Emerald.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        )
                        .border(
                            1.dp,
                            if (ocrFoundData) AppPalette.Emerald.copy(alpha = 0.35f)
                            else Color.White.copy(alpha = 0.08f),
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
                        color = if (ocrFoundData) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Live Detection + Fetch status banner
            AnimatedVisibility(
                visible = rawInput.isNotBlank(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val subtitle = when (val st = previewState) {
                    PreviewFetchState.Fetching -> "Fetching live details..."
                    is PreviewFetchState.Success -> listOfNotNull(
                        st.snapshot.stage.displayLabel,
                        st.snapshot.carrierExpectedDate?.let { "ETA ${Formatters.formatDateAbsolute(it)}" },
                        st.snapshot.orderedDate?.let { "Ordered ${Formatters.formatDateAbsolute(it)}" }
                    ).joinToString(" · ").ifEmpty { st.parsed.canonicalUrl?.removePrefix("https://") ?: "Details fetched" }
                    else -> effectiveParsed.canonicalUrl?.removePrefix("https://")
                        ?: effectiveParsed.trackingNumber
                        ?: "Ready to track"
                }
                val badgeCourierName = if (manualCourierOverride == CourierId.GENERIC && customCompanyName.isNotBlank()) {
                    customCompanyName
                } else {
                    courierRules.firstOrNull { it.id == selectedCourierId.value }?.displayName
                        ?: effectiveParsed.courierDisplayName
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF392B6B), Color(0xFF21203E))))
                        .border(1.dp, Color(0xFF4C3E82), RoundedCornerShape(20.dp))
                        .padding(14.dp)
                ) {
                    CourierLogoBadge(
                        courierId = selectedCourierId,
                        canonicalUrl = effectiveParsed.canonicalUrl,
                        fallbackIcon = Icons.Rounded.Inventory2,
                        size = 44.dp,
                        cornerRadius = 14.dp,
                        fallbackContainerColor = Color.White,
                        fallbackTint = AppPalette.BrandBlue
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detected: $badgeCourierName",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    when (previewState) {
                        PreviewFetchState.Fetching -> {
                            CircularProgressIndicator(
                                color = Color(0xFFAEB8FF),
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        is PreviewFetchState.Success -> {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AppPalette.Emerald, modifier = Modifier.size(24.dp))
                        }
                        else -> {
                            Icon(
                                imageVector = if (browserFoundData) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                                contentDescription = null,
                                tint = if (browserFoundData) AppPalette.Emerald else Color(0xFF93C5FD),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            // Show reason + opt-in "Fetch via browser" button whenever auto-fetch fails or site requires login
            AnimatedVisibility(
                visible = rawInput.isNotBlank() && needsBrowserState != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val info = needsBrowserState ?: return@AnimatedVisibility
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = browserNote ?: "${info.reason} Use browser sync to sign in locally and populate fields, or fill them manually below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (info.browserUrl != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFF6C7CFF).copy(alpha = 0.2f))
                                .border(1.dp, Color(0xFF93C5FD).copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                                .clickable { browserUrlToOpen = info.browserUrl }
                        ) {
                            Icon(Icons.Rounded.TravelExplore, contentDescription = null, tint = Color(0xFFBFDBFE), modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Fetch via browser",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Borderless filled Name (optional) input
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("Product / parcel name (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = AppPalette.BrandViolet
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Expandable details (company selector, date pickers, destination, notes)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showDetails = !showDetails }
                    .padding(vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = AppPalette.BrandBlue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (showDetails) "Hide details" else "Add company, destination & dates",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(
                visible = showDetails,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (courierRules.isNotEmpty()) {
                        DeliveryCompanySelector(
                            courierRules = courierRules,
                            selectedCourierId = selectedCourierId,
                            customCompanyName = customCompanyName,
                            onSelectCourier = { cid, _ ->
                                manualCourierOverride = cid
                            },
                            onCustomCompanyNameChange = { customCompanyName = it }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        DatePickerTile(
                            label = "Expected date",
                            valueText = expectedDate?.let { Formatters.formatDateAbsolute(it) } ?: "Set date",
                            hasValue = expectedDate != null,
                            onClick = { showExpectedPicker = true },
                            onClear = { expectedDate = null },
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
                        value = destination,
                        onValueChange = { destination = it },
                        label = { Text("Destination city") },
                        placeholder = { Text("e.g., Pune, IN") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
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
                        shape = RoundedCornerShape(16.dp),
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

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
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onDismiss)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
                GradientPrimaryButton(
                    text = "Track",
                    enabled = rawInput.isNotBlank() && previewState !is PreviewFetchState.Fetching,
                    onClick = {
                        val overrideStore = if (manualCourierOverride == CourierId.GENERIC && customCompanyName.isNotBlank()) {
                            customCompanyName.trim()
                        } else {
                            null
                        }
                        onSubmit(
                            rawInput,
                            title,
                            destination,
                            expectedDate?.toString().orEmpty(),
                            notes,
                            orderedDate?.toString().orEmpty(),
                            manualCourierOverride,
                            overrideStore,
                            effectiveParsed,
                            successCapability,
                            successSnapshot,
                            browserStage
                        )
                    },
                    modifier = Modifier.weight(1.22f)
                )
            }
        }
    }

    if (showExpectedPicker) {
        ParcelDatePickerDialog(
            initialDate = expectedDate,
            onSelect = { expectedDate = it },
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

    browserUrlToOpen?.let { url ->
        BrowserSyncDialog(
            initialUrl = url,
            onDismiss = { browserUrlToOpen = null },
            onReadPageText = { pageUrl, visibleText ->
                browserUrlToOpen = null
                val extracted = parseBrowserPageText(pageUrl, visibleText, url)
                browserExtractedParsed = extracted
                extracted.extractedExpectedDate?.let { expectedDate = it }
                extracted.extractedOrderedDate?.let { orderedDate = it }
                extracted.extractedStage?.let { browserStage = it }
                if (extracted.extractedExpectedDate != null || extracted.extractedOrderedDate != null || extracted.extractedStage != null) {
                    browserFoundData = true
                    showDetails = true
                    val summary = listOfNotNull(
                        extracted.extractedStage?.displayLabel,
                        extracted.extractedExpectedDate?.let { "ETA ${Formatters.formatDateAbsolute(it)}" },
                        extracted.extractedOrderedDate?.let { "Ordered ${Formatters.formatDateAbsolute(it)}" }
                    ).joinToString(" · ")
                    browserNote = "Read from page: $summary"
                } else {
                    browserFoundData = false
                    browserNote = "No delivery date or status found on that page — open the order details page and try again, or enter manually."
                }
            }
        )
    }
}
