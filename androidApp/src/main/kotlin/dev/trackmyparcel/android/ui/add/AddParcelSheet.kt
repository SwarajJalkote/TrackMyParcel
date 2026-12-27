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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.AssistChip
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
import dev.trackmyparcel.android.ui.components.CourierLogoBadge
import dev.trackmyparcel.android.ui.components.GlassCircleIconButton
import dev.trackmyparcel.android.ui.components.GradientPrimaryButton
import dev.trackmyparcel.android.ui.theme.AppPalette
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.parser.ParsedLink

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddParcelSheet(
    initialInput: String = "",
    defaultDestination: String = "",
    parseInput: (String) -> ParsedLink,
    resolveInput: suspend (String) -> ParsedLink = { parseInput(it) },
    searchCities: (String) -> List<GeoPlace>,
    onDismiss: () -> Unit,
    onSubmit: (
        rawInput: String,
        title: String,
        destination: String,
        expectedDateIso: String,
        notes: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current

    var rawInput by remember(initialInput) { mutableStateOf(initialInput) }
    var title by remember(initialInput) { mutableStateOf("") }
    var destination by remember(initialInput, defaultDestination) { mutableStateOf(defaultDestination) }
    var expectedDate by remember(initialInput) { mutableStateOf("") }
    var notes by remember(initialInput) { mutableStateOf("") }
    var showDetails by remember(initialInput) { mutableStateOf(false) }

    val localParsed = remember(rawInput) { parseInput(rawInput) }
    var resolvedParsed by remember(rawInput) { mutableStateOf<ParsedLink?>(null) }
    LaunchedEffect(rawInput) {
        resolvedParsed = null
        if (localParsed.canonicalUrl != null &&
            (localParsed.courierId == dev.trackmyparcel.core.model.CourierId.GENERIC ||
                localParsed.canonicalUrl!!.contains("/f/a/", ignoreCase = true) ||
                localParsed.canonicalUrl!!.contains("/ls/click", ignoreCase = true) ||
                localParsed.canonicalUrl!!.contains("amzn.in", ignoreCase = true) ||
                localParsed.canonicalUrl!!.contains("amzn.to", ignoreCase = true) ||
                localParsed.canonicalUrl!!.contains("fkrt.", ignoreCase = true))
        ) {
            kotlinx.coroutines.delay(250L)
            val remote = resolveInput(rawInput)
            if (remote.canonicalUrl != localParsed.canonicalUrl || remote.courierId != localParsed.courierId) {
                resolvedParsed = remote
            }
        }
    }
    val parsed = resolvedParsed ?: localParsed
    val citySuggestions = remember(destination) {
        if (destination.length >= 2) searchCities(destination) else emptyList()
    }

    LaunchedEffect(parsed.extractedExpectedDate, parsed.isClosedEcosystem) {
        if (expectedDate.isBlank() && parsed.extractedExpectedDate != null) {
            expectedDate = parsed.extractedExpectedDate.toString()
        }
        if (parsed.isClosedEcosystem || parsed.extractedExpectedDate != null) {
            showDetails = true
        }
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Title + circular X button matching mockup 2
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Add parcel",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                GlassCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    size = 36.dp
                )
            }

            // Glowing purple-outlined Tracking link input with inline Paste pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        width = 1.6.dp,
                        brush = Brush.horizontalGradient(
                            listOf(AppPalette.BrandBlue, AppPalette.BrandViolet)
                        ),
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
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(AppPalette.BrandBlue, AppPalette.BrandViolet)
                                    )
                                )
                                .clickable {
                                    clipboard.getText()?.text?.let { rawInput = it }
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = "Paste",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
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

            // Gradient Detected Banner with white squircle icon & emerald checkmark
            AnimatedVisibility(
                visible = rawInput.isNotBlank(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF392B6B), Color(0xFF21203E))
                            )
                        )
                        .border(1.dp, Color(0xFF4C3E82), RoundedCornerShape(20.dp))
                        .padding(14.dp)
                ) {
                    CourierLogoBadge(
                        courierId = parsed.courierId,
                        canonicalUrl = parsed.canonicalUrl,
                        fallbackIcon = Icons.Rounded.Inventory2,
                        size = 44.dp,
                        cornerRadius = 14.dp,
                        fallbackContainerColor = Color.White,
                        fallbackTint = AppPalette.BrandBlue
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detected: ${parsed.courierDisplayName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = parsed.canonicalUrl?.removePrefix("https://")
                                ?: parsed.trackingNumber
                                ?: "Ready to track",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (parsed.isClosedEcosystem) Icons.Rounded.Info else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (parsed.isClosedEcosystem) Color(0xFF93C5FD) else AppPalette.Emerald,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = rawInput.isNotBlank() && parsed.isClosedEcosystem,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Text(
                    text = "${parsed.courierDisplayName} tracks deliveries in their own app/API. We'll save your link, order ID, and expected date locally — you can also paste a courier AWB later.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }

            // Borderless filled Name (optional) input
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("Name (optional)") },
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

            // Expandable destination & ETA link
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showDetails = !showDetails }
                    .padding(vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = AppPalette.BrandBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (showDetails) "Hide destination & expected date" else "Add destination & expected date",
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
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
                        value = expectedDate,
                        onValueChange = { expectedDate = it },
                        label = { Text("Expected date override (YYYY-MM-DD)") },
                        placeholder = { Text("2026-12-30") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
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

            Spacer(Modifier.height(6.dp))

            // Bottom row: Cancel pill + glowing gradient Track button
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
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                GradientPrimaryButton(
                    text = "Track",
                    enabled = rawInput.isNotBlank(),
                    onClick = { onSubmit(rawInput, title, destination, expectedDate, notes) },
                    modifier = Modifier.weight(1.22f)
                )
            }
        }
    }
}
