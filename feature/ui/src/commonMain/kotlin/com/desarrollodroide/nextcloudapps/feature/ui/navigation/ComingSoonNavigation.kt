package com.desarrollodroide.nextcloudapps.feature.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
//import com.desarrollodroide.nextcloudapps.home.model.NextcloudApp

interface ComingSoonNavigator {
    fun navigateUp()
}

fun NavGraphBuilder.comingSoonNavGraphs(
    navigator: ComingSoonNavigator
) {
//    NextcloudApp.entries.filter { it.isComingSoon }.forEach { app ->
//        composable(app.route) {
//            ComingSoonScreen(
//                appName = app.displayName,
//                onBack = navigator::navigateUp
//            )
//        }
//    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComingSoonScreen(
    appName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
}