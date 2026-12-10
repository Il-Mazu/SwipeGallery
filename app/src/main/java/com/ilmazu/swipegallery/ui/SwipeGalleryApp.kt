package com.ilmazu.swipegallery.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.ilmazu.swipegallery.model.PhotoItem
import com.ilmazu.swipegallery.model.contentUri
import com.ilmazu.swipegallery.model.formatFileSize
import com.ilmazu.swipegallery.state.SwipeAction
import com.ilmazu.swipegallery.state.resolveSwipeGesture
import com.ilmazu.swipegallery.update.ReleaseInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

private val BgColor = Color(0xFF0D0D0F)
private val CardBgColor = Color(0xFF18181C)
private val SurfaceRaised = Color(0xFF232329)
private val TextPrimary = Color(0xFFF5F5F7)
private val TextSecondary = Color(0xFFA0A0AB)
private val TrashRed = Color(0xFFFF453A)
private val KeepGreen = Color(0xFF30D158)

private val AppColorScheme = darkColorScheme(
    primary = TextPrimary,
    onPrimary = BgColor,
    background = BgColor,
    onBackground = TextPrimary,
    surface = CardBgColor,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceRaised,
    onSurfaceVariant = TextSecondary,
    error = TrashRed,
)

@Composable
fun SwipeGalleryApp(
    uiState: SwipeUiState,
    onRequestPermission: () -> Unit,
    onReloadGallery: () -> Unit,
    onSwipe: (SwipeAction) -> Unit,
    onUndo: () -> Unit,
    onSelectBucket: (String?) -> Unit,
    onOpenTrash: (Boolean) -> Unit,
    onRestoreFromTrash: (Long) -> Unit,
    onRestoreAllFromTrash: () -> Unit,
    onCommitTrash: () -> Unit,
    onResetKept: () -> Unit,
    onOpenFullscreen: (PhotoItem?) -> Unit,
    onOpenInGallery: (PhotoItem) -> Unit,
    onCheckForUpdates: () -> Unit,
    onStartUpdateDownload: () -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onConsumeSnackbar: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onConsumeSnackbar()
    }

    MaterialTheme(colorScheme = AppColorScheme) {
        Scaffold(
            containerColor = BgColor,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when {
                    !uiState.hasPermission -> PermissionScreen(onRequestPermission = onRequestPermission)
                    uiState.showTrashScreen -> {
                        BackHandler { onOpenTrash(false) }
                        TrashReviewScreen(
                            trashedPhotos = uiState.deck.trashedPhotos,
                            trashedSizeBytes = uiState.deck.trashedSizeBytes,
                            onBack = { onOpenTrash(false) },
                            onRestoreOne = onRestoreFromTrash,
                            onRestoreAll = onRestoreAllFromTrash,
                            onCommitTrash = onCommitTrash,
                            onOpenFullscreen = onOpenFullscreen,
                        )
                    }
                    else -> DeckScreen(
                        uiState = uiState,
                        onRequestPermission = onRequestPermission,
                        onReloadGallery = onReloadGallery,
                        onSwipe = onSwipe,
                        onUndo = onUndo,
                        onSelectBucket = onSelectBucket,
                        onOpenTrash = { onOpenTrash(true) },
                        onResetKept = onResetKept,
                        onOpenFullscreen = onOpenFullscreen,
                        onOpenInGallery = onOpenInGallery,
                        onCheckForUpdates = onCheckForUpdates,
                    )
                }

                uiState.fullscreenPhoto?.let { photo ->
                    FullscreenPhotoDialog(
                        photo = photo,
                        onOpenInGallery = { onOpenInGallery(photo) },
                        onDismiss = { onOpenFullscreen(null) },
                    )
                }

                uiState.availableUpdate?.let { release ->
                    UpdateAvailableDialog(
                        release = release,
                        downloadProgress = uiState.updateDownloadProgress,
                        isDownloaded = uiState.downloadedApkPath != null,
                        onConfirm = onStartUpdateDownload,
                        onDismiss = onDismissUpdateDialog,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionScreen(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.PhotoLibrary,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(64.dp),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Accesso alla galleria",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "SwipeGallery legge solo le foto in locale per mostrartele una alla volta. Nessun dato esce dal telefono.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgColor),
        ) {
            Text(
                text = "Consenti accesso alle foto",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun DeckScreen(
    uiState: SwipeUiState,
    onRequestPermission: () -> Unit,
    onReloadGallery: () -> Unit,
    onSwipe: (SwipeAction) -> Unit,
    onUndo: () -> Unit,
    onSelectBucket: (String?) -> Unit,
    onOpenTrash: () -> Unit,
    onResetKept: () -> Unit,
    onOpenFullscreen: (PhotoItem) -> Unit,
    onOpenInGallery: (PhotoItem) -> Unit,
    onCheckForUpdates: () -> Unit,
) {
    val context = LocalContext.current
    val deck = uiState.deck
    val buttonSwipeFlow = remember { MutableSharedFlow<SwipeAction>(extraBufferCapacity = 1) }

    LaunchedEffect(deck.currentPhoto?.id) {
        preloadNextPhotos(context, deck.remainingPhotos.drop(1).take(3))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        TopDeckBar(
            selectedBucket = deck.selectedBucket,
            buckets = deck.buckets,
            totalAll = deck.allPhotos.size,
            reviewedCount = deck.reviewedCountInScope,
            totalInScope = deck.totalCountInScope,
            trashedCount = deck.trashedIds.size,
            currentPhoto = deck.currentPhoto,
            onSelectBucket = onSelectBucket,
            onOpenTrash = onOpenTrash,
            onOpenInGallery = onOpenInGallery,
            onResetKept = onResetKept,
            onReloadGallery = onReloadGallery,
            onCheckForUpdates = onCheckForUpdates,
        )

        if (uiState.isPartialAccess) {
            Surface(
                color = SurfaceRaised,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Accesso parziale: vedi solo le foto selezionate.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRequestPermission) {
                        Text("Tutte", color = TextPrimary)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                uiState.isLoading -> CircularProgressIndicator(color = TextPrimary)
                deck.currentPhoto == null -> EmptyDeckState(
                    hasAnyPhotos = deck.allPhotos.isNotEmpty(),
                    selectedBucket = deck.selectedBucket,
                    trashedCount = deck.trashedIds.size,
                    onOpenTrash = onOpenTrash,
                    onShowAllBuckets = { onSelectBucket(null) },
                    onResetKept = onResetKept,
                    onReloadGallery = onReloadGallery,
                )
                else -> {
                    val current = deck.currentPhoto!!
                    val next = deck.nextPhoto
                    var dragProgress by remember(current.id) { mutableFloatStateOf(0f) }

                    if (next != null) {
                        val scale = 0.94f + 0.06f * dragProgress
                        val alpha = 0.65f + 0.35f * dragProgress
                        PhotoCardSurface(
                            photo = next,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 8.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    this.alpha = alpha
                                },
                        )
                    }

                    key(current.id) {
                        SwipeablePhotoCard(
                            photo = current,
                            externalSwipeFlow = buttonSwipeFlow,
                            onDragProgress = { dragProgress = it },
                            onSwiped = onSwipe,
                            onTap = { onOpenFullscreen(current) },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }

        BottomActionRow(
            canSwipe = deck.currentPhoto != null && !uiState.isLoading,
            canUndo = deck.history.isNotEmpty() && !uiState.isLoading,
            onTrashClick = { buttonSwipeFlow.tryEmit(SwipeAction.TRASH) },
            onUndoClick = onUndo,
            onKeepClick = { buttonSwipeFlow.tryEmit(SwipeAction.KEEP) },
        )
    }
}

@Composable
private fun TopDeckBar(
    selectedBucket: String?,
    buckets: List<Pair<String, Int>>,
    totalAll: Int,
    reviewedCount: Int,
    totalInScope: Int,
    trashedCount: Int,
    currentPhoto: PhotoItem?,
    onSelectBucket: (String?) -> Unit,
    onOpenTrash: () -> Unit,
    onOpenInGallery: (PhotoItem) -> Unit,
    onResetKept: () -> Unit,
    onReloadGallery: () -> Unit,
    onCheckForUpdates: () -> Unit,
) {
    var showBucketMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Surface(
                color = SurfaceRaised,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.clickable { showBucketMenu = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = "Filtra album",
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = selectedBucket ?: "Tutte",
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            DropdownMenu(
                expanded = showBucketMenu,
                onDismissRequest = { showBucketMenu = false },
                containerColor = SurfaceRaised,
            ) {
                DropdownMenuItem(
                    text = { Text("Tutte ($totalAll)", color = TextPrimary) },
                    onClick = {
                        showBucketMenu = false
                        onSelectBucket(null)
                    },
                )
                buckets.forEach { (name, count) ->
                    DropdownMenuItem(
                        text = { Text("$name ($count)", color = TextPrimary) },
                        onClick = {
                            showBucketMenu = false
                            onSelectBucket(name)
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Text(
            text = "$reviewedCount / $totalInScope",
            color = TextSecondary,
            style = MaterialTheme.typography.labelLarge,
        )

        Spacer(modifier = Modifier.weight(1f))

        Surface(
            color = if (trashedCount > 0) TrashRed.copy(alpha = 0.2f) else SurfaceRaised,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .border(
                    width = 1.dp,
                    color = if (trashedCount > 0) TrashRed.copy(alpha = 0.6f) else Color.Transparent,
                    shape = RoundedCornerShape(20.dp),
                )
                .clickable(onClick = onOpenTrash),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Apri cestino",
                    tint = if (trashedCount > 0) TrashRed else TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = trashedCount.toString(),
                    color = if (trashedCount > 0) TrashRed else TextSecondary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Box {
            IconButton(onClick = { showMoreMenu = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Opzioni",
                    tint = TextSecondary,
                )
            }
            DropdownMenu(
                expanded = showMoreMenu,
                onDismissRequest = { showMoreMenu = false },
                containerColor = SurfaceRaised,
            ) {
                if (currentPhoto != null) {
                    DropdownMenuItem(
                        text = { Text("Apri in Galleria", color = TextPrimary) },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = TextPrimary)
                        },
                        onClick = {
                            showMoreMenu = false
                            onOpenInGallery(currentPhoto)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Ricarica galleria", color = TextPrimary) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = TextPrimary)
                    },
                    onClick = {
                        showMoreMenu = false
                        onReloadGallery()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Ricomincia da capo", color = TextPrimary) },
                    onClick = {
                        showMoreMenu = false
                        onResetKept()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Controlla aggiornamenti", color = TextPrimary) },
                    leadingIcon = {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = TextPrimary)
                    },
                    onClick = {
                        showMoreMenu = false
                        onCheckForUpdates()
                    },
                )
            }
        }
    }
}

@Composable
private fun SwipeablePhotoCard(
    photo: PhotoItem,
    externalSwipeFlow: MutableSharedFlow<SwipeAction>,
    onDragProgress: (Float) -> Unit,
    onSwiped: (SwipeAction) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var isAnimatingOut by remember { mutableStateOf(false) }
    var snapBackJob by remember { mutableStateOf<Job?>(null) }

    BoxWithConstraints(modifier = modifier) {
        val cardWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val distanceThresholdPx = minOf(with(density) { 68.dp.toPx() }, cardWidthPx * 0.18f)
        val flingVelocityPx = with(density) { 420.dp.toPx() }
        val minFlingDistancePx = with(density) { 20.dp.toPx() }
        val exitDistancePx = cardWidthPx * 1.45f

        suspend fun animateOut(action: SwipeAction) {
            if (isAnimatingOut) return
            isAnimatingOut = true
            snapBackJob?.cancel()
            snapBackJob = null
            onDragProgress(1f)
            val targetX = if (action == SwipeAction.KEEP) exitDistancePx else -exitDistancePx
            try {
                animate(
                    initialValue = offsetX,
                    targetValue = targetX,
                    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                ) { value, _ ->
                    offsetX = value
                }
            } catch (e: CancellationException) {
                isAnimatingOut = false
                throw e
            }
            onSwiped(action)
        }

        fun launchSnapBack() {
            snapBackJob?.cancel()
            snapBackJob = scope.launch {
                val startX = offsetX
                val startY = offsetY
                launch {
                    animate(
                        initialValue = startX,
                        targetValue = 0f,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    ) { value, _ ->
                        offsetX = value
                        onDragProgress((abs(value) / distanceThresholdPx).coerceIn(0f, 1f))
                    }
                }
                launch {
                    animate(
                        initialValue = startY,
                        targetValue = 0f,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    ) { value, _ ->
                        offsetY = value
                    }
                }
            }
        }

        LaunchedEffect(externalSwipeFlow) {
            externalSwipeFlow.collect { action ->
                animateOut(action)
            }
        }

        val stampAlpha = ((abs(offsetX) - 12f) / (distanceThresholdPx * 0.65f)).coerceIn(0f, 1f)
        val isRight = offsetX > 0f

        PhotoCardSurface(
            photo = photo,
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .graphicsLayer {
                    rotationZ = (offsetX / cardWidthPx) * 14f
                }
                .pointerInput(photo.id) {
                    val velocityTracker = VelocityTracker()
                    detectDragGestures(
                        onDragStart = {
                            if (isAnimatingOut) return@detectDragGestures
                            snapBackJob?.cancel()
                            snapBackJob = null
                            velocityTracker.resetTracking()
                        },
                        onDragEnd = {
                            if (isAnimatingOut) return@detectDragGestures
                            val velocityX = velocityTracker.calculateVelocity().x
                            val decision = resolveSwipeGesture(
                                offsetX = offsetX,
                                velocityX = velocityX,
                                distanceThresholdPx = distanceThresholdPx,
                                flingVelocityPx = flingVelocityPx,
                                minFlingDistancePx = minFlingDistancePx,
                            )
                            if (decision != null) {
                                scope.launch { animateOut(decision) }
                            } else {
                                launchSnapBack()
                            }
                        },
                        onDragCancel = {
                            if (isAnimatingOut) return@detectDragGestures
                            launchSnapBack()
                        },
                        onDrag = { change, dragAmount ->
                            if (isAnimatingOut) return@detectDragGestures
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            offsetX += dragAmount.x
                            offsetY += dragAmount.y * 0.35f
                            onDragProgress((abs(offsetX) / distanceThresholdPx).coerceIn(0f, 1f))
                        },
                    )
                }
                .clickable(enabled = !isAnimatingOut, onClick = onTap),
            overlay = {
                if (stampAlpha > 0.02f) {
                    val label = if (isRight) "TIENI" else "ELIMINA"
                    val tint = if (isRight) KeepGreen else TrashRed
                    val align = if (isRight) Alignment.TopStart else Alignment.TopEnd
                    Box(
                        modifier = Modifier
                            .align(align)
                            .padding(24.dp)
                            .alpha(stampAlpha)
                            .border(3.dp, tint, RoundedCornerShape(10.dp))
                            .background(BgColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = label,
                            color = tint,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.5.sp,
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun PhotoCardSurface(
    photo: PhotoItem,
    modifier: Modifier = Modifier,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
) {
    val context = LocalContext.current
    val formattedDate = remember(photo.dateTakenMs) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(photo.dateTakenMs))
    }
    var loadFailed by remember(photo.id) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(CardBgColor),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(photo.contentUri())
                .size(1080, 1920)
                .precision(Precision.INEXACT)
                .crossfade(120)
                .build(),
            contentDescription = photo.displayName,
            contentScale = ContentScale.Fit,
            onSuccess = { loadFailed = false },
            onError = { loadFailed = true },
            modifier = Modifier.fillMaxSize(),
        )

        if (loadFailed) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BrokenImage,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(48.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Immagine non leggibile",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, BgColor.copy(alpha = 0.88f)),
                    )
                )
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Column {
                Text(
                    text = formattedDate,
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${photo.bucketName} · ${formatFileSize(photo.sizeBytes)}",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        overlay()
    }
}

@Composable
private fun BottomActionRow(
    canSwipe: Boolean,
    canUndo: Boolean,
    onTrashClick: () -> Unit,
    onUndoClick: () -> Unit,
    onKeepClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionCircleButton(
            icon = Icons.Rounded.Close,
            contentDescription = "Elimina foto",
            tint = TrashRed,
            enabled = canSwipe,
            sizeDp = 66,
            onClick = onTrashClick,
        )

        ActionCircleButton(
            icon = Icons.AutoMirrored.Rounded.Undo,
            contentDescription = "Annulla ultimo swipe",
            tint = TextPrimary,
            enabled = canUndo,
            sizeDp = 50,
            onClick = onUndoClick,
        )

        ActionCircleButton(
            icon = Icons.Rounded.Check,
            contentDescription = "Tieni foto",
            tint = KeepGreen,
            enabled = canSwipe,
            sizeDp = 66,
            onClick = onKeepClick,
        )
    }
}

@Composable
private fun ActionCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    enabled: Boolean,
    sizeDp: Int,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = SurfaceRaised,
        modifier = Modifier
            .size(sizeDp.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .border(
                width = 1.dp,
                color = if (enabled) tint.copy(alpha = 0.45f) else Color.Transparent,
                shape = CircleShape,
            )
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size((sizeDp * 0.44f).dp),
            )
        }
    }
}

@Composable
private fun EmptyDeckState(
    hasAnyPhotos: Boolean,
    selectedBucket: String?,
    trashedCount: Int,
    onOpenTrash: () -> Unit,
    onShowAllBuckets: () -> Unit,
    onResetKept: () -> Unit,
    onReloadGallery: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = when {
                !hasAnyPhotos -> "Nessuna foto trovata"
                selectedBucket != null -> "Album \"$selectedBucket\" completato"
                else -> "Hai visto tutte le foto"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (trashedCount > 0) {
                "Hai $trashedCount foto pronte nel cestino da confermare."
            } else {
                "Puoi ricominciare da capo o ricaricare la galleria."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))

        if (trashedCount > 0) {
            Button(
                onClick = onOpenTrash,
                colors = ButtonDefaults.buttonColors(containerColor = TrashRed, contentColor = TextPrimary),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Apri cestino ($trashedCount)")
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (selectedBucket != null) {
            OutlinedButton(onClick = onShowAllBuckets, shape = RoundedCornerShape(14.dp)) {
                Text("Mostra tutte le foto", color = TextPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (hasAnyPhotos) {
            TextButton(onClick = onResetKept) {
                Text("Ricomincia da capo", color = TextSecondary)
            }
        } else {
            OutlinedButton(onClick = onReloadGallery, shape = RoundedCornerShape(14.dp)) {
                Text("Ricarica galleria", color = TextPrimary)
            }
        }
    }
}

@Composable
private fun TrashReviewScreen(
    trashedPhotos: List<PhotoItem>,
    trashedSizeBytes: Long,
    onBack: () -> Unit,
    onRestoreOne: (Long) -> Unit,
    onRestoreAll: () -> Unit,
    onCommitTrash: () -> Unit,
    onOpenFullscreen: (PhotoItem) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Indietro",
                    tint = TextPrimary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Cestino (${trashedPhotos.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Text(
                    text = "${formatFileSize(trashedSizeBytes)} da liberare",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            if (trashedPhotos.isNotEmpty()) {
                TextButton(onClick = onRestoreAll) {
                    Text("Ripristina tutto", color = TextPrimary)
                }
            }
        }

        if (trashedPhotos.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Nessuna foto nel cestino",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(trashedPhotos, key = { it.id }) { photo ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardBgColor)
                            .clickable { onOpenFullscreen(photo) },
                    ) {
                        AsyncImage(
                            model = photo.contentUri(),
                            contentDescription = photo.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                            shape = CircleShape,
                            color = BgColor.copy(alpha = 0.78f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { onRestoreOne(photo.id) },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.RestoreFromTrash,
                                    contentDescription = "Ripristina foto",
                                    tint = KeepGreen,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardBgColor)
                    .padding(16.dp),
            ) {
                Button(
                    onClick = onCommitTrash,
                    colors = ButtonDefaults.buttonColors(containerColor = TrashRed, contentColor = TextPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(
                        text = "Sposta nel cestino di Android (${trashedPhotos.size})",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun FullscreenPhotoDialog(
    photo: PhotoItem,
    onOpenInGallery: () -> Unit,
    onDismiss: () -> Unit,
) {
    val formattedDate = remember(photo.dateTakenMs) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(photo.dateTakenMs))
    }
    var showMenu by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .clickable(onClick = onDismiss),
        ) {
            AsyncImage(
                model = photo.contentUri(),
                contentDescription = photo.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Opzioni foto", tint = TextPrimary)
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        containerColor = SurfaceRaised,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Apri in Galleria", color = TextPrimary) },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = TextPrimary)
                            },
                            onClick = {
                                showMenu = false
                                onOpenInGallery()
                            },
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Chiudi", tint = TextPrimary)
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(16.dp),
            ) {
                Text(photo.displayName, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(
                    "$formattedDate · ${photo.bucketName} · ${formatFileSize(photo.sizeBytes)}",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun UpdateAvailableDialog(
    release: ReleaseInfo,
    downloadProgress: Float?,
    isDownloaded: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isDownloading = downloadProgress != null

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        containerColor = CardBgColor,
        title = {
            Text(
                text = "Aggiornamento disponibile (${release.tagName})",
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = release.notes,
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (isDownloading) {
                    Spacer(modifier = Modifier.height(16.dp))
                    val progress = downloadProgress ?: -1f
                    if (progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = KeepGreen,
                            trackColor = SurfaceRaised,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = KeepGreen,
                            trackColor = SurfaceRaised,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isDownloading,
                colors = ButtonDefaults.buttonColors(containerColor = KeepGreen, contentColor = BgColor),
            ) {
                Text(
                    when {
                        isDownloading -> "Download..."
                        isDownloaded -> "Installa"
                        else -> "Aggiorna ora"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isDownloading) {
                Text("Più tardi", color = TextSecondary)
            }
        },
    )
}

private fun preloadNextPhotos(context: Context, photos: List<PhotoItem>) {
    if (photos.isEmpty()) return
    val imageLoader = SingletonImageLoader.get(context)
    photos.forEach { photo ->
        val request = ImageRequest.Builder(context)
            .data(photo.contentUri())
            .size(1080, 1920)
            .precision(Precision.INEXACT)
            .build()
        imageLoader.enqueue(request)
    }
}
