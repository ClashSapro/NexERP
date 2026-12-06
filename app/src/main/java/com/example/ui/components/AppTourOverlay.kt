package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.NexErpRoutes
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoContainerLight
import com.example.ui.theme.IndigoExecutive
import kotlin.math.max

data class LiveTourStep(
    val targetId: String,
    val fallbackTargetId: String? = null,
    val route: String,
    val moduleBadge: String,
    val title: String,
    val description: String,
    val icon: ImageVector
)

val NEXERP_LIVE_TOUR_STEPS = listOf(
    LiveTourStep(
        targetId = TourTargets.DASHBOARD_BANNER,
        route = NexErpRoutes.DASHBOARD,
        moduleBadge = "1. Dashboard",
        title = "Live Cash Flow Command Center",
        description = "This live banner tracks your Net Cash Profit (Sales Collected minus Purchase Payments and Expenses) along with your active operator role.",
        icon = Icons.Outlined.Dashboard
    ),
    LiveTourStep(
        targetId = TourTargets.DASHBOARD_NEW_SALE,
        route = NexErpRoutes.DASHBOARD,
        moduleBadge = "2. Quick POS Billing",
        title = "Start a Sale in One Tap",
        description = "Tap 'New POS Sale' anytime right from the Dashboard to open customer billing immediately and update stock in real time.",
        icon = Icons.Outlined.AddShoppingCart
    ),
    LiveTourStep(
        targetId = TourTargets.DASHBOARD_STOREFRONT,
        route = NexErpRoutes.DASHBOARD,
        moduleBadge = "3. Website & App Sync",
        title = "Connect Your Storefront or App",
        description = "Link your company website or e-commerce app here so every online purchase automatically creates an invoice and deducts inventory.",
        icon = Icons.Outlined.Storefront
    ),
    LiveTourStep(
        targetId = TourTargets.SALES_NEW_FAB,
        fallbackTargetId = TourTargets.NAV_SALES,
        route = NexErpRoutes.SALES,
        moduleBadge = "4. Sales & PDF Invoices",
        title = "Create Invoices & Split Payments",
        description = "Tap '+ New Sale' to bill customers with Cash, Card, UPI, or Credit. Open any invoice to collect pending balances or share and print PDFs.",
        icon = Icons.Outlined.ReceiptLong
    ),
    LiveTourStep(
        targetId = TourTargets.INVENTORY_METRICS,
        fallbackTargetId = TourTargets.NAV_INVENTORY,
        route = NexErpRoutes.INVENTORY,
        moduleBadge = "5. Inventory Control",
        title = "Stock Valuation, Alerts & CSV Export",
        description = "Monitor live stock units and cost valuation here. Low-stock items trigger automatic alerts, and you can save or share CSV sheets below.",
        icon = Icons.Outlined.Inventory2
    ),
    LiveTourStep(
        targetId = TourTargets.PURCHASES_NEW_FAB,
        fallbackTargetId = TourTargets.PURCHASES_SEARCH,
        route = NexErpRoutes.PURCHASES,
        moduleBadge = "6. Purchases & Vendors",
        title = "Restock Inventory via Purchase Orders",
        description = "Create supplier Purchase Orders here. Marking a shipment received atomically increments your product stock and updates supplier balances.",
        icon = Icons.Outlined.LocalShipping
    ),
    LiveTourStep(
        targetId = TourTargets.MORE_MODULES_LIST,
        fallbackTargetId = TourTargets.NAV_MORE,
        route = NexErpRoutes.MORE,
        moduleBadge = "7. More Modules",
        title = "Catalog, Directory, Expenses & RBAC",
        description = "Access Products & Categories, Customers, Suppliers, Team Roles (Admin / Manager / Sales Associate), Business Expenses, and Financial Reports.",
        icon = Icons.Outlined.GridView
    ),
    LiveTourStep(
        targetId = TourTargets.SETTINGS_HELP_CARD,
        route = NexErpRoutes.SETTINGS,
        moduleBadge = "8. Help & Verification",
        title = "Feature Help, Advice & Tour Anytime",
        description = "Forgot how any screen works? Come to Settings to search the Feature Help Guide, view New Company Advice, update Verification, or replay this tour.",
        icon = Icons.Outlined.HelpOutline
    )
)

object TourTargets {
    const val DASHBOARD_BANNER = "dashboard_banner"
    const val DASHBOARD_NEW_SALE = "dashboard_new_sale"
    const val DASHBOARD_STOREFRONT = "dashboard_storefront"
    const val SALES_NEW_FAB = "sales_new_fab"
    const val INVENTORY_METRICS = "inventory_metrics"
    const val PURCHASES_NEW_FAB = "purchases_new_fab"
    const val PURCHASES_SEARCH = "purchases_search"
    const val MORE_MODULES_LIST = "more_modules_list"
    const val SETTINGS_HELP_CARD = "settings_help_card"
    const val NAV_SALES = "nav_sales"
    const val NAV_INVENTORY = "nav_inventory"
    const val NAV_MORE = "nav_more"
}

@Stable
class TourController {
    var isActive by mutableStateOf(false)
        private set
    var isFirstLogin by mutableStateOf(false)
        private set
    var currentStepIndex by mutableIntStateOf(0)
        private set
    val targets = mutableStateMapOf<String, Rect>()

    val steps: List<LiveTourStep> = NEXERP_LIVE_TOUR_STEPS

    val currentStep: LiveTourStep
        get() = steps[currentStepIndex.coerceIn(0, steps.lastIndex)]

    fun start(firstLogin: Boolean) {
        isFirstLogin = firstLogin
        currentStepIndex = 0
        isActive = true
    }

    fun next(onCompleted: () -> Unit) {
        if (currentStepIndex < steps.lastIndex) {
            currentStepIndex++
        } else {
            finish(onCompleted)
        }
    }

    fun previous() {
        if (currentStepIndex > 0) {
            currentStepIndex--
        }
    }

    fun finish(onCompleted: () -> Unit) {
        isActive = false
        onCompleted()
    }

    fun registerTarget(id: String, boundsInRoot: Rect) {
        if (boundsInRoot.width > 0f && boundsInRoot.height > 0f) {
            targets[id] = boundsInRoot
        }
    }

    fun unregisterTarget(id: String) {
        targets.remove(id)
    }

    fun resolveTargetRect(step: LiveTourStep): Rect? {
        return targets[step.targetId] ?: step.fallbackTargetId?.let { targets[it] }
    }
}

val LocalTourController = compositionLocalOf<TourController?> { null }

@Composable
fun rememberTourController(): TourController = remember { TourController() }

fun Modifier.tourTarget(id: String): Modifier = composed {
    val controller = LocalTourController.current
    if (controller == null) {
        this
    } else {
        DisposableEffect(controller, id) {
            onDispose { controller.unregisterTarget(id) }
        }
        this.onGloballyPositioned { coords ->
            if (coords.isAttached) {
                controller.registerTarget(id, coords.boundsInRoot())
            }
        }
    }
}

@Composable
fun LiveAppTourOverlay(
    controller: TourController,
    rootOrigin: Offset,
    businessName: String,
    onFinish: () -> Unit
) {
    AnimatedVisibility(
        visible = controller.isActive,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180))
    ) {
        val step = controller.currentStep
        val total = controller.steps.size
        val stepIndex = controller.currentStepIndex
        val rawWindowRect = controller.resolveTargetRect(step)
        val density = LocalDensity.current
        val padPx = with(density) { 8.dp.toPx() }
        val radiusPx = with(density) { 16.dp.toPx() }

        val localTargetRect = rawWindowRect?.let { rect ->
            Rect(
                left = max(0f, rect.left - rootOrigin.x - padPx),
                top = max(0f, rect.top - rootOrigin.y - padPx),
                right = rect.right - rootOrigin.x + padPx,
                bottom = rect.bottom - rootOrigin.y + padPx
            )
        }

        val animatedRect = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
        var hasSnapped by remember { mutableStateOf(false) }

        LaunchedEffect(localTargetRect, controller.isActive) {
            if (!controller.isActive) {
                hasSnapped = false
                return@LaunchedEffect
            }
            if (localTargetRect != null) {
                if (!hasSnapped) {
                    animatedRect.snapTo(localTargetRect)
                    hasSnapped = true
                } else {
                    animatedRect.animateTo(
                        targetValue = localTargetRect,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }
        }

        val pulseTransition = rememberInfiniteTransition(label = "spotlight_pulse")
        val pulseExpand by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = with(density) { 6.dp.toPx() },
            animationSpec = infiniteRepeatable(
                animation = tween(950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_expand"
        )
        val pulseAlpha by pulseTransition.animateFloat(
            initialValue = 0.95f,
            targetValue = 0.4f,
            animationSpec = infiniteRepeatable(
                animation = tween(950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_alpha"
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { /* Consume background touches while tour is active */ }
                }
                .testTag("live_tour_overlay")
        ) {
            val maxHeightPx = with(density) { maxHeight.toPx() }
            val activeSpotlight = if (hasSnapped && localTargetRect != null) animatedRect.value else null

            // Dimmed overlay with transparent spotlight hole + glowing border
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            ) {
                drawRect(color = Color.Black.copy(alpha = 0.72f))

                activeSpotlight?.let { hole ->
                    val w = (hole.right - hole.left).coerceAtLeast(1f)
                    val h = (hole.bottom - hole.top).coerceAtLeast(1f)
                    drawRoundRect(
                        color = Color.Transparent,
                        topLeft = Offset(hole.left, hole.top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        blendMode = BlendMode.Clear
                    )

                    // Crisp inner border
                    drawRoundRect(
                        color = EmeraldSuccess,
                        topLeft = Offset(hole.left, hole.top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        style = Stroke(width = 3.dp.toPx())
                    )

                    // Animated outer pulse ring
                    drawRoundRect(
                        color = EmeraldSuccess.copy(alpha = pulseAlpha),
                        topLeft = Offset(hole.left - pulseExpand, hole.top - pulseExpand),
                        size = Size(w + pulseExpand * 2f, h + pulseExpand * 2f),
                        cornerRadius = CornerRadius(radiusPx + pulseExpand, radiusPx + pulseExpand),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            // Place the floating coach-mark card opposite the spotlight so the real target is never obscured
            val placeCardAtTop = activeSpotlight != null && activeSpotlight.center.y >= maxHeightPx * 0.48f
            val cardAlignment = when {
                activeSpotlight == null -> Alignment.Center
                placeCardAtTop -> Alignment.TopCenter
                else -> Alignment.BottomCenter
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                contentAlignment = cardAlignment
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, IndigoExecutive.copy(alpha = 0.25f)),
                    tonalElevation = 8.dp,
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .testTag("live_tour_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(IndigoContainerLight),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = step.icon,
                                        contentDescription = null,
                                        tint = IndigoExecutive,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = step.moduleBadge,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = IndigoExecutive
                                    )
                                    if (controller.isFirstLogin && stepIndex == 0 && businessName.isNotBlank()) {
                                        Text(
                                            text = "Welcome to $businessName",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            StatusPill(
                                text = "${stepIndex + 1} / $total",
                                tone = BadgeTone.INFO
                            )
                            IconButton(
                                onClick = { controller.finish(onFinish) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("close_tour_icon_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Skip Tour",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { (stepIndex + 1).toFloat() / total },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = EmeraldSuccess,
                            trackColor = IndigoContainerLight
                        )

                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = step.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (stepIndex > 0) {
                                OutlinedButton(
                                    onClick = { controller.previous() },
                                    modifier = Modifier.testTag("tour_prev_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Back")
                                }
                            } else {
                                TextButton(
                                    onClick = { controller.finish(onFinish) },
                                    modifier = Modifier.testTag("skip_walkthrough_button")
                                ) {
                                    Text("Skip Tour")
                                }
                            }

                            if (stepIndex < total - 1) {
                                Button(
                                    onClick = { controller.next(onFinish) },
                                    modifier = Modifier.testTag("walkthrough_next_button")
                                ) {
                                    Text("Next")
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                Button(
                                    onClick = { controller.finish(onFinish) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                    modifier = Modifier.testTag("finish_walkthrough_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Got It!")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
