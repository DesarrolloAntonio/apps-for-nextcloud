package com.desarrollodroide.nextcloudapps.feature.home.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.home.model.NextcloudApp
import com.desarrollodroide.nextcloudapps.feature.home.previewdata.HomePreviewData
import kotlinx.coroutines.launch
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.math.sin
import kotlin.math.cos

data class HomeScreenState(
    val username: String = "",
    val email: String = "",
    val displayName: String = ""
)

@Composable
fun HomeScreenRoute(
    state: HomeScreenState,
    onLogoutClick: () -> Unit,
    onTestSessionClick: () -> Unit
) {
    HomeScreen(
        state = state,
        onLogoutClick = onLogoutClick,
        onTestSessionClick = onTestSessionClick
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeScreenState,
    onLogoutClick: () -> Unit,
    onTestSessionClick: () -> Unit
) {
    var showLogoutDialog by remember { mutableStateOf(false) }
    var selectedApp by remember { mutableStateOf<NextcloudApp?>(null) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    
    // Animation states
    val infiniteTransition = rememberInfiniteTransition(label = "background")
    val animatedFloat = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(20000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                    )
                )
            )
    ) {
        // Animated background decoration
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.03f),
                            Color.Transparent
                        ),
                        radius = 800f
                    )
                )
        )
        
        // Floating decorative elements
        FloatingDecorations(animatedFloat.value)
        
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ModernTopBar(
                    displayName = state.displayName.ifBlank { state.username },
                    onLogoutClick = { showLogoutDialog = true }
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
            ) {
                // Welcome Section with greeting
                WelcomeSection(
                    displayName = state.displayName.ifBlank { state.username }
                )
                
                // Quick Stats Dashboard
                if (state.username.isNotBlank()) {
                    QuickStatsDashboard()
                }
                
                // Apps Grid
                AppsSection(
                    onAppClick = { app ->
                        selectedApp = app
                        scope.launch {
                            if (app.isAvailable) {
                                snackbarHostState.showSnackbar(
                                    message = "Opening ${app.displayName}...",
                                    duration = SnackbarDuration.Short
                                )
                            } else {
                                snackbarHostState.showSnackbar(
                                    message = "${app.displayName} coming soon!",
                                    duration = SnackbarDuration.Short
                                )
                            }
                        }
                    }
                )
                
                Spacer(modifier = Modifier.height(100.dp))
            }
        }
    }
    
    // Logout Dialog
    if (showLogoutDialog) {
        ModernAlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            onConfirm = {
                showLogoutDialog = false
                onLogoutClick()
            }
        )
    }
}

@Composable
fun FloatingDecorations(rotation: Float) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Top right circle
        Box(
            modifier = Modifier
                .size(200.dp)
                .offset(x = 250.dp, y = (-50).dp)
                .rotate(rotation)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )
        
        // Bottom left circle
        Box(
            modifier = Modifier
                .size(150.dp)
                .offset(x = (-75).dp, y = 400.dp)
                .rotate(-rotation * 0.5f)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernTopBar(
    displayName: String,
    onLogoutClick: () -> Unit
) {
    TopAppBar(
        title = { },
        navigationIcon = {
            Row(
                modifier = Modifier.padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // User Avatar
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayName.firstOrNull()?.toString()?.uppercase() ?: "U",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                
                Spacer(modifier = Modifier.width(12.dp))
                
                Column {
                    Text(
                        text = "Welcome back,",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        actions = {
            // Notification Icon
            IconButton(onClick = { }) {
                Badge(
                    containerColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.offset(x = (-8).dp, y = 8.dp)
                ) {
                    Text("3", fontSize = 10.sp)
                }
                Icon(
                    imageVector = Icons.Outlined.Notifications,
                    contentDescription = "Notifications",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // Settings/Logout
            IconButton(onClick = onLogoutClick) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent
        )
    )
}

@Composable
fun WelcomeSection(displayName: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        val hour = remember { 
            // This is a placeholder - in a real app you'd get the actual time
            14 // Afternoon
        }
        
        val greeting = when (hour) {
            in 0..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
        
        Text(
            text = greeting,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        
        Text(
            text = "What would you like to do today?",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
fun QuickStatsDashboard() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Filled.Folder,
            value = "247",
            label = "Files",
            color = MaterialTheme.colorScheme.primary
        )
        
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Filled.Task,
            value = "12",
            label = "Tasks",
            color = MaterialTheme.colorScheme.secondary
        )
        
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Filled.Event,
            value = "3",
            label = "Events",
            color = MaterialTheme.colorScheme.tertiary
        )
    }
}

@Composable
fun StatCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    value: String,
    label: String,
    color: Color
) {
    Card(
        modifier = modifier
            .height(100.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.1f)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = color.copy(alpha = 0.2f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(24.dp)
            )
            
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color,
                modifier = Modifier.padding(top = 4.dp)
            )
            
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AppsSection(
    onAppClick: (NextcloudApp) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Text(
            text = "Your Apps",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        val apps = NextcloudApp.getAllApps()
        
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.height((apps.size / 2 * 180 + 20).dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            userScrollEnabled = false
        ) {
            items(apps.size) { index ->
                AppCard(
                    app = apps[index],
                    onClick = { onAppClick(apps[index]) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppCard(
    app: NextcloudApp,
    onClick: () -> Unit
) {
    val scale = remember { Animatable(1f) }
    
    Card(
        onClick = {
            onClick()
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .scale(scale.value),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                app.isAvailable -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                app.isComingSoon -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (app.isAvailable) 2.dp else 0.dp
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            // Background gradient
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                when {
                                    app.isAvailable -> MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                    else -> Color.Transparent
                                },
                                Color.Transparent
                            ),
                            radius = 200f
                        )
                    )
            )
            
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Icon container
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            color = when {
                                app.isAvailable -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (app.isAvailable) app.selectedIcon else app.icon,
                        contentDescription = app.displayName,
                        modifier = Modifier.size(32.dp),
                        tint = when {
                            app.isAvailable -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        }
                    )
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Text(
                    text = app.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        app.isAvailable -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                
                Text(
                    text = when {
                        app.isComingSoon -> "Coming soon"
                        app.isAvailable -> "Tap to open"
                        else -> app.description
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        app.isComingSoon -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
                
                // Badge for coming soon
                if (app.isComingSoon) {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                            )
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "SOON",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.tertiary,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }
        }
    }
    
    LaunchedEffect(app) {
        scale.animateTo(
            targetValue = 0.95f,
            animationSpec = tween(100)
        )
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }
}

@Composable
fun ModernAlertDialog(
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme.errorContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Logout,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        title = {
            Text(
                text = "Sign out?",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Text(
                text = "You'll need to sign in again to access your Nextcloud apps",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Sign out")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismissRequest,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cancel")
            }
        },
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    )
}

// Previews
@Preview
@Composable
fun HomeScreenPreview() {
    MaterialTheme {
        HomeScreen(
            state = HomePreviewData.sampleHomeScreenState,
            onLogoutClick = {},
            onTestSessionClick = {}
        )
    }
}

@Preview
@Composable
fun HomeScreenPreviewEmpty() {
    MaterialTheme {
        HomeScreen(
            state = HomePreviewData.sampleHomeScreenStateEmpty,
            onLogoutClick = {},
            onTestSessionClick = {}
        )
    }
}

@Preview
@Composable
fun HomeScreenPreviewLongName() {
    MaterialTheme {
        HomeScreen(
            state = HomePreviewData.sampleHomeScreenStateLongName,
            onLogoutClick = {},
            onTestSessionClick = {}
        )
    }
}

@Preview
@Composable
fun WelcomeSectionPreview() {
    MaterialTheme {
        Surface {
            WelcomeSection(displayName = "John Doe")
        }
    }
}

@Preview
@Composable
fun QuickStatsDashboardPreview() {
    MaterialTheme {
        Surface {
            QuickStatsDashboard()
        }
    }
}

@Preview
@Composable
fun StatCardPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.padding(16.dp)
        ) {
            StatCard(
                icon = Icons.Filled.Folder,
                value = "247",
                label = "Files",
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Preview
@Composable
fun AppsSectionPreview() {
    MaterialTheme {
        Surface {
            AppsSection(
                onAppClick = {}
            )
        }
    }
}

@Preview
@Composable
fun AppCardPreviewAvailable() {
    MaterialTheme {
        Surface(
            modifier = Modifier.padding(16.dp)
        ) {
            AppCard(
                app = NextcloudApp.DECK,
                onClick = {}
            )
        }
    }
}

@Preview
@Composable
fun AppCardPreviewComingSoon() {
    MaterialTheme {
        Surface(
            modifier = Modifier.padding(16.dp)
        ) {
            AppCard(
                app = NextcloudApp.NOTES,
                onClick = {}
            )
        }
    }
}

@Preview
@Composable
fun ModernTopBarPreview() {
    MaterialTheme {
        Surface {
            ModernTopBar(
                displayName = "John Doe",
                onLogoutClick = {}
            )
        }
    }
}

@Preview
@Composable
fun ModernAlertDialogPreview() {
    MaterialTheme {
        ModernAlertDialog(
            onDismissRequest = {},
            onConfirm = {}
        )
    }
}