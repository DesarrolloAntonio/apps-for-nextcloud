package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ManualLoginForm(
    username: String,
    password: String,
    usernameError: String?,
    passwordError: String?,
    rememberSession: Boolean = false,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRememberSessionChange: (Boolean) -> Unit = {},
    onLoginClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HorizontalDivider()
        
        UserTextField(
            user = username,
            userError = usernameError != null,
            onUserChange = onUsernameChange,
            modifier = Modifier
        )
        
        PasswordTextField(
            password = password,
            passwordError = passwordError != null,
            onPasswordChange = onPasswordChange,
            modifier = Modifier
        )
        
        RememberSessionSection(
            checked = rememberSession,
            onCheckedChange = onRememberSessionChange,
            modifier = Modifier
        )
        
        LoginButton(
            onClickLoginButton = onLoginClick,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
